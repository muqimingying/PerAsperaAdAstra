package com.perasperaadastra.audio;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * 音频包的壳：这个模组自己没有玩法，只把 jar 里的音频注册成一个内置资源包。
 * <p>
 * 注册时 {@code alwaysActive = true}，所以玩家装上就能听到声音，不用去"选项 → 资源包"里手动启用，
 * 也没法在界面上关掉。音频放在 {@code resourcepacks/perasperaadastra_audio/} 下，
 * 里面的资源命名空间仍是 {@code perasperaadastra}，由主模组注册的声音事件引用。
 * <p>
 * 位置取 {@link Pack.Position#TOP}：万一玩家还装了别的音效包，这里的声音优先。
 */
@Mod(AudioPackMod.MODID)
public class AudioPackMod {

    public static final String MODID = "perasperaadastra_audio";

    /** jar 内音频包的位置，对应 {@code src/main/resources} 下的同名目录。 */
    private static final String PACK_PATH = "resourcepacks/perasperaadastra_audio";

    public AudioPackMod(IEventBus modEventBus) {
        modEventBus.addListener(this::onAddPackFinders);
    }

    private void onAddPackFinders(AddPackFindersEvent event) {
        // 只管客户端的资源包；服务端的数据包列表不碰
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(MODID, PACK_PATH),
                PackType.CLIENT_RESOURCES,
                Component.literal("循此苦旅 以达天际 · 音频包"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP);
    }
}
