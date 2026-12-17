package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
import com.perasperaadastra.ChestedSkeletonHorse;
import com.perasperaadastra.PerAsperaAdAstraMod;

/**
 * 给驮箱骷髅马画箱子。
 * <p>
 * 原版只有驴、骡子的模型带箱子，马的模型没有。这里另做一个箱子模型（用原版箱子的贴图），
 * 作为渲染层挂在骷髅马模型的背上。
 */
public class ChestedSkeletonHorseChestLayer extends RenderLayer<ChestedSkeletonHorse, ChestedSkeletonHorseModel> {

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "skeleton_horse_chest"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/chest/normal.png");

    private final ModelPart chest;

    public ChestedSkeletonHorseChestLayer(RenderLayerParent<ChestedSkeletonHorse, ChestedSkeletonHorseModel> parent, ModelPart chest) {
        super(parent);
        this.chest = chest;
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
        poseStack.pushPose();
        // 渲染层拿到的矩阵已经处于"马模型坐标"。这里必须用正在渲染的这份模型的马身：
        // 它已经过 setupAnim，马人立（前腿腾空）时马身会绕自己前倾 45°，箱子要跟着一起歪。
        // bodyPart().translateAndRotate() 把原点放到马身的枢轴上，单位是"方块"（模型自身 1/16 缩放之后的单位）：
        // 马身盒子在枢轴坐标里是 y -8.05~2.05 格像素（÷16 = -0.503~0.128 方块），z -17.05~5.05 像素（-1.066~0.316 方块）。
        // 所以马背顶面在 y = +0.128 方块处，背的中段约在 z = -0.375 方块处。+y 朝下，马头朝 -Z。
        this.getParentModel().bodyPart().translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.128F, -0.375F);
        // 箱子模型的"原点"在底面中心、盖子朝 +y（向上）；实体模型坐标系 +y 朝下，
        // 先绕 X 转 180° 让盖子朝上，再绕 Y 转 180° 让锁扣朝马头方向。
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(0.5F, 0.5F, 0.5F);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.chest.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}