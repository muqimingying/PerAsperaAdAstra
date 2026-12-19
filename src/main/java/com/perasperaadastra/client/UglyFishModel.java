package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.perasperaadastra.UglyFish;
import net.minecraft.client.model.EntityModel;
import net.minecraft.util.Mth;

/**
 * 丑鱼的模型：就是一张 1 格宽、半格高的纸片，贴图是手绘的白鱼。
 * <p>
 * 没有立体的部件，{@link #renderToBuffer} 直接画一个长方形。
 * 纸片是竖立的，朝向跟着实体的朝向走（见 {@link UglyFishRenderer}），
 * 所以从侧面看是一条鱼，从正前方或正后方看就是一条细线，不再永远正对着玩家。
 * <p>
 * 贴图左边是鱼头、右边是鱼尾。丑鱼朝屏幕右边游时，渲染器会把贴图左右翻过来，
 * 让鱼头朝着游动的方向（{@link #setMirror}）。
 */
public class UglyFishModel extends EntityModel<UglyFish> {

    /** 纸片的宽度（格）：和实体的碰撞箱一样宽。 */
    private static final float WIDTH = 1.0F;
    /** 纸片的高度（格）：和贴图 1024×512 的比例一致。 */
    private static final float HEIGHT = 0.5F;

    private float tilt;
    private float bob;
    private boolean mirror;
    private boolean flopping;

    public UglyFishModel() {
    }

    /** 是否把贴图左右翻转（鱼头朝右）。 */
    public void setMirror(boolean mirror) {
        this.mirror = mirror;
    }

    @Override
    public void setupAnim(UglyFish entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // 平时轻轻地上下浮动、微微歪着；洒水时晃得厉害一些；掉在地上时左右扑腾
        this.flopping = entity.isFlopping();
        if (this.flopping) {
            this.tilt = Mth.sin(ageInTicks * 0.6F) * 0.35F;
            this.bob = 0.0F;
        } else if (entity.isSpraying()) {
            this.tilt = Mth.sin(ageInTicks * 0.45F) * 0.22F;
            this.bob = Mth.sin(ageInTicks * 0.3F) * 0.04F;
        } else {
            this.tilt = Mth.sin(ageInTicks * 0.08F) * 0.06F;
            this.bob = Mth.sin(ageInTicks * 0.11F) * 0.03F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        float alpha = (float) (color >> 24 & 255) / 255.0F;
        float red = (float) (color >> 16 & 255) / 255.0F;
        float green = (float) (color >> 8 & 255) / 255.0F;
        float blue = (float) (color & 255) / 255.0F;
        if (alpha == 0.0F) {
            return;
        }

        poseStack.pushPose();
        if (this.flopping) {
            // 掉在地上：纸片平躺在地面（绕着鱼身方向放倒），鱼头仍朝着朝向
            poseStack.translate(0.0F, 0.0F, 0.0F);
            poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90.0F));
            poseStack.translate(0.0F, -HEIGHT / 2.0F, 0.0F);
        }
        // 以纸片的中心为原点：上下浮动、左右歪斜都围绕中心转
        poseStack.translate(0.0F, HEIGHT / 2.0F + this.bob, 0.0F);
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotation(this.tilt));
        poseStack.translate(0.0F, -HEIGHT / 2.0F, 0.0F);

        PoseStack.Pose pose = poseStack.last();
        float left = -WIDTH / 2.0F;
        float right = WIDTH / 2.0F;
        // 贴图上：鱼头在左（u=0），鱼尾在右（u=1）；翻转时对调
        float uLeft = this.mirror ? 1.0F : 0.0F;
        float uRight = this.mirror ? 0.0F : 1.0F;

        vertex(buffer, pose, left, HEIGHT, uLeft, 0.0F, red, green, blue, alpha, packedLight, packedOverlay);
        vertex(buffer, pose, right, HEIGHT, uRight, 0.0F, red, green, blue, alpha, packedLight, packedOverlay);
        vertex(buffer, pose, right, 0.0F, uRight, 1.0F, red, green, blue, alpha, packedLight, packedOverlay);
        vertex(buffer, pose, left, 0.0F, uLeft, 1.0F, red, green, blue, alpha, packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y,
                               float u, float v, float red, float green, float blue, float alpha,
                               int packedLight, int packedOverlay) {
        buffer.addVertex(pose, x, y, 0.0F)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                // 法线正对纸面，受光均匀，不会一半亮一半暗
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}
