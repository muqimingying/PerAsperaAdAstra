package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 玩偶的方块实体。除了让模型每帧动态绘制（见客户端 {@code DollRenderer}），
 * 还记着上一次右键的时刻：小嗵记的是跳跃开始的时间，大丑鱼记的是开始洒水的时间，
 * 客户端据此播放动画。
 */
public class DollBlockEntity extends BlockEntity {

    /** 跳跃动画持续的时间（游戏刻）。 */
    public static final int JUMP_TICKS = 12;
    /** 跳跃的最高点（格）。 */
    public static final float JUMP_HEIGHT = 0.45F;

    /** 大丑鱼洒水持续的时间（游戏刻），3 秒。 */
    public static final int SPRAY_TICKS = 60;
    /** 洒水期间向上飘的高度（格）。 */
    public static final float SPRAY_HEIGHT = 1.0F;
    /** 升起和落下各用的时间（游戏刻）。 */
    private static final float SPRAY_RISE_TICKS = 10.0F;

    /** 很早的一个时间，表示「还没有动作」。 */
    private static final long NEVER = Long.MIN_VALUE / 2;

    /** 最近一次开始跳跃时的游戏时间；没跳过时是一个很早的时间。 */
    private long jumpStart = NEVER;
    /** 最近一次大丑鱼开始洒水时的游戏时间；没洒过时是一个很早的时间。 */
    private long sprayStart = NEVER;
    /** 洒水的雨声是否正响着（只在服务端用，用来在下落时掐掉声音）。 */
    private boolean spraySoundPlaying;

    /** 客户端动画：最后一次见到的开始时刻，以及本地开始播放的时间。 */
    private long jumpSeen = NEVER;
    private float jumpLocalStart = Float.NaN;
    /** 客户端洒水动画：上一帧是否在洒水，以及这一轮本地开始的时间。 */
    private boolean wasSpraying;
    private float sprayLocalStart = Float.NaN;

    public DollBlockEntity(BlockPos pos, BlockState state) {
        super(PerAsperaAdAstraMod.DOLL_BE.get(), pos, state);
    }

    /** 右键小嗵时调用：从现在开始跳一下，并同步给客户端。 */
    public void jump() {
        this.startAction(a -> this.jumpStart = a);
    }

    /** 右键大丑鱼时调用：从现在开始向上飘一格洒水，并同步给客户端。 */
    public void startSpray() {
        this.startAction(a -> this.sprayStart = a);
    }

    private interface StartTimeSetter {
        void set(long time);
    }

    private void startAction(StartTimeSetter setter) {
        Level level = this.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }
        setter.set(level.getGameTime());
        this.setChanged();
        level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        // 只改方块实体数据（方块状态没变）时 sendBlockUpdated 不会把数据推给客户端，
        // 所以这里直接把更新包发给附近玩家，保证跳跃/洒水动画一定从头开始放
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            Packet<ClientGamePacketListener> packet = ClientboundBlockEntityDataPacket.create(this);
            double x = this.worldPosition.getX() + 0.5;
            double y = this.worldPosition.getY() + 0.5;
            double z = this.worldPosition.getZ() + 0.5;
            double range = 64.0 * 64.0;
            for (net.minecraft.server.level.ServerPlayer player : server.players()) {
                if (player.distanceToSqr(x, y, z) <= range) {
                    player.connection.send(packet);
                }
            }
        }
    }

    /**
     * 这一刻跳跃抬起了多少格：跳起后先快后慢地升到最高点，再落回来，动画结束时回到 0。
     * 客户端刚收到新的开始时刻时用本地时钟记下起点，避免被两边的游戏刻误差拖后；
     * 从存档/区块里读出来的旧时刻（已经是过去的事）不会重播动画。
     *
     * @param time 当前游戏时间（刻 + 部分刻）
     */
    public float jumpOffset(float time) {
        if (this.jumpStart != this.jumpSeen) {
            this.jumpSeen = this.jumpStart;
            float elapsed = time - this.jumpStart;
            boolean recent = this.jumpStart != NEVER && elapsed > -10.0F && elapsed < (float) JUMP_TICKS;
            this.jumpLocalStart = recent ? time : Float.NaN;
        }
        if (Float.isNaN(this.jumpLocalStart)) {
            return 0.0F;
        }
        float t = (time - this.jumpLocalStart) / JUMP_TICKS;
        if (t < 0.0F || t >= 1.0F) {
            return 0.0F;
        }
        return Mth.sin(t * Mth.PI) * JUMP_HEIGHT;
    }

    /** 大丑鱼此刻是否停在最高点：升到顶以后开始洒水，开始落下就停。 */
    public boolean isSprayingAtTop(long time) {
        float passed = time - this.sprayStart;
        return passed >= SPRAY_RISE_TICKS && passed < SPRAY_TICKS - SPRAY_RISE_TICKS;
    }

    /** 洒水的雨声是否正响着。只在服务端用，不存档。 */
    public boolean isSpraySoundPlaying() {
        return this.spraySoundPlaying;
    }

    public void setSpraySoundPlaying(boolean playing) {
        this.spraySoundPlaying = playing;
    }

    /**
     * 大丑鱼洒水时这一刻向上飘了多少格：前 0.5 秒柔和地升起一格，最后 0.5 秒柔和地落回原处。
     * 动画由方块状态里的「正在洒水」开关触发，所以客户端一定和方块同步，不会出现鱼还在地上、粒子却已经飘上去的情况。
     * 区块加载进来时已经洒了一会儿的，接着原来的进度继续播，不会重新从地面升起一次。
     *
     * @param time     当前游戏时间（刻 + 部分刻）
     * @param spraying 方块状态是否正处于洒水
     */
    public float sprayOffset(float time, boolean spraying) {
        if (!spraying) {
            this.wasSpraying = false;
            this.sprayLocalStart = Float.NaN;
            return 0.0F;
        }
        if (!this.wasSpraying || Float.isNaN(this.sprayLocalStart)) {
            this.wasSpraying = true;
            // 刚开始洒时（本刻才开始）用本地时钟；读档/进区块时已经洒了一会儿的，按已经过去的时间接上
            float elapsed = time - this.sprayStart;
            this.sprayLocalStart = elapsed > 1.0F ? time - elapsed : time;
        }
        float passed = time - this.sprayLocalStart;
        if (passed < 0.0F || passed >= SPRAY_TICKS) {
            return 0.0F;
        }
        float rising = Mth.clamp(passed / SPRAY_RISE_TICKS, 0.0F, 1.0F);
        float falling = Mth.clamp((SPRAY_TICKS - passed) / SPRAY_RISE_TICKS, 0.0F, 1.0F);
        float linear = Math.min(rising, falling);
        float eased = linear * linear * (3.0F - 2.0F * linear);
        return eased * SPRAY_HEIGHT;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("JumpStart", this.jumpStart);
        tag.putLong("SprayStart", this.sprayStart);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.jumpStart = tag.getLong("JumpStart");
        this.sprayStart = tag.getLong("SprayStart");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}