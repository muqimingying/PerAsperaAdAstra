package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 物品形态的耳机：直接用戴在头上的那个 3D 模型来画，
 * 所以物品栏里看到的是一个立体的耳机，而不是一张平面图。
 * 各场景的摆放角度写在 {@code models/item/headphones.json} 的 display 里。
 */
public class HeadphonesItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static HeadphonesModel MODEL;

    public HeadphonesItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (MODEL == null) {
            MODEL = new HeadphonesModel(Minecraft.getInstance().getEntityModels().bakeLayer(HeadphonesModel.LAYER));
        }
        MODEL.renderAsItem(poseStack, buffer, packedLight, packedOverlay);
    }
}
