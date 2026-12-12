package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.perasperaadastra.DollBlock;
import com.perasperaadastra.DollBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 摆在世界里的玩偶：按方块的朝向转好角度，播放呼吸、摇晃和被点一下时的跳动。
 * {@link DollItemRenderer} 复用这里的 {@link #draw} 来画物品栏里的图标和拿在手上的样子。
 */
public class DollRenderer implements BlockEntityRenderer<DollBlockEntity> {

    /** 模型整体放大的倍数。小嗵按 1:1 的像素尺寸设计（约 8 像素宽、10 像素高），与 Kaleidoscope Doll 的玩偶相当，不再放大。 */
    public static final float MODEL_SCALE = 1.0F;

    /** 跳一下动画持续的刻数。 */
    private static final float HOP_TICKS = 10.0F;

    private static DollModel MODEL;

    public DollRenderer(BlockEntityRendererProvider.Context context) {
        if (MODEL == null) {
            MODEL = new DollModel(context.bakeLayer(DollModel.LAYER));
        }
    }

    private static DollModel model() {
        if (MODEL == null) {
            MODEL = new DollModel(Minecraft.getInstance().getEntityModels().bakeLayer(DollModel.LAYER));
        }
        return MODEL;
    }

    /**
     * 绘制一个玩偶。调用前应已把原点移到方块的中心线（x、z 各 0.5）上。
     *
     * @param facing 玩偶脸朝的方向
     * @param color  毛色，0 白、1 灰、2 棕、3 蓝、4 粉
     * @param time   动画时间（游戏刻 + 部分刻）
     * @param hop    跳动进度，0..1；不在跳动时传负数
     */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay,
                            Direction facing, int color, float time, float hop) {
        poseStack.pushPose();
        // 游戏绘制模型部件时自己会把像素换算成方块尺寸，这里只需要整体放大的那部分
        poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        // 模型默认脸朝北。四个方向的角度分别写：朝东、朝西时如果和南、北的对调着写，脸会背对放置它的人
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> 270.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        }));
        if (hop > 0.0F && hop < 1.0F) {
            float rise = Mth.sin((hop - 0.25F) / 0.75F * Mth.PI);
            if (rise > 0.0F) {
                poseStack.translate(0.0F, rise * 0.1F, 0.0F);
            }
        }
        DollModel model = model();
        model.setupAnim(time, hop);
        model.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(DollModel.texture(color))), light, overlay);
        poseStack.popPose();
    }

    @Override
    public void render(DollBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }
        float time = level.getGameTime() + partialTick;
        float sinceHop = time - blockEntity.clientHopAt();
        float hop = sinceHop >= 0.0F && sinceHop < HOP_TICKS ? sinceHop / HOP_TICKS : -1.0F;
        poseStack.pushPose();
        Direction facing = blockEntity.getBlockState().getValue(DollBlock.FACING);
        poseStack.translate(0.5F, 0.0F, 0.5F);
        draw(poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, facing,
                blockEntity.getBlockState().getValue(DollBlock.COLOR), time, hop);
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
