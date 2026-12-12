package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 物品形态的黑胶唱片机（物品栏图标、拿在手里、丢在地上、摆在展示框里）。
 * <p>
 * 模型 JSON 写的是 {@code builtin/entity}，所以游戏不烘焙静态模型，
 * 而是调用这里，用和方块完全相同的 {@link RecordPlayerRenderer#draw} 画出来，
 * 图标和放在地上的机器长得一模一样。各场景的摆放角度写在
 * {@code models/item/record_player.json} 的 display 里。
 */
public class RecordPlayerItemRenderer extends BlockEntityWithoutLevelRenderer {

    public RecordPlayerItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        // 物品栏里的唱片机是盖子关着的样子
        RecordPlayerRenderer.draw(poseStack, buffer, packedLight, null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        poseStack.popPose();
    }
}
