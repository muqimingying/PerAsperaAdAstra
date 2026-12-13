package com.perasperaadastra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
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
 */
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID, value = Dist.CLIENT)
public class HeadphoneSoundHandler {

    private static final String STEREO_SUFFIX = "_stereo";
    /** 同一台唱片机的两条音轨：单声道和立体声（没有立体声音轨时为 null）。 */
    private record Tracks(RecordSoundInstance mono, RecordSoundInstance stereo) {
    }

    /** 唱片机的坐标 → 这台机器此刻正在播的两条音轨。 */
    private static final Map<BlockPos, Tracks> PLAYING = new HashMap<>();
    private static int cleanupTimer = 0;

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
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        BlockPos pos = BlockPos.containing(original.getX(), original.getY(), original.getZ());
        if (PLAYING.containsKey(pos)) {
            // 这台唱片机的两条音轨已经在播了，不再放第三条
            event.setSound(null);
            return;
        }
        ResourceKey<Level> dimension = player.level().dimension();
        RecordSoundInstance stereo = null;
        ResourceLocation stereoLocation = ResourceLocation.fromNamespaceAndPath(
                PerAsperaAdAstraMod.MODID, path + STEREO_SUFFIX);
        if (BuiltInRegistries.SOUND_EVENT.containsKey(stereoLocation)) {
            stereo = new RecordSoundInstance(stereoLocation, dimension, pos, true);
        } else {
            PerAsperaAdAstraMod.LOGGER.warn("[Per Aspera] 缺少立体声音轨：{}", stereoLocation);
        }
        RecordSoundInstance mono = new RecordSoundInstance(location, dimension, pos, false);
        PLAYING.put(pos, new Tracks(mono, stereo));
        if (stereo != null) {
            Minecraft.getInstance().getSoundManager().play(stereo);
        }
        event.setSound(mono);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            PLAYING.clear();
            cleanupTimer = 0;
            return;
        }
        // 频繁检查：唱片被取走、方块被破坏、区块卸载或曲子放完后，把还在响的声音停掉
        if (++cleanupTimer >= 2) {
            cleanupTimer = 0;
            stopDeadSounds(minecraft);
        }
    }

    /**
     * 这名玩家此刻对这台唱片机是否应该听双声道：
     * 头盔位戴着耳机，并且这副耳机绑定在同一个维度的这台唱片机上。
     */
    public static boolean wantsStereo(LocalPlayer player, BlockPos pos) {
        // 耳机可能在原版头盔位，也可能（装了 Curios 时）在头饰栏里
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!head.is(PerAsperaAdAstraMod.HEADPHONES.get())
                && ModList.get().isLoaded(HeadphonesItem.CURIOS_MODID)) {
            head = CuriosBridge.findHeadphones(player);
        }
        return head.is(PerAsperaAdAstraMod.HEADPHONES.get())
                && HeadphonesItem.isBoundTo(head, player.level().dimension(), pos);
    }

    private static boolean hasRecord(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity player
                && !player.getTheItem().isEmpty();
    }

    private static void stopDeadSounds(Minecraft minecraft) {
        Level level = minecraft.level;
        Iterator<Map.Entry<BlockPos, Tracks>> iterator = PLAYING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Tracks> entry = iterator.next();
            Tracks tracks = entry.getValue();
            boolean soundAlive = minecraft.getSoundManager().isActive(tracks.mono())
                    || (tracks.stereo() != null && minecraft.getSoundManager().isActive(tracks.stereo()));
            if (level != null && soundAlive && hasRecord(level, entry.getKey())) {
                continue;
            }
            minecraft.getSoundManager().stop(tracks.mono());
            if (tracks.stereo() != null) {
                minecraft.getSoundManager().stop(tracks.stereo());
            }
            // 只发一次停止指令的话，刚开始播放的那一小段时间里停止会被随后的播放盖过去（音乐一直放到曲子结束）。
            // 所以把两条音轨标成"已停止"：它们每一刻都会再要求停一次，直到声音引擎确认停掉为止。
            tracks.mono().requestStop();
            if (tracks.stereo() != null) {
                tracks.stereo().requestStop();
            }
            iterator.remove();
            // 唱片还在机器里、声音却已经结束：说明这首曲子放完了，不要再自动从头播放
            if (level != null && hasRecord(level, entry.getKey())) {
                ((RecordPlayerBlockEntity) level.getBlockEntity(entry.getKey())).clientSongEnded();
            }
        }
    }

    /**
     * 这台唱片机正在播放、却没有登记在册的声音（例如玩家离开后又回到这片区域）：
     * 游戏读入方块实体时不会自己重新开始播放，这里让它从头播放。
     */
    public static void resumeIfSilent(BlockPos pos) {
        if (PLAYING.containsKey(pos)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null || !hasRecord(level, pos)) {
            return;
        }
        RecordPlayerBlockEntity player = (RecordPlayerBlockEntity) level.getBlockEntity(pos);
        JukeboxSong.fromStack(level.registryAccess(), player.getTheItem())
                .ifPresent(song -> minecraft.levelRenderer.levelEvent(1010, pos, 0));
    }

    /** 头盔位或 Curios 槽位里任意一处有耳机，即视为戴着。 */
    public static boolean isWearingHeadphones(net.minecraft.world.entity.player.Player player) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(PerAsperaAdAstraMod.HEADPHONES.get())) {
            return true;
        }
        return ModList.get().isLoaded(HeadphonesItem.CURIOS_MODID) && CuriosBridge.isWearingHeadphones(player);
    }
}
