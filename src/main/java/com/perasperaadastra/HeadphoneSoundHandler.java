package com.perasperaadastra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 唱片的声音：没戴耳机时听单声道，戴着已绑定的耳机时听立体声。
 * <p>
 * 唱片走原版 {@code levelEvent 1010} 播放。游戏只准备了"放在唱片机位置上的单声道声音"，
 * 这里在它开始播放之前把它换成 {@link RecordSoundInstance}：单声道和立体声两条音轨同时播放，
 * 按玩家此刻戴着什么决定放出哪一条。戴上或摘下耳机、或者把耳机绑定到别的唱片机时，
 * 只是切换两条音轨的音量，音乐不会中断，也不会从头开始。
 * <p>
 * 游戏只在"取出唱片"时按位置停掉它自己登记过的声音，这里换过的声音它不认识，
 * 所以这个类自己记下每台唱片机正在播的声音（{@link #PLAYING}），唱片被取走或曲子放完后由这里停掉。
 * <p>
 * 离唱片机很远的唱片机不在本地建音轨（听不见，没必要静音解码整首歌）；
 * 玩家走近、音量调回来、资源重载之后，由唱片机方块实体调用 {@link #resumeIfSilent} 从当前进度接着放。
 */
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID, value = Dist.CLIENT)
public class HeadphoneSoundHandler {

    private static final String STEREO_SUFFIX = "_stereo";
    /**
     * 离唱片机超过这个距离（格）、又没戴绑定到这台唱片机的耳机时，本地直接不播/停掉：
     * 本来 30 格以外就听不见。走近之后会自动从当前进度接着放。
     */
    private static final double FAR_DISTANCE = 64.0D;
    /** 本地重试起播的最短间隔（刻）：声音意外被停掉时不至于每刻都重来一次。 */
    private static final long RETRY_INTERVAL_TICKS = 20L;

    /** 同一台唱片机的两条音轨：单声道和立体声（没有立体声音轨时为 null）。 */
    private record Tracks(RecordSoundInstance mono, RecordSoundInstance stereo) {
    }

    /** 唱片机的位置要连维度一起记，否则不同维度里同一坐标的两台机器会互相干扰。 */
    private record Machine(ResourceKey<Level> dimension, BlockPos pos) {
    }

    /** 唱片机（维度 + 坐标）→ 这台机器此刻正在播的两条音轨。 */
    private static final Map<Machine, Tracks> PLAYING = new HashMap<>();
    /** 上次尝试为某台唱片机重新起播的游戏刻，用来限制重试频率。 */
    private static final Map<Machine, Long> RETRY_AT = new HashMap<>();
    /**
     * 区块没加载时戴着耳机远距离听完了的唱片：机器 → 放完的那条音轨。
     * 玩家走回来、区块重新加载后，唱片机方块实体里存的进度还停在离开时的位置，
     * 靠这个记下"已经放完了"，不要再从那里重播一遍，直接让唱臂回到托架。
     */
    private static final Map<Machine, ResourceLocation> REMOTE_ENDED = new HashMap<>();
    private static int cleanupTimer = 0;
    /**
     * 由 {@link #resumeIfSilent} 本地续播时，明确告诉 {@link #onPlaySound} 这次起播要从第几刻接着放。
     * 只有"本地续播"才带进度；服务端发来的 1010（新唱片刚放上去）一律从头放，-1 表示不是续播。
     */
    private static long resumeOffsetTicks = -1L;

    /** 当前戴着的耳机及其所在的游戏刻：每刻最多查一次 Curios，避免两条音轨各自重复查。 */
    private static LocalPlayer cachedHeadPlayer;
    private static long cachedHeadGameTime = Long.MIN_VALUE;
    private static ItemStack cachedHead = ItemStack.EMPTY;

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        SoundInstance original = event.getOriginalSound();
        if (original == null || original instanceof RecordSoundInstance) {
            return;
        }
        ResourceLocation location = original.getLocation();
        if (!PerAsperaAdAstraMod.MODID.equals(location.getNamespace())) {
            return;
        }
        String path = location.getPath();
        // 只管唱片：游戏自己放出来的唱片声音是单声道的，文件名不带 _stereo
        if (!path.startsWith("disc_") || path.endsWith(STEREO_SUFFIX)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        BlockPos pos = BlockPos.containing(original.getX(), original.getY(), original.getZ());
        Level level = player.level();
        ResourceKey<Level> dimension = level.dimension();
        // 离得很远、也没戴绑定到这台唱片机的耳机：本地听不见，不建音轨；走近后由 resumeIfSilent 从当前进度接上
        if (!isNear(player, pos) && !wantsStereo(player, pos)) {
            event.setSound(null);
            return;
        }
        Machine machine = new Machine(dimension, pos);
        Tracks old = PLAYING.get(machine);
        if (old != null) {
            if (old.mono().getLocation().equals(location)) {
                // 这台唱片机的同一条音轨已经在播了，不再放第二条
                event.setSound(null);
                return;
            }
            // 这台机器换了一张唱片，旧音轨还没来得及被清理：马上停掉旧的，换新的
            stopTracks(minecraft, old);
            PLAYING.remove(machine);
        }
        RecordSoundInstance stereo = null;
        ResourceLocation stereoLocation = ResourceLocation.fromNamespaceAndPath(
                PerAsperaAdAstraMod.MODID, path + STEREO_SUFFIX);
        if (BuiltInRegistries.SOUND_EVENT.containsKey(stereoLocation)) {
            stereo = new RecordSoundInstance(stereoLocation, dimension, pos, true);
        } else {
            PerAsperaAdAstraMod.LOGGER.warn("[Per Aspera] 缺少立体声音轨：{}", stereoLocation);
        }
        RecordSoundInstance mono = new RecordSoundInstance(location, dimension, pos, false);
        // 记下这首曲子有多长，用来区分"曲子放完了"和"玩家走远被引擎停掉"。
        // 只有本地续播（走近、音量调回、资源重载之后的 resumeIfSilent）才从当前进度接着放；
        // 服务端发来的 1010 是刚放上唱片（或服务端重新起播），一律从曲头开始放，
        // 不能再用方块实体里记住的客户端进度，否则取出唱片再放一次会接着上一次的位置继续。
        if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity be) {
            final RecordSoundInstance stereoRef = stereo;
            long forcedOffset = resumeOffsetTicks;
            long offsetTicks = Math.max(0L, forcedOffset >= 0L ? forcedOffset : 0L);
            // 清掉方块实体里还没用掉的读档进度，避免之后误用
            be.consumeClientOffsetTicks(level.getGameTime());
            JukeboxSong.fromStack(level.registryAccess(), be.getTheItem()).ifPresent(song -> {
                float length = song.value().lengthInSeconds();
                float offsetSeconds = Math.min(offsetTicks / 20.0F, Math.max(0.0F, length));
                mono.setSongLength(length);
                mono.setStartOffsetSeconds(offsetSeconds);
                if (stereoRef != null) {
                    stereoRef.setSongLength(length);
                    stereoRef.setStartOffsetSeconds(offsetSeconds);
                }
            });
            // 黑胶的转角和唱针进度也从这次起播的位置数起
            be.clientPlaybackStarted(level.getGameTime(), offsetTicks);
        }
        PLAYING.put(machine, new Tracks(mono, stereo));
        REMOTE_ENDED.remove(machine);
        if (stereo != null) {
            minecraft.getSoundManager().play(stereo);
        }
        event.setSound(mono);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            PLAYING.clear();
            RETRY_AT.clear();
            REMOTE_ENDED.clear();
            cleanupTimer = 0;
            cachedHeadPlayer = null;
            cachedHeadGameTime = Long.MIN_VALUE;
            cachedHead = ItemStack.EMPTY;
            return;
        }
        // 频繁检查：唱片被取走、方块被破坏、区块卸载、走远或曲子放完后，把还在响的声音停掉
        if (++cleanupTimer >= 2) {
            cleanupTimer = 0;
            stopDeadSounds(minecraft);
        }
    }

    /**
     * 这名玩家此刻对这台唱片机是否应该听双声道：
     * Curios 头饰栏里戴着耳机，并且这副耳机绑定在同一个维度的这台唱片机上。
     */
    public static boolean wantsStereo(LocalPlayer player, BlockPos pos) {
        ItemStack head = currentHead(player);
        return head.is(PerAsperaAdAstraMod.HEADPHONES.get())
                && HeadphonesItem.isBoundTo(head, player.level().dimension(), pos);
    }

    /** 玩家此刻戴着的耳机；同一个游戏刻内重复调用直接用上次的结果。 */
    private static ItemStack currentHead(LocalPlayer player) {
        long gameTime = player.level().getGameTime();
        if (player != cachedHeadPlayer || gameTime != cachedHeadGameTime) {
            cachedHeadPlayer = player;
            cachedHeadGameTime = gameTime;
            cachedHead = CuriosBridge.findHeadphones(player);
        }
        return cachedHead;
    }

    /** 玩家是否在能听见唱片机单声道声音的距离内（比 20 格静音距离宽松，走远一些才停掉音轨）。 */
    private static boolean isNear(LocalPlayer player, BlockPos pos) {
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)
                <= FAR_DISTANCE * FAR_DISTANCE;
    }

    private static boolean hasRecord(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity player
                && !player.getTheItem().isEmpty();
    }

    /** 停掉一台唱片机的两条音轨，并让它们每一刻都继续要求停下，直到声音引擎确认停掉为止。 */
    private static void stopTracks(Minecraft minecraft, Tracks tracks) {
        minecraft.getSoundManager().stop(tracks.mono());
        if (tracks.stereo() != null) {
            minecraft.getSoundManager().stop(tracks.stereo());
        }
        // 只发一次停止指令的话，刚开始播放的那一小段时间里停止会被随后的播放盖过去（音乐一直放到曲子结束）。
        tracks.mono().requestStop();
        if (tracks.stereo() != null) {
            tracks.stereo().requestStop();
        }
    }

    private static void stopDeadSounds(Minecraft minecraft) {
        Level level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            return;
        }
        // 唱片音量或主音量为 0 时，声音引擎会直接停掉声道，但它的 isActive 之后还一直报"还在播"，
        // 这里自己按静音处理：把音轨清理掉，等音量调回来由唱片机方块实体重新起播（从当前进度接上）
        boolean volumeOff = minecraft.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0.0F
                || minecraft.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F;
        Iterator<Map.Entry<Machine, Tracks>> iterator = PLAYING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Machine, Tracks> entry = iterator.next();
            Machine machine = entry.getKey();
            Tracks tracks = entry.getValue();
            // 只检查玩家当前所在维度的唱片机；别的维度那台区块已卸载，查不到方块也不该被当成"曲子放完了"
            boolean inCurrentDimension = level.dimension().equals(machine.dimension());
            boolean chunkLoaded = inCurrentDimension && level.hasChunkAt(machine.pos());
            // 区块没加载（走得太远、区块暂停/卸载）时，戴着绑定这台机器的耳机仍然算在远距离无线收听
            boolean remote = inCurrentDimension && wantsStereo(player, machine.pos());
            RecordPlayerBlockEntity blockEntity = chunkLoaded
                    && level.getBlockEntity(machine.pos()) instanceof RecordPlayerBlockEntity be ? be : null;
            // 区块加载着就照常核对唱片还在不在；区块没加载时看不到方块，戴着绑定耳机就当作唱片还在
            boolean hasRecord = chunkLoaded
                    ? blockEntity != null && !blockEntity.getTheItem().isEmpty()
                    : remote;
            boolean tooFar = chunkLoaded && hasRecord
                    && !isNear(player, machine.pos()) && !remote;
            boolean soundAlive = !volumeOff && (minecraft.getSoundManager().isActive(tracks.mono())
                    || (tracks.stereo() != null && minecraft.getSoundManager().isActive(tracks.stereo())));
            if (inCurrentDimension && soundAlive && hasRecord && !tooFar) {
                // 播放正常：清掉重试间隔，万一之后被意外停掉可以马上续上
                RETRY_AT.remove(machine);
                continue;
            }
            stopTracks(minecraft, tracks);
            iterator.remove();
            if (inCurrentDimension && chunkLoaded && hasRecord && !tooFar && !volumeOff && tracks.mono().likelyFinished()) {
                // 唱片还在机器里、声音却已经结束：说明这首曲子放完了，不要再自动从头播放。
                // 走远被停、音量调 0 被停都不算放完，这些情况下唱片机方块实体会在条件满足时重新起播。
                blockEntity.clientSongEnded();
            } else if (inCurrentDimension && !chunkLoaded && hasRecord && tracks.mono().likelyFinished()) {
                // 区块没加载，靠耳机远距离听完了：记下来，等区块重新加载后直接切到"放完"状态，不再重播
                REMOTE_ENDED.put(machine, tracks.mono().getLocation());
            }
        }
    }

    /** 这台机器上这张唱片对应的音轨（唱片物品的编号就是音轨名，如 disc_07）。 */
    private static ResourceLocation trackOf(ItemStack record) {
        return ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID,
                BuiltInRegistries.ITEM.getKey(record.getItem()).getPath());
    }

    /**
     * 这台唱片机正在播放、却没有登记在册的声音（例如玩家离开后又回到这片区域、音量调回、资源重载之后）：
     * 游戏读入方块实体时不会自己重新开始播放，这里让它从唱片机当前放到的位置接着播放。
     * 暂时听不了（音量 0、音频文件读不到、离得太远又没戴绑定耳机）时什么都不做，等条件满足再由方块实体来调。
     */
    public static void resumeIfSilent(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            return;
        }
        Machine machine = new Machine(level.dimension(), pos);
        if (PLAYING.containsKey(machine) || !hasRecord(level, pos)) {
            return;
        }
        // 这张唱片之前戴着耳机在远处（区块没加载时）听完了：直接切到"放完"，不要从离开时的旧进度重播
        ResourceLocation endedTrack = REMOTE_ENDED.get(machine);
        if (endedTrack != null) {
            if (level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity ended
                    && trackOf(ended.getTheItem()).equals(endedTrack)) {
                ended.clientSongEnded();
                return;
            }
            // 唱片换过了，之前那条记录作废
            REMOTE_ENDED.remove(machine);
        }
        if (minecraft.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0.0F
                || minecraft.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F
                || !AudioPackNotice.audioAvailable(minecraft)
                || (!isNear(player, pos) && !wantsStereo(player, pos))) {
            return;
        }
        long gameTime = level.getGameTime();
        Long retryAt = RETRY_AT.get(machine);
        if (retryAt != null && gameTime < retryAt) {
            return;
        }
        RETRY_AT.put(machine, gameTime + RETRY_INTERVAL_TICKS);
        RecordPlayerBlockEntity blockEntity = (RecordPlayerBlockEntity) level.getBlockEntity(pos);
        JukeboxSong.fromStack(level.registryAccess(), blockEntity.getTheItem()).ifPresent(song -> {
            // 1010 事件的第四个参数是歌曲在 JUKEBOX_SONG 注册表里的数字 id（原版 JukeboxSongPlayer.play 传的就是它），
            // 不能写死成 0，否则会解析成原版第 0 号唱片。
            int songId = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG)
                    .getId(song.value());
            if (songId >= 0) {
                // 本地续播：把方块实体记住的进度明确传给 onPlaySound，让它从这里接着放
                resumeOffsetTicks = Math.max(0L, blockEntity.consumeClientOffsetTicks(gameTime));
                try {
                    minecraft.levelRenderer.levelEvent(1010, pos, songId);
                } finally {
                    resumeOffsetTicks = -1L;
                }
            }
        });
    }
}