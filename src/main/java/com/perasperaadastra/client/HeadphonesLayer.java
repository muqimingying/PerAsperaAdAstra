package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 没装 Curios 时，耳机放在原版头盔位——由这一层把 3D 耳机画到玩家头上。
 * <p>
 * 原版的盔甲层只画 {@code ArmorItem}，耳机不是盔甲，所以必须自己加层。
 */
public class HeadphonesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public HeadphonesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!entity.getItemBySlot(EquipmentSlot.HEAD).is(PerAsperaAdAstraMod.HEADPHONES.get())) {
            return;
        }
        poseStack.pushPose();
        HeadphonesModel.scaleForAge(poseStack, entity);
        model().renderOn(poseStack, this.getParentModel().head, buffer, packedLight);
        poseStack.popPose();
    }

    /** 烘焙好的耳机模型（所有玩家共用一份几何，渲染前只改姿态）。 */
    public static HeadphonesModel model() {
        if (MODEL == null) {
            MODEL = new HeadphonesModel(Minecraft.getInstance().getEntityModels().bakeLayer(HeadphonesModel.LAYER));
        }
        return MODEL;
    }

    private static HeadphonesModel MODEL;
}
