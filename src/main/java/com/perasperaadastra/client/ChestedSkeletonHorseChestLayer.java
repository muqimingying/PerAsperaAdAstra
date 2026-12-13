package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import com.perasperaadastra.ChestedSkeletonHorse;
import com.perasperaadastra.PerAsperaAdAstraMod;

/**
 * 给驮箱骷髅马画箱子。
 * <p>
 * 原版只有驴、骡子的模型带箱子，马的模型没有。这里另做一个箱子模型（用原版箱子的贴图），
 * 作为渲染层挂在骷髅马模型的背上。
 */
public class ChestedSkeletonHorseChestLayer extends RenderLayer<ChestedSkeletonHorse, HorseModel<ChestedSkeletonHorse>> {

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "skeleton_horse_chest"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/chest/normal.png");

    private static ModelPart chest;
    private static ModelPart horseBody;

    public ChestedSkeletonHorseChestLayer(RenderLayerParent<ChestedSkeletonHorse, HorseModel<ChestedSkeletonHorse>> parent) {
        super(parent);
    }

    /** 箱子：底座 14×10×14、盖子 14×5×14、锁扣 2×4×1，原点在底面中心，和原版箱子的贴图对应。 */
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 19).addBox(-7.0F, 0.0F, -7.0F, 14.0F, 10.0F, 14.0F), PartPose.ZERO);
        root.addOrReplaceChild("lid", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, 10.0F, -7.0F, 14.0F, 5.0F, 14.0F), PartPose.ZERO);
        root.addOrReplaceChild("latch", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 8.0F, -8.0F, 2.0F, 4.0F, 1.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ChestedSkeletonHorse entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!entity.hasChest() || entity.isBaby()) {
            return;
        }
        if (chest == null) {
            chest = Minecraft.getInstance().getEntityModels().bakeLayer(LAYER);
            // 另烘焙一份马的几何，只用来取"马身"这一段的位置（成年马的马身固定在 偏移 0,11,5，不旋转）
            horseBody = Minecraft.getInstance().getEntityModels()
                    .bakeLayer(net.minecraft.client.model.geom.ModelLayers.HORSE).getChild("body");
        }
        poseStack.pushPose();
        horseBody.translateAndRotate(poseStack);
        // 马身局部坐标：盒子是 x±5、y -8~2、z -17~5；z 的正数是马屁股方向，y = 2 是马背上表面
        poseStack.translate(0.0F, 2.0F, 3.0F);
        // 这一段坐标系里 y 轴朝下，先转 180° 让箱子立起来
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        poseStack.scale(0.5F, 0.5F, 0.5F);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        chest.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
