package com.perasperaadastra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 一台唱片机正在播放的一条音轨（单声道或立体声）。只在客户端使用。
 * <p>
 * 唱片开始播放时，单声道和立体声两条音轨同时从头播放，音量相同；
 * 没戴耳机时只放出单声道那条，戴着绑定到这台唱片机的耳机时只放出立体声那条，
 * 另一条音量几乎为零但继续播放。所以戴上或摘下耳机时音乐不会中断，也不会从头开始。
 * <p>
 * 单声道那条放在唱片机的位置上，听得出声音从哪个方向传来；
 * 立体声那条贴着玩家走（没有方向感），左右声道原样送到两只耳朵。
 * <p>
 * 距离衰减和原版唱片一样：离唱片机 64 格以外听不见。
 * <p>
 * 唱片被取走后，这里每一刻都会自己检查一次唱片机里还有没有唱片，
 * 没有就立刻停下，不需要等别处来通知。游戏的声音引擎在声音刚放出来的一小段时间里
 * 可能"停不掉"（那段时间里发出的停止指令会被随后才开始的播放盖过去，
 * 停止指令只发一次的话，音乐就会一直放到曲子结束），所以这里每一刻都重复要求停下，
 * 直到声音引擎确认它真的停了。
 */
public class RecordSoundInstance extends AbstractSoundInstance implements TickableSoundInstance {

    /** 和原版唱片一样的音量。 */
    private static final float MAX_VOLUME = 4.0F;
    /** 原版唱片的音量 × 16 = 超过这个距离就听不见。 */
    private static final float SILENT_DISTANCE = MAX_VOLUME * 16.0F;
    /**
     * "不出声"时保留的极小音量。游戏会直接放弃音量正好为 0 的声音，
     * 留一点点音量，另一条音轨才能继续播放、保持进度。
     */
    private static final float SILENT_VOLUME = 1.0E-4F;

    private final ResourceKey<Level> dimension;
    /** 这段声音属于哪台唱片机。 */
    private final BlockPos machinePos;
    private final boolean stereo;
    private boolean stopped;

    public RecordSoundInstance(ResourceLocation location, ResourceKey<Level> dimension, BlockPos machinePos, boolean stereo) {
        super(location, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.dimension = dimension;
        this.machinePos = machinePos.immutable();
        this.stereo = stereo;
        this.attenuation = Attenuation.NONE;
        if (stereo) {
            // 立体声跟着玩家走，不做空间定位
            this.relative = true;
        } else {
            // 单声道放在唱片机的位置，听得出声音从哪个方向传来
            this.x = machinePos.getX() + 0.5D;
            this.y = machinePos.getY() + 0.5D;
            this.z = machinePos.getZ() + 0.5D;
        }
        this.refreshVolume();
    }

    @Override
    public boolean isStopped() {
        return this.stopped;
    }

    /** 要求停下。声音引擎下一刻会再来取这个状态，并真正停掉这条声音。 */
    public void requestStop() {
        this.stopped = true;
        this.looping = false;
    }

    /** 每一刻检查两件事：唱片机里还有没有唱片，以及现在应该放出多大的音量。 */
    @Override
    public void tick() {
        if (this.stopped) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        Level level = player == null ? null : player.level();
        if (level == null || !level.dimension().equals(this.dimension) || !hasRecord(level, this.machinePos)) {
            this.requestStop();
            return;
        }
        this.refreshVolume();
    }

    /** 这台唱片机现在是否真的装着唱片（方块的"有唱片"状态和方块实体里的物品都要有）。 */
    private static boolean hasRecord(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(PerAsperaAdAstraMod.RECORD_PLAYER.get()) || !state.getValue(RecordPlayerBlock.HAS_RECORD)) {
            return false;
        }
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof RecordPlayerBlockEntity recordPlayer && !recordPlayer.getTheItem().isEmpty();
    }

    private void refreshVolume() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.level().dimension().equals(this.dimension)) {
            this.requestStop();
            return;
        }
        double distance = player.position().distanceTo(Vec3.atCenterOf(this.machinePos));
        float byDistance = (float) Mth.clamp(1.0D - distance / (double) SILENT_DISTANCE, 0.0D, 1.0D);
        boolean audible = this.stereo == HeadphoneSoundHandler.wantsStereo(player, this.machinePos);
        this.volume = Math.max(MAX_VOLUME * byDistance * (audible ? 1.0F : 0.0F), SILENT_VOLUME);
    }
}
