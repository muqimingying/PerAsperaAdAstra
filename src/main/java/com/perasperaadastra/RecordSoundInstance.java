package com.perasperaadastra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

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
 * 没戴耳机时听的是唱片机位置上的单声道：音量从唱片机旁开始，随距离线性减弱，
 * 离唱片机 {@link #SILENT_DISTANCE} 格以外就听不见；
 * 戴着绑定到这台唱片机的耳机时听的是立体声那条，不管离唱片机多远音量都一样大。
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
    /**
     * 离唱片机超过这个距离（格）就听不见，音量从 0 格到这个距离线性减弱。
     * 耳机（立体声那条音轨）不受这个距离限制。
     */
    private static final float SILENT_DISTANCE = 30.0F;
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
    /** 这条音轨开始播放时的系统时间（毫秒），用来判断曲子是否已经放完。 */
    private final long startedAtMillis = net.minecraft.Util.getMillis();
    /** 这条音轨最后一次还活着（每刻被声音引擎走到）时的系统时间（毫秒），用来算切换维度后从哪一秒接着放。 */
    private long lastAliveMillis = net.minecraft.Util.getMillis();
    /** 这首曲子的长度（秒）；不知道时为 -1。 */
    private float songSeconds = -1.0F;
    /** 从曲子的第几秒开始放（0 = 从头）。中途进入世界/回到唱片机旁时，从当前进度接着放。 */
    private float startOffsetSeconds = 0.0F;

    /** 这首曲子的长度（秒）；不知道时为 -1。 */
    public float getSongLengthSeconds() {
        return this.songSeconds;
    }

    /** 这条音轨最后一次还活着（每刻被声音引擎走到）时的系统时间（毫秒）；没活着的一直停在停下的那一刻。 */
    public long lastAliveMillis() {
        return this.lastAliveMillis;
    }

    /** 这条音轨现在放到了曲子的第几秒（按最后一次还活着的时候算，停掉之后的空档不算进去）。 */
    public float progressSeconds() {
        return this.startOffsetSeconds + Math.max(0L, this.lastAliveMillis - this.startedAtMillis) / 1000.0F;
    }

    /** 由 {@link HeadphoneSoundHandler} 在登记这条音轨时告诉它曲子有多长。 */
    public void setSongLength(float seconds) {
        this.songSeconds = seconds;
    }

    /** 由 {@link HeadphoneSoundHandler} 在登记这条音轨时告诉它从哪里开始放（秒）。 */
    public void setStartOffsetSeconds(float seconds) {
        this.startOffsetSeconds = Math.max(0.0F, seconds);
    }

    /**
     * 这条音轨是不是"放到了曲子末尾"才没声的。
     * 玩家走远时声音不会被引擎停掉（只有音量降到几乎为零），所以没声了就只可能是放完了；
     * 留 0.5 秒余量，是因为音频文件的实际长度和曲子里写的 length_in_seconds 能差几十毫秒，
     * 而声音引擎结束一条声音到我们察觉到也有一小段延迟。
     */
    public boolean likelyFinished() {
        if (this.songSeconds <= 0.0F) {
            return false;
        }
        // 从中间开始放的，要播的时间只有剩下的那一段
        float remaining = this.songSeconds - this.startOffsetSeconds;
        return net.minecraft.Util.getMillis() - this.startedAtMillis >= (long) ((remaining - 0.5F) * 1000.0F);
    }

    /**
     * 游戏声音引擎打开这条音轨的音频流时调用（NeoForge 给 SoundInstance 加的入口）。
     * <p>
     * 需要从曲子中间开始放时，先照常打开流，把开头的 {@link #startOffsetSeconds} 秒解码出来丢掉，
     * 剩下的部分再交给声音引擎照常播放。解码很快（几分钟的曲子只要不到半秒），
     * 而且是在后台线程做，不会卡住游戏。
     */
    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
        float offset = this.startOffsetSeconds;
        if (offset <= 0.0F || looping) {
            return soundBuffers.getStream(sound.getPath(), looping);
        }
        return soundBuffers.getStream(sound.getPath(), false).thenApplyAsync(stream -> {
            skipSeconds(stream, offset);
            return stream;
        }, net.minecraft.Util.nonCriticalIoPool());
    }

    /** 把音频流开头的若干秒读出来丢掉。 */
    private static void skipSeconds(AudioStream stream, float seconds) {
        AudioFormat format = stream.getFormat();
        int frameSize = Math.max(1, format.getFrameSize());
        long bytesToSkip = (long) (seconds * format.getFrameRate()) * frameSize;
        long skipped = 0L;
        try {
            while (skipped < bytesToSkip) {
                int want = (int) Math.min(16384L, bytesToSkip - skipped);
                ByteBuffer buffer = stream.read(want);
                int got = buffer.remaining();
                if (got <= 0) {
                    break;
                }
                skipped += got;
            }
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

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
        this.lastAliveMillis = net.minecraft.Util.getMillis();
        LocalPlayer player = Minecraft.getInstance().player;
        Level level = player == null ? null : player.level();
        if (level == null) {
            this.requestStop();
            return;
        }
        if (!level.dimension().equals(this.dimension)) {
            // 人在别的维度：看不到唱片机，方块实体也不加载。只有戴着绑定这台唱片机的耳机才能继续无线收听。
            // 不戴耳机就停；戴着的话两条音轨都跟着走——单声道那条不发声（音量见 refreshVolume），
            // 但保持进度，这样回到唱片机所在维度、摘下耳机时能立刻接上当前进度，
            // 切换维度后重建音轨时也拿得到准确的播放进度。
            if (!HeadphoneSoundHandler.wantsStereo(player, this.dimension, this.machinePos)) {
                this.requestStop();
                return;
            }
        } else if (HeadphoneSoundHandler.isChunkLoaded(level, this.machinePos)) {
            if (!hasRecord(level, this.machinePos)) {
                this.requestStop();
                return;
            }
        } else if (!this.stereo || !HeadphoneSoundHandler.wantsStereo(player, this.dimension, this.machinePos)) {
            // 区块没有加载（走远了，区块卸载）：只有戴着绑定这台唱片机的耳机才能继续远距离无线收听，
            // 其余情况下听不到，直接把音轨停掉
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
        if (player == null) {
            this.requestStop();
            return;
        }
        boolean stereoOn = HeadphoneSoundHandler.wantsStereo(player, this.dimension, this.machinePos);
        if (this.stereo) {
            // 耳机：戴着就不随距离衰减，人在别的维度也照常听到；摘下就几乎没声
            this.volume = stereoOn ? MAX_VOLUME : SILENT_VOLUME;
            return;
        }
        if (!player.level().dimension().equals(this.dimension)) {
            // 单声道只在唱片机所在的维度里出声；人在别的维度时戴着耳机听的是立体声那条
            this.volume = SILENT_VOLUME;
            return;
        }
        double distance = player.position().distanceTo(Vec3.atCenterOf(this.machinePos));
        // 0 格时为 1，到 SILENT_DISTANCE 时减到 0；再平方一下，走远时减弱得更明显
        float byDistance = (float) Mth.clamp(1.0D - distance / (double) SILENT_DISTANCE, 0.0D, 1.0D);
        byDistance = byDistance * byDistance;
        // 没戴耳机时只听唱片机位置上的单声道，随距离减弱
        this.volume = Math.max(MAX_VOLUME * byDistance * (stereoOn ? 0.0F : 1.0F), SILENT_VOLUME);
    }
}
