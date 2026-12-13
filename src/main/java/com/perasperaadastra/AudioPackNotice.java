package com.perasperaadastra;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 音频是单独发布的模组（见工程里的 {@code audio-mod}），没装的时候唱片会一声不响。
 * <p>
 * 这里在进入世界后检查一次能不能读到音频文件，读不到就在聊天栏提醒一句，
 * 免得玩家以为是模组坏了。只提示一次，装了音频包就什么都不做。
 */
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID, value = Dist.CLIENT)
public class AudioPackNotice {

    /** 随便挑一首歌的文件来探路：读得到就说明音频包在。 */
    private static final ResourceLocation PROBE =
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "sounds/disc_01.ogg");

    private static Boolean available;
    private static boolean warned;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (warned || minecraft.player == null) {
            return;
        }
        if (available == null) {
            available = minecraft.getResourceManager().getResource(PROBE).isPresent();
        }
        if (!available) {
            warned = true;
            minecraft.player.displayClientMessage(
                    Component.translatable("message." + PerAsperaAdAstraMod.MODID + ".audio_missing")
                            .withStyle(ChatFormatting.YELLOW), false);
        }
    }
}
