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
    /** 这张唱片已经完整放完了一遍：放完后保持停止，重新读档也不再从头播放。换唱片或取走唱片时清掉。存档保存。 */
    private boolean finished = false;
    /** 客户端动画：当前这张唱片开始播放时的游戏刻；-1 表示还没开始（例如刚放进去，还在等唱针落下）。 */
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

    /** 防尘盖上一次开始开合时的时间（游戏刻 + 部分刻）、当时的开合程度，以及目标状态。 */
    private float clientLidStartTime = Float.NaN;
    private float clientLidFrom = 0.0F;
    private boolean clientLidTarget = false;

    /** 盖子完全打开或合上需要的时间（刻）。 */
    private static final float LID_TICKS = 12.0F;

    /**
     * 防尘盖当前打开的程度：0 = 关着，1 = 完全打开。
     * 目标状态变了就从当前程度出发过渡到目标。时间是按帧连续变化的（游戏刻 + 部分刻），
     * 所以每一帧都在动，不会像按整刻那样一顿一顿；再用缓入缓出的曲线，起步和停下都柔和。
     * 刚放置或刚读入时盖子直接停在目标状态：放下来时是关着的，不会先打开再合上。
     *
     * @param gameTime 游戏刻加上部分刻（partialTick）的连续时间
     */
    public float clientLid(boolean open, float gameTime) {
        if (Float.isNaN(this.clientLidStartTime) || open != this.clientLidTarget) {
            float current = Float.isNaN(this.clientLidStartTime) ? (open ? 1.0F : 0.0F) : this.clientLidValue(gameTime);
            this.clientLidFrom = current;
            this.clientLidStartTime = gameTime;
            this.clientLidTarget = open;
        }
        return this.clientLidValue(gameTime);
    }

    private float clientLidValue(float gameTime) {
        float passed = net.minecraft.util.Mth.clamp((gameTime - this.clientLidStartTime) / LID_TICKS, 0.0F, 1.0F);
        // 平滑曲线：慢起步、慢停下
        float eased = passed * passed * (3.0F - 2.0F * passed);
        return net.minecraft.util.Mth.lerp(eased, this.clientLidFrom, this.clientLidTarget ? 1.0F : 0.0F);
    }

    public long clientSongStartGameTime() {
        return this.clientSongStartGameTime;
    }

    /** 客户端：曲长缓存对应的物品（按引用比较，换唱片时自动失效）。 */
    private ItemStack clientLengthItem = ItemStack.EMPTY;
    /** 客户端：缓存的曲长（秒）；未知为 -1。 */
    private float clientLengthSeconds = -1.0F;

    /**
     * 机器里这张唱片的曲长（秒），不是唱片或未知时为 -1。
     * 结果按物品缓存：渲染器每帧都要用曲长算进度和转角，不能每帧都去解析唱片数据。
     */
    public float songLengthSeconds() {
        if (this.clientLengthItem != this.item) {
            this.clientLengthItem = this.item;
            this.clientLengthSeconds = this.level == null ? -1.0F
                    : JukeboxSong.fromStack(this.level.registryAccess(), this.item)
                            .map(song -> song.value().lengthInSeconds()).orElse(-1.0F);
        }
        return this.clientLengthSeconds;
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
            // 唱片已经不在了：只在状态还没改回去的这一刻停一次音乐、改一次方块状态。
            // 不能每刻都调 setBlock，否则空唱片机会一直触发方块更新和模型重建。
            if (state.getValue(RecordPlayerBlock.HAS_RECORD)) {
                player.songPlayer.stop(level, state);
                level.setBlock(pos, state.setValue(RecordPlayerBlock.HAS_RECORD, Boolean.valueOf(false)), 3);
            }
            return;
        }
        // 声音只由服务端安排：服务端开始播放或停止时，会通知所有玩家这里的唱片机放什么。
        // 客户端自己不开始播放，否则取出唱片时服务端不知道音乐在放，没法把它停掉。
        if (level.isClientSide) {
            // 刚放上唱片、还在等唱针落到唱片上（服务端 11 刻后会发 1010 通知开始播放）：
            // 这段时间里不能本地续播，否则可能抢在服务端前面、用上一次播放的旧进度起播
            if (player.startDelayTicks > 0) {
                player.startDelayTicks--;
                return;
            }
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
        boolean wasPlaying = player.songPlayer.isPlaying();
        player.songPlayer.tick(level, state);
        if (wasPlaying && !player.songPlayer.isPlaying()) {
            // 曲子自然放完了（不是取出唱片时被停掉的）：记下来，重新读档后保持停止，不再从头播放
            player.finished = true;
            player.setChanged();
            // 把"放完了"立刻同步给正在看着这台机器的客户端：玩家走远期间歌放完了，回来时才不会从旧进度重播
            level.sendBlockUpdated(pos, state, state, 2);
        }
    }

    /** 客户端：读入的数据表明这张唱片已经在播放；播放中声音停了（音量调回、资源重载等）也会自动续播。只在客户端使用，不存档。 */
    private boolean clientShouldBePlaying = false;

    /** 客户端：这首曲子已经放完了：唱臂抬回托架、黑胶停在最后一圈，也不再自动从头播放。 */
    private boolean clientPlayedOut = false;

    /**
     * 客户端：读入存档/数据包时带过来的播放进度（刻），下次起播时用作起始偏移，用掉就清零。
     * 不直接读 {@link #songPlayer} 里的进度：客户端方块实体的 songPlayer 不会跟着服务端走，
     * 换过唱片之后会残留上一张唱片的进度。
     */
    private long clientPendingOffsetTicks = 0L;

    /**
     * 播放代次：每放上一张新唱片就加一，随方块数据一起同步到客户端并存档。
     * <p>
     * 客户端靠它区分"这是一次全新的播放"和"这只是当前这次播放的进度同步"：
     * 收到比之前更大的代次，说明服务端刚放上了新唱片，客户端身上残留的上一次播放进度必须全部作废；
     * 只有新读入这片区域（方块实体刚创建、还没见过任何代次）时，才按数据里的进度接着放。
     */
    private int playGeneration = 0;
    /** 客户端：上一次读到的播放代次；-1 表示这个客户端方块实体还没读过任何数据（刚创建/刚读档）。 */
    private int clientSeenGeneration = -1;

    /** 客户端：这首曲子已经放完了，不要再自动从头播放，动画也切到"放完"的静止状态。 */
    public void clientSongEnded() {
        this.clientShouldBePlaying = false;
        this.clientPlayedOut = true;
        this.clientPendingOffsetTicks = 0L;
    }

    /**
     * 客户端：这次起播要从曲子的第几刻开始放（0 = 从头），并清掉待用的读档进度。
     * 读档带进来的进度优先；本地重试起播（音量调回、资源重载之后）按已经播到的时间接着放。
     */
    public long consumeClientOffsetTicks(long gameTime) {
        long ticks = this.clientPendingOffsetTicks;
        this.clientPendingOffsetTicks = 0L;
        if (ticks <= 0L && this.clientShouldBePlaying && !this.clientPlayedOut && this.clientSongStartGameTime >= 0L) {
            ticks = Math.max(0L, gameTime - this.clientSongStartGameTime);
        }
        return ticks;
    }

    /**
     * 客户端：音乐从这一刻真正开始播放。
     * offsetTicks 是这首曲子已经放过的刻数（从头放为 0）；中途进来的玩家从唱片机当前放到的位置接着放，
     * 黑胶的转角和唱针进度也从对应的位置数起。
     */
    public void clientPlaybackStarted(long gameTime, long offsetTicks) {
        this.clientShouldBePlaying = true;
        this.clientPlayedOut = false;
        this.clientSongStartGameTime = gameTime - Math.max(0L, offsetTicks);
        // 已经从指定进度起播了，读档带进来、还没用掉的旧进度作废
        this.clientPendingOffsetTicks = 0L;
    }

    /** 客户端：唱臂是否已经回到托架、黑胶停住（唱片还在机器里但已经放完了）。 */
    public boolean isClientPlayedOut() {
        return this.clientPlayedOut;
    }

    /**
     * 放入唱片后还要等多少刻才开始播放，让唱针先落到唱片上。不存档。
     * 服务端倒计时到 0 后开始播放；客户端读数据包时也会拿到这个值，
     * 用来在这段等待时间里不做本地续播（见 {@link #tick}）。
     */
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

        // 播放代次：代次变了说明服务端刚放上了新唱片，客户端记下的上一次播放进度必须作废
        int generation = tag.getInt("PlayGeneration");
        boolean newSession = this.clientSeenGeneration >= 0 && generation != this.clientSeenGeneration;
        this.clientSeenGeneration = generation;
        this.playGeneration = generation;

        // 已经放完的唱片：读档后保持停止，唱臂停在托架上
        this.finished = tag.getBoolean("Finished");
        // 存档时已经放了一段时间（不是刚放进去、还在等唱针落下的状态），读档后接着放；
        // 刚换上的新唱片（代次变了）一律当作还没开始，不能沿用任何旧进度
        boolean wasPlaying = !newSession && tag.contains("ticks_since_song_started", 4);
        long savedTicks = wasPlaying ? tag.getLong("ticks_since_song_started") : 0L;
        this.clientShouldBePlaying = wasPlaying;
        this.clientPlayedOut = this.finished;
        this.clientPendingOffsetTicks = wasPlaying ? savedTicks : 0L;
        // 客户端动画：正在放的唱片从曲子当前的进度数起（中途进来、回到唱片机旁时，
        // 黑胶的转角和唱针直接落在当前位置）；刚放进去还没开始播放的为 -1，
        // 等音乐真正开始播放（HeadphoneSoundHandler 通知）时再开始数
        this.clientSongStartGameTime = wasPlaying && this.level != null && this.level.isClientSide
                ? this.level.getGameTime() - savedTicks : -1L;
        // 只有"刚放进去、还没开始播放、也还没放完"的唱片才在等 11 刻后开始播放
        this.startDelayTicks = !this.item.isEmpty() && !wasPlaying && !this.finished ? START_DELAY_TICKS : 0;
        if (wasPlaying) {
            JukeboxSong.fromStack(registries, this.item)
                    .ifPresent(song -> this.songPlayer.setSongWithoutPlaying(song, savedTicks));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.getTheItem().isEmpty()) {
            tag.put("RecordItem", this.getTheItem().save(registries));
        }
        tag.putInt("PlayGeneration", this.playGeneration);
        if (this.songPlayer.getSong() != null) {
            tag.putLong("ticks_since_song_started", this.songPlayer.getTicksSinceSongStarted());
        } else if (this.finished) {
            tag.putBoolean("Finished", true);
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
        // 换了唱片或把唱片取走了：之前"放完了"的状态作废
        this.finished = false;
        boolean flag = !this.item.isEmpty();
        Optional<Holder<JukeboxSong>> optional = JukeboxSong.fromStack(this.level.registryAccess(), this.item);
        this.startDelayTicks = 0;
        if (flag && optional.isPresent()) {
            // 新放上的唱片：播放代次加一，通知到客户端后，客户端会清掉上一次播放留下的所有进度
            this.playGeneration++;
        }
        if (flag && optional.isPresent() && !this.level.isClientSide) {
            // 服务端不立刻播放：等唱针落到唱片上（11 刻后，由 tick 开始播放）
            this.startDelayTicks = START_DELAY_TICKS;
        } else {
            // 先把上一首歌停掉（清掉它的播放进度），再通知方块状态和客户端：
            // 顺序反过来的话，发给客户端的数据里可能还带着上一首的播放进度
            this.songPlayer.stop(this.level, this.getBlockState());
        }
        this.notifyItemChanged(flag);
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
