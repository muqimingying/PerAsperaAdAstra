package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/**
 * 耳机在 Curios 的「头饰」栏里，由 Curios 自己的渲染层调用这里。
 * <p>
 * 注册自定义渲染器之后，Curios 就不会再把耳机当成一个平面物品贴在头顶。
 */
public class CuriosHeadphonesRenderer implements ICurioRenderer {

    public static void register() {
        CuriosRendererRegistry.register(PerAsperaAdAstraMod.HEADPHONES.get(), CuriosHeadphonesRenderer::new);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext context,
                                                                         PoseStack poseStack,
                                                                         RenderLayerParent<T, M> parent,
                                                                         MultiBufferSource buffer, int packedLight,
                                                                         float limbSwing, float limbSwingAmount,
                                                                         float partialTicks, float ageInTicks,
                                                                         float netHeadYaw, float headPitch) {
        if (!(parent.getModel() instanceof HumanoidModel<?> humanoid)) {
            return;
        }
        LivingEntity entity = context.entity();
        poseStack.pushPose();
        HeadphonesModel.scaleForAge(poseStack, entity);
        model().renderOn(poseStack, humanoid.head, buffer, packedLight);
        poseStack.popPose();
    }

    /** 烘焙好的耳机模型（所有玩家共用一份几何，渲染前只改姿态）。 */
    public static HeadphonesModel model() {
        if (MODEL == null) {
            MODEL = new HeadphonesModel(net.minecraft.client.Minecraft.getInstance()
                    .getEntityModels().bakeLayer(HeadphonesModel.LAYER));
        }
        return MODEL;
    }

    private static HeadphonesModel MODEL;
}
