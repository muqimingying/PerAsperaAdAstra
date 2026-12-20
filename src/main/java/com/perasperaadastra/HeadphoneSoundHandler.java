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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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
    /**
     * 之前听过、后来因为摘耳机、走远、切到别的维度没戴耳机或音量为 0 而停掉的唱片机：机器 → 那一刻的播放进度。
     * 唱片机还在放的时候，之后任何时候戴上绑定这台机器的耳机（哪怕人在别的维度、离得很远），
     * 都能按这里记的时间和进度推算出它现在放到哪儿，接着放。
     */
    private record Session(ResourceLocation location, float songLength, float offsetSeconds, long anchoredAtMillis) {
    }
    private static final Map<Machine, Session> SUSPENDED = new HashMap<>();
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
    /**
     * 最近一次看到的 LocalPlayer 实例。切换维度、死亡重生时游戏会新建一个 LocalPlayer，
     * 新玩家身上的 Curios 饰品数据要等同步包到了才有——在这之前去查只会查到"什么都没戴"。
     */
    private static LocalPlayer lastSeenPlayer;
    /** 当前这个"刚换上来"的玩家实例，以及换的时间（毫秒）。 */
    private static LocalPlayer recentPlayerSwap;
    private static long playerSwappedAtMillis = 0L;
    /** 每台唱片机最近一次确认"玩家戴着绑定它的耳机"的系统时间（毫秒）。 */
    private static final Map<Machine, Long> HEAD_CONFIRMED_AT = new HashMap<>();
    /** 换玩家之后 Curios 数据可能还没同步的宽限时间（毫秒）：这期间查不到耳机就先沿用换之前的结果。 */
    private static final long HEAD_SYNC_GRACE_MILLIS = 3000L;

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
        if (!isNear(player, pos) && !wantsStereo(player, dimension, pos)) {
            event.setSound(null);
            return;
        }
        Machine machine = new Machine(dimension, pos);
        Tracks old = PLAYING.get(machine);
        if (old != null) {
            // 这台机器还有旧音轨登记着：不管是换了一张唱片，还是上一次的同一条音轨还残留着，
            // 都先彻底停掉旧的，再按这次起播的要求重新放。
            // 以前同一条音轨会被当成"已经在播"直接忽略这次起播：这样一旦旧音轨没被清理掉，
            // 取出唱片再放回去时就会一直听着上一次的播放（从上一次的进度接着放）。
            stopTracks(minecraft, old);
            PLAYING.remove(machine);
            PerAsperaAdAstraMod.LOGGER.debug("[Per Aspera] 唱片机重新起播（替换旧音轨）：{} @ {}", location, pos);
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
        if (isChunkLoaded(level, pos) && level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity be) {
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
        SUSPENDED.remove(machine);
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
            SUSPENDED.clear();
            HEAD_CONFIRMED_AT.clear();
            cleanupTimer = 0;
            cachedHeadPlayer = null;
            cachedHeadGameTime = Long.MIN_VALUE;
            cachedHead = ItemStack.EMPTY;
            lastSeenPlayer = null;
            recentPlayerSwap = null;
            playerSwappedAtMillis = 0L;
            com.perasperaadastra.client.UglyFishDollSprayState.clear();
            return;
        }
        // 清理很久以前留下的耳机确认记录，别让这张表无限变大
        HEAD_CONFIRMED_AT.entrySet().removeIf(entry -> net.minecraft.Util.getMillis() - entry.getValue() > 60_000L);
        // 频繁检查：唱片被取走、方块被破坏、区块卸载、走远或曲子放完后，把还在响的声音停掉
        if (++cleanupTimer >= 2) {
            cleanupTimer = 0;
            stopDeadSounds(minecraft);
        }
    }

    /**
     * 这名玩家此刻对这台唱片机是否应该听双声道：
     * Curios 头饰栏里戴着耳机，并且这副耳机绑定在这台唱片机上。
     * 只看耳机绑定的是哪台机器，不管玩家此刻在哪个维度、离多远——无线传声不分维度也不分距离。
     *
     * @param machineDimension 唱片机所在的维度
     */
    public static boolean wantsStereo(LocalPlayer player, ResourceKey<Level> machineDimension, BlockPos pos) {
        long now = net.minecraft.Util.getMillis();
        if (player != lastSeenPlayer) {
            // 换了个 LocalPlayer 实例（切换维度、死亡重生时游戏会新建玩家实体）
            recentPlayerSwap = lastSeenPlayer == null ? null : player;
            playerSwappedAtMillis = now;
            lastSeenPlayer = player;
        }
        if (isHeadphoneBound(player, machineDimension, pos)) {
            HEAD_CONFIRMED_AT.put(new Machine(machineDimension, pos), now);
            return true;
        }
        if (player == recentPlayerSwap && now - playerSwappedAtMillis < HEAD_SYNC_GRACE_MILLIS) {
            Long confirmedAt = HEAD_CONFIRMED_AT.get(new Machine(machineDimension, pos));
            // 换玩家之前刚确认过戴着这副耳机、而新玩家的 Curios 数据可能还没同步到：
            // 先当作还戴着，等同步到了再按查到的结果算。否则切换维度后音轨会因为"没查到耳机"被当场停掉，
            // 回到主世界时只能靠方块实体存档里的旧进度重播，听起来就是没接上。
            if (confirmedAt != null && playerSwappedAtMillis - confirmedAt < HEAD_SYNC_GRACE_MILLIS) {
                return true;
            }
        }
        return false;
    }

    /** 这名玩家此刻的实际头饰栏里，是否戴着绑定到这台唱片机的耳机。 */
    private static boolean isHeadphoneBound(LocalPlayer player, ResourceKey<Level> machineDimension, BlockPos pos) {
        ItemStack head = currentHead(player);
        return head.is(PerAsperaAdAstraMod.HEADPHONES.get())
                && HeadphonesItem.isBoundTo(head, machineDimension, pos);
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

    /**
     * 客户端这个坐标的区块是否真的加载着。
     * <p>
     * 不能用 {@code level.hasChunkAt(pos)}：客户端 {@code ClientLevel} 把它写死成永远返回 true，
     * 区块被卸载后它照样返回 true。用它来判断的话，"区块没加载时戴着耳机继续远距离收听"的分支
     * 永远走不到，区块一卸载音轨就会被当成"唱片机里没有唱片"停掉。
     */
    public static boolean isChunkLoaded(Level level, BlockPos pos) {
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4,
                net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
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
        // 这次清理里需要重新起播的音轨，遍历结束后再处理（遍历中往 PLAYING 里放回条目会触发并发修改异常）
        List<Runnable> restarts = new ArrayList<>();
        long gameTime = level.getGameTime();
        Iterator<Map.Entry<Machine, Tracks>> iterator = PLAYING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Machine, Tracks> entry = iterator.next();
            Machine machine = entry.getKey();
            Tracks tracks = entry.getValue();
            // 玩家的维度是否就是唱片机所在的维度；不在同一维度时看不到方块、方块实体也不加载
            boolean inCurrentDimension = level.dimension().equals(machine.dimension());
            boolean chunkLoaded = inCurrentDimension && isChunkLoaded(level, machine.pos());
            // 戴着绑定这台机器的耳机就算无线收听：不管离多远，人在别的维度也算
            boolean remote = wantsStereo(player, machine.dimension(), machine.pos());
            RecordPlayerBlockEntity blockEntity = chunkLoaded
                    && level.getBlockEntity(machine.pos()) instanceof RecordPlayerBlockEntity be ? be : null;
            // 区块加载着就照常核对唱片还在不在；区块没加载/不在这个维度时看不到方块，戴着绑定耳机就当作唱片还在
            boolean hasRecord = chunkLoaded
                    ? blockEntity != null && !blockEntity.getTheItem().isEmpty()
                    : remote;
            boolean tooFar = chunkLoaded && hasRecord
                    && !isNear(player, machine.pos()) && !remote;
            boolean soundAlive = !volumeOff && (minecraft.getSoundManager().isActive(tracks.mono())
                    || (tracks.stereo() != null && minecraft.getSoundManager().isActive(tracks.stereo())));
            if (soundAlive && hasRecord && !tooFar) {
                // 播放正常：清掉重试间隔，万一之后被意外停掉可以马上续上
                RETRY_AT.remove(machine);
                continue;
            }
            stopTracks(minecraft, tracks);
            iterator.remove();
            // 两条音轨以一个实例为准：取最近还活着的那条。
            // 人在别的维度或区块没加载时，某一条可能早已停掉（进度停在停下的那一刻），
            // 拿它算进度会得到过期的时间点，续播时就会跳回之前的进度。
            RecordSoundInstance marker = latestTrack(tracks);
            if (chunkLoaded && (blockEntity == null || blockEntity.getTheItem().isEmpty())) {
                // 唱片已经不在机器里了：之前记的进度作废
                SUSPENDED.remove(machine);
                REMOTE_ENDED.remove(machine);
                continue;
            }
            if (volumeOff || !hasRecord || tooFar) {
                // 只是暂时听不了（音量为 0 / 没戴耳机又离得远 / 在别的维度没戴耳机）：唱片机还在放，
                // 记下它此刻放到了哪儿。之后戴上绑定这台机器的耳机，随时可以从推算出的当前位置接着听。
                if (marker.getSongLengthSeconds() > 0.0F) {
                    // 音轨名一律用单声道那条的（disc_XX）：立体声那条是 disc_XX_stereo，不能拿来当初曲目编号
                    SUSPENDED.put(machine, new Session(tracks.mono().getLocation(), marker.getSongLengthSeconds(),
                            marker.progressSeconds(), marker.lastAliveMillis()));
                }
                continue;
            }
            SUSPENDED.remove(machine);
            boolean finished = marker.likelyFinished();
            if (finished) {
                if (chunkLoaded && blockEntity != null) {
                    // 唱片还在机器里、声音却已经结束：说明这首曲子放完了，不要再自动从头播放。
                    // 走远被停、音量调 0 被停都不算放完，这些情况下唱片机方块实体会在条件满足时重新起播。
                    blockEntity.clientSongEnded();
                } else {
                    // 区块没加载或人在别的维度，靠耳机远距离听完了：记下来，等回到唱片机所在维度、
                    // 区块重新加载后直接切到"放完"状态，不再重播
                    REMOTE_ENDED.put(machine, tracks.mono().getLocation());
                }
            } else if (marker.getSongLengthSeconds() > 0.0F && AudioPackNotice.audioAvailable(minecraft)) {
                // 曲子还没放完，声音却被外部停掉了：切换维度时原版会把所有声音全部停掉
                // （Minecraft#setLevel 里调用了 soundManager.stop()）。戴着绑定耳机还在听着，就从停下的位置接着放。
                Long retryAt = RETRY_AT.get(machine);
                if (retryAt == null || gameTime >= retryAt) {
                    RETRY_AT.put(machine, gameTime + RETRY_INTERVAL_TICKS);
                    final Machine restartMachine = machine;
                    final ResourceLocation restartLocation = tracks.mono().getLocation();
                    final float restartOffset = marker.progressSeconds();
                    final float restartLength = marker.getSongLengthSeconds();
                    restarts.add(() -> startTracks(minecraft, restartMachine, restartLocation, restartOffset, restartLength));
                }
            }
        }
        // 之前因为摘耳机、走远或切维度而停掉的唱片机：只要唱片机还在放，现在戴着绑定它的耳机就接着听。
        // 按记下的时间和进度推算出它此刻放到哪儿（不戴耳机的那段时间照样算在播放时间里）。
        long now = net.minecraft.Util.getMillis();
        Iterator<Map.Entry<Machine, Session>> suspendedIterator = SUSPENDED.entrySet().iterator();
        while (suspendedIterator.hasNext()) {
            Map.Entry<Machine, Session> entry = suspendedIterator.next();
            Machine machine = entry.getKey();
            Session session = entry.getValue();
            if (PLAYING.containsKey(machine)) {
                // 已经在放了（比如唱片机方块实体刚把它接上）
                suspendedIterator.remove();
                continue;
            }
            boolean inCurrentDimension = level.dimension().equals(machine.dimension());
            boolean chunkLoaded = inCurrentDimension && isChunkLoaded(level, machine.pos());
            RecordPlayerBlockEntity blockEntity = chunkLoaded
                    && level.getBlockEntity(machine.pos()) instanceof RecordPlayerBlockEntity be ? be : null;
            if (chunkLoaded && (blockEntity == null || blockEntity.getTheItem().isEmpty() || blockEntity.isClientPlayedOut())) {
                // 看得到唱片机：唱片不在了或已经放完，这条记录作废
                suspendedIterator.remove();
                continue;
            }
            float offset = session.offsetSeconds() + Math.max(0L, now - session.anchoredAtMillis()) / 1000.0F;
            if (session.songLength() > 0.0F && offset >= session.songLength() - 0.5F) {
                // 按时间推算，这首曲子已经放完了：不能再从头/半路重播
                suspendedIterator.remove();
                if (chunkLoaded && blockEntity != null) {
                    blockEntity.clientSongEnded();
                } else {
                    REMOTE_ENDED.put(machine, session.location());
                }
                continue;
            }
            if (volumeOff || !AudioPackNotice.audioAvailable(minecraft)
                    || !wantsStereo(player, machine.dimension(), machine.pos())) {
                continue;
            }
            Long retryAt = RETRY_AT.get(machine);
            if (retryAt != null && gameTime < retryAt) {
                continue;
            }
            RETRY_AT.put(machine, gameTime + RETRY_INTERVAL_TICKS);
            suspendedIterator.remove();
            final Machine resumeMachine = machine;
            final ResourceLocation resumeLocation = session.location();
            final float resumeOffset = offset;
            final float resumeLength = session.songLength();
            restarts.add(() -> startTracks(minecraft, resumeMachine, resumeLocation, resumeOffset, resumeLength));
        }
        for (Runnable restart : restarts) {
            restart.run();
        }
    }

    /** 这台唱片机的两条音轨里，最近还活着的那一条（拿它算播放进度和曲长）。 */
    private static RecordSoundInstance latestTrack(Tracks tracks) {
        RecordSoundInstance latest = tracks.mono();
        if (tracks.stereo() != null && tracks.stereo().lastAliveMillis() > latest.lastAliveMillis()) {
            latest = tracks.stereo();
        }
        return latest;
    }

    /**
     * 创建一台唱片机的两条音轨并从指定的位置开始放（不经过服务端 1010 事件）。
     * 切换维度后原版会把所有声音停掉，靠这里把还在播的唱片从停下的位置接上。
     */
    private static void startTracks(Minecraft minecraft, Machine machine, ResourceLocation monoLocation,
                                    float offsetSeconds, float songLength) {
        // 传进来的一定要是单声道那条的音轨名（disc_XX）；万一传成了立体声的名字（disc_XX_stereo），
        // 拼出来会变成 disc_XX_stereo_stereo，找不到音轨，结果立体声那条缺失、单声道又放的是立体声文件
        String path = monoLocation.getPath();
        if (path.endsWith(STEREO_SUFFIX)) {
            path = path.substring(0, path.length() - STEREO_SUFFIX.length());
        }
        ResourceLocation canonicalMono = ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, path);
        ResourceLocation stereoLocation = ResourceLocation.fromNamespaceAndPath(
                PerAsperaAdAstraMod.MODID, path + STEREO_SUFFIX);
        RecordSoundInstance stereo = BuiltInRegistries.SOUND_EVENT.containsKey(stereoLocation)
                ? new RecordSoundInstance(stereoLocation, machine.dimension(), machine.pos(), true) : null;
        RecordSoundInstance mono = new RecordSoundInstance(canonicalMono, machine.dimension(), machine.pos(), false);
        float offset = Math.max(0.0F, offsetSeconds);
        PerAsperaAdAstraMod.LOGGER.debug("[Per Aspera] 唱片机接着播放：{} @ {} 从第 {} 秒开始{}",
                canonicalMono, machine.pos(), String.format("%.1f", offset), stereo == null ? "（缺少立体声音轨）" : "");
        mono.setSongLength(songLength);
        mono.setStartOffsetSeconds(offset);
        if (stereo != null) {
            stereo.setSongLength(songLength);
            stereo.setStartOffsetSeconds(offset);
        }
        PLAYING.put(machine, new Tracks(mono, stereo));
        REMOTE_ENDED.remove(machine);
        SUSPENDED.remove(machine);
        if (stereo != null) {
            // 立体声那条的路径以 _stereo 结尾，不会被 onPlaySound 当成新的唱片起播
            minecraft.getSoundManager().play(stereo);
        }
        // 自己创建的 RecordSoundInstance 传进声音引擎时 onPlaySound 会直接放过，不会重复建音轨
        minecraft.getSoundManager().play(mono);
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
        Tracks active = PLAYING.get(machine);
        if (active != null) {
            // 音轨已经在放（比如戴着绑定耳机从别的维度一路听回来）：让方块实体里的动画进度跟上音轨的实际进度。
            // 区块存档里的播放进度只停在当初离开这里的时候，不校正的话黑胶和唱臂会从旧位置开始转，和声音对不上。
            RecordSoundInstance activeTrack = latestTrack(active);
            if (level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playing && !playing.getTheItem().isEmpty()
                    && !playing.isClientPlayedOut() && activeTrack.getSongLengthSeconds() > 0.0F) {
                long trackTicks = Math.max(0L, (long) (activeTrack.progressSeconds() * 20.0F));
                long shownTicks = playing.clientSongStartGameTime() >= 0L
                        ? Math.max(0L, level.getGameTime() - playing.clientSongStartGameTime()) : Long.MIN_VALUE;
                // 方块实体刚从区块数据读出来时还没有动画起点（-1），直接按音轨进度设上；
                // 已经有起点、且差得不多就不动它：每刻都重设起点会让转动的黑胶轻微抖一下
                if (shownTicks == Long.MIN_VALUE || Math.abs(trackTicks - shownTicks) > 20L) {
                    playing.clientPlaybackStarted(level.getGameTime(), trackTicks);
                }
            }
            return;
        }
        if (!hasRecord(level, pos)) {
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
        // 之前戴着耳机听过、后来因为摘耳机/走远/切维度停掉的：这里记的进度比区块存档里的新，优先按它推算
        RecordPlayerBlockEntity blockEntity = (RecordPlayerBlockEntity) level.getBlockEntity(pos);
        float sessionOffsetSeconds = -1.0F;
        Session session = SUSPENDED.get(machine);
        if (session != null) {
            if (!session.location().equals(trackOf(blockEntity.getTheItem()))) {
                // 唱片换过了，之前的记录作废
                SUSPENDED.remove(machine);
            } else {
                float offset = session.offsetSeconds()
                        + Math.max(0L, net.minecraft.Util.getMillis() - session.anchoredAtMillis()) / 1000.0F;
                if (session.songLength() > 0.0F && offset >= session.songLength() - 0.5F) {
                    // 按时间推算，这首曲子已经放完了：直接切到"放完"，不要重播
                    SUSPENDED.remove(machine);
                    blockEntity.clientSongEnded();
                    return;
                }
                sessionOffsetSeconds = offset;
            }
        }
        if (minecraft.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0.0F
                || minecraft.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F
                || !AudioPackNotice.audioAvailable(minecraft)
                || (!isNear(player, pos) && !wantsStereo(player, level.dimension(), pos))) {
            return;
        }
        long gameTime = level.getGameTime();
        Long retryAt = RETRY_AT.get(machine);
        if (retryAt != null && gameTime < retryAt) {
            return;
        }
        RETRY_AT.put(machine, gameTime + RETRY_INTERVAL_TICKS);
        final float sessionOffset = sessionOffsetSeconds;
        JukeboxSong.fromStack(level.registryAccess(), blockEntity.getTheItem()).ifPresent(song -> {
            // 1010 事件的第四个参数是歌曲在 JUKEBOX_SONG 注册表里的数字 id（原版 JukeboxSongPlayer.play 传的就是它），
            // 不能写死成 0，否则会解析成原版第 0 号唱片。
            int songId = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG)
                    .getId(song.value());
            if (songId >= 0) {
                // 本地续播：把要接着放的位置明确传给 onPlaySound
                long offsetTicks;
                if (sessionOffset >= 0.0F) {
                    offsetTicks = (long) (sessionOffset * 20.0F);
                    SUSPENDED.remove(machine);
                } else {
                    offsetTicks = Math.max(0L, blockEntity.consumeClientOffsetTicks(gameTime));
                }
                resumeOffsetTicks = Math.max(0L, offsetTicks);
                try {
                    minecraft.levelRenderer.levelEvent(1010, pos, songId);
                } finally {
                    resumeOffsetTicks = -1L;
                }
            }
        });
    }
}