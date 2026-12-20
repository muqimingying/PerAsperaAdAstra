package com.perasperaadastra;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：某个玩家头上的大丑鱼玩偶开始洒水（要升起一格）了。
 * <p>
 * 客户端只拿它来播放头顶动画（{@code UglyFishDollSprayState} + {@code CuriosUglyFishDollRenderer}）。
 * 什么时候停在最高点开始洒水、什么时候落下停水，两边的刻数一样（{@link DollBlockEntity#SPRAY_TICKS}），
 * 所以只需要发这一个"开始"的包，其余客户端自己按时钟走完。
 */
public record UglyFishDollSprayPayload(int entityId) implements CustomPacketPayload {

    public static final Type<UglyFishDollSprayPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "ugly_fish_doll_spray"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UglyFishDollSprayPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, UglyFishDollSprayPayload::entityId,
                    UglyFishDollSprayPayload::new);

    @Override
    public Type<UglyFishDollSprayPayload> type() {
        return TYPE;
    }

    /** 在客户端主线程执行：记下这名玩家的洒水开始时刻。 */
    public static void handle(UglyFishDollSprayPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.perasperaadastra.client.UglyFishDollSprayState.start(payload.entityId()));
    }
}