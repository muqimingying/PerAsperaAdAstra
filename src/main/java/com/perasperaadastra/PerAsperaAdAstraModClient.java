package com.perasperaadastra;

import com.perasperaadastra.client.CuriosHeadphonesRenderer;
import com.perasperaadastra.client.ChestedSkeletonHorseChestLayer;
import com.perasperaadastra.client.ChestedSkeletonHorseRenderer;
import com.perasperaadastra.client.DiscItemRenderer;
import com.perasperaadastra.client.DollEntityRenderer;
import com.perasperaadastra.client.DollItemRenderer;
import com.perasperaadastra.client.DollModel;
import com.perasperaadastra.client.DollRenderer;
import com.perasperaadastra.client.HeadphonesItemRenderer;
import com.perasperaadastra.client.HeadphonesModel;
import com.perasperaadastra.client.UglyFishRenderer;
import com.perasperaadastra.client.RecordPlayerItemRenderer;
import com.perasperaadastra.client.RecordPlayerRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import com.perasperaadastra.Disc;
import net.minecraft.core.Holder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * 只在客户端加载的代码放这里，专用服务端不会碰它。
 */
@Mod(value = PerAsperaAdAstraMod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID, value = Dist.CLIENT)
public class PerAsperaAdAstraModClient {

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Curios 是必需前置：耳机、大丑鱼玩偶都在头饰栏里，渲染交给 Curios 的渲染层
        event.enqueueWork(CuriosHeadphonesRenderer::register);
        event.enqueueWork(com.perasperaadastra.client.CuriosUglyFishDollRenderer::register);
        // 指南书：注册自定义的"随机聚光灯"页面类型（每秒从全部唱片里随机抽一张展示）
        event.enqueueWork(() -> vazkii.patchouli.client.book.ClientBookRegistry.INSTANCE.pageTypes.put(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "random_spotlight"),
                com.perasperaadastra.client.RandomSpotlightPage.class));
        PerAsperaAdAstraMod.LOGGER.info("[Per Aspera] 客户端启动完成");
    }

    /** 唱片机的动态渲染（转盘、唱片、唱臂）。 */
    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PerAsperaAdAstraMod.RECORD_PLAYER_BE.get(), RecordPlayerRenderer::new);
        event.registerBlockEntityRenderer(PerAsperaAdAstraMod.DOLL_BE.get(), DollRenderer::new);
        // 小嗵实体和摆件共用同一个模型
        event.registerEntityRenderer(PerAsperaAdAstraMod.DOLL_ENTITY.get(), DollEntityRenderer::new);
        // 驮箱骷髅马：骷髅马的模型和贴图，外加一层箱子
        event.registerEntityRenderer(PerAsperaAdAstraMod.CHESTED_SKELETON_HORSE.get(), ChestedSkeletonHorseRenderer::new);
        event.registerEntityRenderer(PerAsperaAdAstraMod.UGLY_FISH.get(), UglyFishRenderer::new);
    }

    /** 每一帧画界面之前，清空"这一帧已经画过哪些唱片"的记录（按 Shift 只在鼠标指着的那一格显示黑胶模型要用到）。 */
    @SubscribeEvent
    static void onScreenRender(ScreenEvent.Render.Pre event) {
        DiscItemRenderer.beginFrame();
    }

    /** 耳机模型与玩偶模型的几何定义。 */
    @SubscribeEvent
    static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HeadphonesModel.LAYER, HeadphonesModel::createLayer);
        event.registerLayerDefinition(DollModel.LAYER, DollModel::createLayer);
        event.registerLayerDefinition(ChestedSkeletonHorseChestLayer.LAYER, ChestedSkeletonHorseChestLayer::createLayer);
    }

    /**
     * 用 3D 模型画出来的物品：唱片机、每一张黑胶唱片、耳机。
     * 它们的模型 JSON 都写成 builtin/entity，游戏会改为调用这里的渲染器。
     */
    @SubscribeEvent
    static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new RecordPlayerItemRenderer();
            }
        }, PerAsperaAdAstraMod.RECORD_PLAYER_ITEM);
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new DiscItemRenderer();
            }
        }, PerAsperaAdAstraMod.DISC_ITEMS.toArray(Holder[]::new));
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new HeadphonesItemRenderer();
            }
        }, PerAsperaAdAstraMod.HEADPHONES);
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new DollItemRenderer();
            }
        }, PerAsperaAdAstraMod.DOLL_ITEMS.toArray(Holder[]::new));
    }

    /**
     * 额外登记 41 张"纯封面"的平面模型。它们不会被任何方块或物品直接引用，
     * 不登记的话游戏不会加载；唱片渲染器在物品栏里借用它们来显示完整的封面。
     */
    @SubscribeEvent
    static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (Disc disc : Disc.ALL) {
            event.register(DiscItemRenderer.coverModelLocation(disc));
        }
    }
}
