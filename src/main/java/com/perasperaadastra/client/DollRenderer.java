package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.perasperaadastra.DollBlock;
import com.perasperaadastra.DollBlockEntity;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 摆在世界里的玩偶：按方块的朝向转好角度，播放呼吸和摇晃；右键后会跳一下。
 * {@link DollItemRenderer} 复用这里的 {@link #draw} 来画物品栏里的图标和拿在手上的样子。
 */
public class DollRenderer implements BlockEntityRenderer<DollBlockEntity> {

    /** 模型整体放大的倍数。小嗵按 1:1 的像素尺寸设计（约 8 像素宽、10 像素高），与 Kaleidoscope Doll 的玩偶相当，不再放大。 */
    public static final float MODEL_SCALE = 1.0F;

    /** 大丑鱼玩偶的贴图：和丑鱼实体同一张。 */
    private static final ResourceLocation UGLY_FISH_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PerAsperaAdAstraMod.MODID, "textures/entity/ugly_fish.png");
    /** 大丑鱼纸片的宽度、高度（格）：比实体（1.0 × 0.5）略小一点，正好放进方块。 */
    private static final float FISH_WIDTH = 0.9F;
    private static final float FISH_HEIGHT = FISH_WIDTH / 2.0F;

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

    /** 画一个不跳的玩偶（物品形态用）。 */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay,
                            Direction facing, int color, float time) {
        draw(poseStack, buffer, light, overlay, facing, color, time, 0.0F);
    }

    /**
     * 绘制一个玩偶。调用前应已把原点移到方块的中心线（x、z 各 0.5）上。
     *
     * @param facing 玩偶脸朝的方向
     * @param color  样式：0 白、1 灰、2 棕、3 蓝、4 粉的小嗵，5 大丑鱼
     * @param time   动画时间（游戏刻 + 部分刻）
     * @param jump   这一刻跳跃抬起了多少格
     */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay,
                            Direction facing, int color, float time, float jump) {
        poseStack.pushPose();
        poseStack.translate(0.0F, jump, 0.0F);
        // 模型默认脸朝北。四个方向的角度分别写：朝东、朝西时如果和南、北的对调着写，脸会背对放置它的人
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> 270.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        }));
        if (color == DollBlock.UGLY_FISH_COLOR) {
            drawBigFish(poseStack, buffer, light, overlay, time);
        } else {
            // 游戏绘制模型部件时自己会把像素换算成方块尺寸，这里只需要整体放大的那部分
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            DollModel model = model();
            model.setupAnim(time);
            model.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(DollModel.texture(color))), light, overlay);
        }
        poseStack.popPose();
    }

    /** 大丑鱼：一张竖着的纸片，轻轻上下浮动、微微歪斜。 */
    private static void drawBigFish(PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, float time) {
        poseStack.pushPose();
        float bob = Mth.sin(time * 0.11F) * 0.03F;
        float tilt = Mth.sin(time * 0.08F) * 0.06F;
        poseStack.translate(0.0F, FISH_HEIGHT / 2.0F + 0.05F + bob, 0.0F);
        poseStack.mulPose(Axis.ZP.rotation(tilt));
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(UGLY_FISH_TEXTURE));
        float left = -FISH_WIDTH / 2.0F;
        float right = FISH_WIDTH / 2.0F;
        vertex(consumer, pose, left, FISH_HEIGHT / 2.0F, 0.0F, 0.0F, light, overlay);
        vertex(consumer, pose, right, FISH_HEIGHT / 2.0F, 1.0F, 0.0F, light, overlay);
        vertex(consumer, pose, right, -FISH_HEIGHT / 2.0F, 1.0F, 1.0F, light, overlay);
        vertex(consumer, pose, left, -FISH_HEIGHT / 2.0F, 0.0F, 1.0F, light, overlay);
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y,
                               float u, float v, int light, int overlay) {
        consumer.addVertex(pose, x, y, 0.0F)
                .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    @Override
    public void render(DollBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }
        float time = level.getGameTime() + partialTick;
        poseStack.pushPose();
        net.minecraft.world.level.block.state.BlockState state = blockEntity.getBlockState();
        Direction facing = state.getValue(DollBlock.FACING);
        poseStack.translate(0.5F, 0.0F, 0.5F);
        // 右键：小嗵跳一下；大丑鱼向上飘一格洒水。洒水由方块状态驱动，客户端一定跟方块同步
        float lift = blockEntity.jumpOffset(time)
                + blockEntity.sprayOffset(time, state.getValue(DollBlock.SPRAYING));
        draw(poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, facing,
                state.getValue(DollBlock.COLOR), time, lift);
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
