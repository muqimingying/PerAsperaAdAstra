package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.perasperaadastra.DollBlock;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/**
 * 戴在头上的大丑鱼玩偶（Curios 头饰栏）：一张和丑鱼实体同一张贴图的纸片，
 * 平时轻轻贴在头顶上方晃动；每隔 33 秒收到服务端通知后（{@link UglyFishDollSprayState}）
 * 柔和地升起 1 格洒水，再落回头顶。纸片始终正对镜头，和丑鱼飘在玩家头顶时一样。
 */
public class CuriosUglyFishDollRenderer implements ICurioRenderer {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PerAsperaAdAstraMod.MODID, "textures/entity/ugly_fish.png");
    /** 纸片的宽度、高度（格）：和摆在地上的大丑鱼玩偶一致。 */
    private static final float WIDTH = 0.9F;
    private static final float HEIGHT = 0.45F;

    public static void register() {
        CuriosRendererRegistry.register(PerAsperaAdAstraMod.DOLL_ITEMS.get(DollBlock.UGLY_FISH_COLOR).get(),
                CuriosUglyFishDollRenderer::new);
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
        float lift = UglyFishDollSprayState.lift(entity.getId(), partialTicks);
        // 头顶正上方纸片的中心：Curios 的层坐标系原点在头部转轴（脖子）上，向上是 -y，头顶在 -0.5 格处
        float centerY = -0.5F - 0.02F - HEIGHT / 2.0F - lift;
        Vector3f anchor = poseStack.last().pose().transformPosition(new Vector3f(0.0F, centerY, 0.0F));

        // 层坐标系带着实体自身的翻转、朝向和缩放；纸片要正对镜头，所以先把坐标系清成单位矩阵，
        // 再用世界坐标 + 镜头朝向重新摆一张贴纸（和丑鱼实体飘在玩家头顶时的画法一致）
        poseStack.pushPose();
        poseStack.setIdentity();
        poseStack.translate(anchor.x(), anchor.y(), anchor.z());
        poseStack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());

        boolean spraying = lift > 0.0F;
        float bob = Mth.sin(ageInTicks * (spraying ? 0.3F : 0.11F)) * (spraying ? 0.04F : 0.03F);
        float tilt = Mth.sin(ageInTicks * (spraying ? 0.45F : 0.08F)) * (spraying ? 0.22F : 0.06F);
        poseStack.translate(0.0F, bob, 0.0F);
        poseStack.mulPose(Axis.ZP.rotation(tilt));

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        float left = -WIDTH / 2.0F;
        float right = WIDTH / 2.0F;
        float top = HEIGHT / 2.0F;
        float bottom = -HEIGHT / 2.0F;
        vertex(consumer, pose, left, top, 0.0F, 0.0F, packedLight);
        vertex(consumer, pose, right, top, 1.0F, 0.0F, packedLight);
        vertex(consumer, pose, right, bottom, 1.0F, 1.0F, packedLight);
        vertex(consumer, pose, left, bottom, 0.0F, 1.0F, packedLight);
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y,
                               float u, float v, int light) {
        consumer.addVertex(pose, x, y, 0.0F)
                .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                .setUv(u, v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}