package com.perasperaadastra;

import com.perasperaadastra.client.CuriosHeadphonesRenderer;
import com.perasperaadastra.client.DiscItemRenderer;
import com.perasperaadastra.client.DollEntityRenderer;
import com.perasperaadastra.client.DollItemRenderer;
import com.perasperaadastra.client.DollModel;
import com.perasperaadastra.client.DollRenderer;
import com.perasperaadastra.client.HeadphonesItemRenderer;
import com.perasperaadastra.client.HeadphonesLayer;
import com.perasperaadastra.client.HeadphonesModel;
import com.perasperaadastra.client.RecordPlayerItemRenderer;
import com.perasperaadastra.client.RecordPlayerRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import com.perasperaadastra.Disc;
import net.minecraft.core.Holder;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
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
        // Curios 的渲染器注册表只在客户端使用；没装 Curios 时绝不加载那个类
        if (ModList.get().isLoaded(HeadphonesItem.CURIOS_MODID)) {
            event.enqueueWork(CuriosHeadphonesRenderer::register);
        }
        PerAsperaAdAstraMod.LOGGER.info("[Per Aspera] 客户端启动完成");
    }

    /** 唱片机的动态渲染（转盘、唱片、唱臂）。 */
    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PerAsperaAdAstraMod.RECORD_PLAYER_BE.get(), RecordPlayerRenderer::new);
        event.registerBlockEntityRenderer(PerAsperaAdAstraMod.DOLL_BE.get(), DollRenderer::new);
        // 小嗵实体和摆件共用同一个模型
        event.registerEntityRenderer(PerAsperaAdAstraMod.DOLL_ENTITY.get(), DollEntityRenderer::new);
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

    /** 把耳机渲染层挂到玩家渲染器上（两种皮肤都要挂）。 */
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            EntityRenderer<? extends Player> renderer = event.getSkin(skin);
            if (renderer instanceof LivingEntityRenderer living) {
                living.addLayer(new HeadphonesLayer((RenderLayerParent) living));
            }
        }
    }
}
