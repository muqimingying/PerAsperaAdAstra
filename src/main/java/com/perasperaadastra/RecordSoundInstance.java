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
import net.minecraft.world.phys.Vec3;

/**
 * 一台唱片机正在播放的一条音轨（单声道或立体声）。只在客户端使用。
 * <p>
 * 唱片开始播放时，单声道和立体声两条音轨会同时从头播放，音量相同；
 * 没戴耳机时只放出单声道那条（声音从唱片机的方向传来），
 * 戴着绑定到这台唱片机的耳机时只放出立体声那条（跟着玩家走，左右声道原样送到两只耳朵），
 * 另一条音量几乎为零但继续播放。所以戴上或摘下耳机时音乐不会中断，也不会从头开始。
 * <p>
 * 距离衰减和原版唱片一样：离唱片机 64 格以外听不见。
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
            // 立体声跟着玩家走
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

    private void stop() {
        this.stopped = true;
        this.looping = false;
    }

    /** 每一刻按玩家到唱片机的距离、以及现在应该听哪条音轨，重新决定这条音轨的音量。 */
    @Override
    public void tick() {
        this.refreshVolume();
    }

    private void refreshVolume() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.level().dimension().equals(this.dimension)) {
            this.stop();
            return;
        }
        double distance = player.position().distanceTo(Vec3.atCenterOf(this.machinePos));
        float byDistance = (float) Mth.clamp(1.0D - distance / (double) SILENT_DISTANCE, 0.0D, 1.0D);
        boolean audible = this.stereo == HeadphoneSoundHandler.wantsStereo(player, this.machinePos);
        this.volume = Math.max(MAX_VOLUME * byDistance * (audible ? 1.0F : 0.0F), SILENT_VOLUME);
    }
}
