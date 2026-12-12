package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.ContainerSingleItem;

import java.util.Optional;

/**
 * 唱片机的方块实体：只负责保存唱片、计时和比较器输出。
 * <p>
 * 真正的播放由 {@link JukeboxSongPlayer#play} 通过 levelEvent 1010 通知客户端完成，
 * 所以这里不需要向客户端同步物品数据。
 */
public class RecordPlayerBlockEntity extends BlockEntity implements Clearable, ContainerSingleItem.BlockContainerSingleItem {

    private ItemStack item = ItemStack.EMPTY;
    /** 客户端动画：当前这张唱片开始播放时的游戏刻；-1 表示还没初始化。 */
    private long clientSongStartGameTime = -1L;
    /** 客户端动画：唱臂在"唱臂托"和"唱片上方"之间的位置，0 = 在唱臂托上方，1 = 在唱片上方。 */
    public float clientArmMove = 0.0F;
    /** 客户端动画：唱臂抬起的高度，0 = 放下，1 = 抬到最高。 */
    public float clientArmLift = 0.0F;
    /** 客户端动画：唱臂上一次更新时的系统时间（毫秒），用来让唱针按真实时间移动。 */
    private long clientArmLastMillis = -1L;

    public long clientArmLastMillis() {
        return this.clientArmLastMillis;
    }

    public void clientArmLastMillis(long millis) {
        this.clientArmLastMillis = millis;
    }

    /** 客户端动画：防尘盖上一次开始开合时的游戏刻、当时的开合程度，以及目标状态。 */
    private long clientLidStartGameTime = -1L;
    private float clientLidFrom = 0.0F;
    private boolean clientLidTarget = false;

    /**
     * 防尘盖当前打开的程度：0 = 关着，1 = 完全打开。
     * 目标状态变了就从当前程度出发，用 10 个游戏刻匀速过渡到目标，开合的感觉和箱子一样。
     * 刚放置或刚读入时盖子直接停在目标状态：放下来时是关着的，不会先打开再合上。
     */
    public float clientLid(boolean open, long gameTime) {
        if (this.clientLidStartGameTime < 0L || open != this.clientLidTarget) {
            float current = this.clientLidStartGameTime < 0L ? (open ? 1.0F : 0.0F) : this.clientLidValue(gameTime);
            this.clientLidFrom = current;
            this.clientLidStartGameTime = gameTime;
            this.clientLidTarget = open;
        }
        return this.clientLidValue(gameTime);
    }

    private float clientLidValue(long gameTime) {
        float passed = net.minecraft.util.Mth.clamp((float) (gameTime - this.clientLidStartGameTime) / 10.0F, 0.0F, 1.0F);
        return net.minecraft.util.Mth.lerp(passed, this.clientLidFrom, this.clientLidTarget ? 1.0F : 0.0F);
    }

    public long clientSongStartGameTime() {
        return this.clientSongStartGameTime;
    }

    public void initClientAnimation(long gameTime) {
        this.clientSongStartGameTime = gameTime;
    }

    /** 取出唱片后客户端必须知道物品已经空了，所以唱片数据要同步到客户端。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveCustomOnly(registries);
    }

    @Override
    public net.minecraft.network.protocol.Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
    private final JukeboxSongPlayer songPlayer = new JukeboxSongPlayer(this::onSongChanged, this.getBlockPos());

    public RecordPlayerBlockEntity(BlockPos pos, BlockState blockState) {
        super(PerAsperaAdAstraMod.RECORD_PLAYER_BE.get(), pos, blockState);
    }

    public JukeboxSongPlayer getSongPlayer() {
        return this.songPlayer;
    }

    public void onSongChanged() {
        if (this.level != null) {
            this.level.updateNeighborsAt(this.getBlockPos(), this.getBlockState().getBlock());
        }
        this.setChanged();
    }

    private void notifyItemChanged(boolean hasRecord) {
        if (this.level != null && this.level.getBlockState(this.getBlockPos()) == this.getBlockState()) {
            this.level.setBlock(this.getBlockPos(),
                    this.getBlockState().setValue(RecordPlayerBlock.HAS_RECORD, Boolean.valueOf(hasRecord)), 2);
            this.level.gameEvent(GameEvent.BLOCK_CHANGE, this.getBlockPos(), GameEvent.Context.of(this.getBlockState()));
            // 方块状态没变时也要把唱片数据推给客户端（动画、盘心封面都读它）
            this.level.sendBlockUpdated(this.getBlockPos(), this.getBlockState(), this.getBlockState(), 2);
        }
    }

    /** 退出唱片，掉落在方块上方。 */
    public void popOutTheItem() {
        if (this.level != null && !this.level.isClientSide) {
            BlockPos blockpos = this.getBlockPos();
            ItemStack itemstack = this.getTheItem();
            if (!itemstack.isEmpty()) {
                this.removeTheItem();
                Vec3 vec3 = Vec3.atLowerCornerWithOffset(blockpos, 0.5, 1.01, 0.5)
                        .offsetRandom(this.level.random, 0.7F);
                ItemStack itemstack1 = itemstack.copy();
                ItemEntity itementity = new ItemEntity(this.level, vec3.x(), vec3.y(), vec3.z(), itemstack1);
                itementity.setDefaultPickUpDelay();
                this.level.addFreshEntity(itementity);
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RecordPlayerBlockEntity player) {
        if (player.getTheItem().isEmpty()) {
            // 唱片已经不在了：把方块状态改回"没有唱片"，并确保音乐停下
            player.songPlayer.stop(level, state);
            level.setBlock(pos, state.setValue(RecordPlayerBlock.HAS_RECORD, Boolean.valueOf(false)), 3);
            return;
        }
        // 声音只由服务端安排：服务端开始播放或停止时，会通知所有玩家这里的唱片机放什么。
        // 客户端自己不开始播放，否则取出唱片时服务端不知道音乐在放，没法把它停掉。
        if (level.isClientSide) {
            // 玩家离开后又回到这片区域时，游戏读入唱片机却不会自己重新开始播放，这里让它从头播放
            if (player.clientShouldBePlaying && !player.getTheItem().isEmpty()) {
                com.perasperaadastra.HeadphoneSoundHandler.resumeIfSilent(pos);
            }
            return;
        }
        // 唱针是先抬起、再平移、最后落到唱片上的，整个过程约 0.55 秒（11 刻）。
        // 放入唱片后先等这 11 刻，等唱针落到唱片上再开始播放。
        if (player.startDelayTicks > 0) {
            player.startDelayTicks--;
            if (player.startDelayTicks == 0) {
                JukeboxSong.fromStack(level.registryAccess(), player.getTheItem())
                        .ifPresent(song -> player.songPlayer.play(level, song));
            }
            return;
        }
        player.songPlayer.tick(level, state);
    }

    /** 客户端：读入的数据表明这张唱片已经在播放。只在客户端使用，不存档。 */
    private boolean clientShouldBePlaying = false;

    /** 客户端：这首曲子已经放完了，不要再自动从头播放。 */
    public void clientSongEnded() {
        this.clientShouldBePlaying = false;
    }

    /** 放入唱片后还要等多少刻才开始播放，让唱针先落到唱片上。只在服务端使用，不存档。 */
    public int startDelayTicks = 0;

    public int getComparatorOutput() {
        return JukeboxSong.fromStack(this.level.registryAccess(), this.item)
                .map(Holder::value)
                .map(JukeboxSong::comparatorOutput)
                .orElse(0);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("RecordItem", 10)) {
            this.item = ItemStack.parse(registries, tag.getCompound("RecordItem")).orElse(ItemStack.EMPTY);
        } else {
            this.item = ItemStack.EMPTY;
        }

        if (this.level != null && this.level.isClientSide) {
            this.clientSongStartGameTime = this.level.getGameTime();
        }

        // 存档时还没开始播放（正在等唱针落下），读档后再等同样的刻数开始
        this.clientShouldBePlaying = tag.contains("ticks_since_song_started", 4);
        this.startDelayTicks = !this.item.isEmpty() && !tag.contains("ticks_since_song_started", 4)
                ? START_DELAY_TICKS : 0;

        if (tag.contains("ticks_since_song_started", 4)) {
            // 读到的数据说明这张唱片已经在播放了（不是刚放进去、还在等唱针落下的状态）
            this.clientShouldBePlaying = true;
            JukeboxSong.fromStack(registries, this.item)
                    .ifPresent(song -> this.songPlayer.setSongWithoutPlaying(song, tag.getLong("ticks_since_song_started")));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.getTheItem().isEmpty()) {
            tag.put("RecordItem", this.getTheItem().save(registries));
        }
        if (this.songPlayer.getSong() != null) {
            tag.putLong("ticks_since_song_started", this.songPlayer.getTicksSinceSongStarted());
        }
    }

    @Override
    public ItemStack getTheItem() {
        return this.item;
    }

    @Override
    public ItemStack splitTheItem(int amount) {
        // 必须走 setTheItem：它会同步方块状态（has_record）、停掉音乐并通知客户端。
        // 之前直接清空字段，导致取出唱片后唱片机上的唱片还在、音乐也不停。
        ItemStack itemstack = this.item;
        this.setTheItem(ItemStack.EMPTY);
        return itemstack;
    }

    @Override
    public void setTheItem(ItemStack item) {
        this.item = item;
        boolean flag = !this.item.isEmpty();
        Optional<Holder<JukeboxSong>> optional = JukeboxSong.fromStack(this.level.registryAccess(), this.item);
        this.notifyItemChanged(flag);
        this.startDelayTicks = 0;
        if (flag && optional.isPresent() && !this.level.isClientSide) {
            // 服务端不立刻播放：等唱针落到唱片上（11 刻后，由 tick 开始播放）
            this.startDelayTicks = START_DELAY_TICKS;
        } else {
            this.songPlayer.stop(this.level, this.getBlockState());
        }
    }

    /** 从放入唱片到唱针落到唱片上所用的刻数。 */
    public static final int START_DELAY_TICKS = 11;

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public BlockEntity getContainerBlockEntity() {
        return this;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.has(DataComponents.JUKEBOX_PLAYABLE) && this.getItem(slot).isEmpty();
    }

    @Override
    public boolean canTakeItem(Container target, int slot, ItemStack stack) {
        return target.hasAnyMatching(ItemStack::isEmpty);
    }
}
