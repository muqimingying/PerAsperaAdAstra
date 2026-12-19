package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.perasperaadastra.UglyFish;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * 丑鱼的渲染器：一张竖立的纸片，跟着丑鱼的朝向转动（不再永远正对着玩家），
 * 并让鱼头朝着丑鱼游动的方向。
 */
public class UglyFishRenderer extends EntityRenderer<UglyFish> {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PerAsperaAdAstraMod.MODID, "textures/entity/ugly_fish.png");

    private final UglyFishModel model = new UglyFishModel();

    public UglyFishRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(UglyFish entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        if (entity.isFacingCamera()) {
            // 在玩家头顶：纸片正对着镜头，像一张贴纸飘在头上
            poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
            this.updateMirror(entity);
        } else {
            // 平时：纸片绕着竖直轴按实体朝向转动，侧面看是鱼，正面看是一条线
            poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90.0F - entityYaw));
            this.model.setMirror(false);
        }
        this.model.setupAnim(entity, 0.0F, 0.0F, entity.tickCount + partialTicks, 0.0F, 0.0F);
        this.model.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    /**
     * 纸片正面的左边是鱼头。判断丑鱼的游动方向相对镜头是往左还是往右，必要时把贴图翻过来，
     * 这样玩家从哪一侧看，鱼头都朝着丑鱼实际游动的方向。
     */
    private void updateMirror(UglyFish entity) {
        Vec3 velocity = entity.getDeltaMovement();
        if (velocity.horizontalDistanceSqr() < 1.0E-5D) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double forwardX = entity.getX() - camera.x;
        double forwardZ = entity.getZ() - camera.z;
        if (forwardX * forwardX + forwardZ * forwardZ < 1.0E-4D) {
            return;
        }
        // 镜头正前方的方向是 (forwardX, forwardZ)，把它顺时针转 90° 就是屏幕的右方
        double rightX = -forwardZ;
        double rightZ = forwardX;
        this.model.setMirror(velocity.x * rightX + velocity.z * rightZ > 0.0D);
    }

    @Override
    public ResourceLocation getTextureLocation(UglyFish entity) {
        return TEXTURE;
    }
}
