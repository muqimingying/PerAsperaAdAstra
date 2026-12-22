package com.perasperaadastra.client;

import com.perasperaadastra.PerAsperaAdAstraMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 物品形态的玩偶（物品栏图标、拿在手里、丢在地上）。
 * <p>
 * 模型 JSON 写的是 {@code builtin/entity}，所以由这里用 {@link DollRenderer#draw} 画出来，
 * 和摆在世界里的玩偶是同一个模型。待机动画照样播放，所以物品栏里的玩偶也在轻轻晃。
 */
public class DollItemRenderer extends BlockEntityWithoutLevelRenderer {

    public DollItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        // 物品空间是 0..1 的立方体；把玩偶放到它的中心，高度方向也居中
        poseStack.translate(0.5F, 0.5F - DollModel.height() / 32.0F, 0.5F);
        long time = System.nanoTime() / 50_000_000L;
        // 每种毛色是一个单独的物品：按物品本身找编号，避免每帧拼接注册名带来的字符串分配
        net.minecraft.world.item.Item item = stack.getItem();
        int color = 0;
        for (int i = 0; i < PerAsperaAdAstraMod.DOLL_ITEMS.size(); i++) {
            if (PerAsperaAdAstraMod.DOLL_ITEMS.get(i).get() == item) {
                color = i;
                break;
            }
        }
        DollRenderer.draw(poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, Direction.NORTH, color, time);
        poseStack.popPose();
    }
}
