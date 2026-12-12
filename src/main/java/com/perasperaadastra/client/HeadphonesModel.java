package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * 戴在头上的耳机，造型参考 AirPods Max：
 * 顶部是贴着头顶的网面头梁，两端往下各有一小段包边，再由不锈钢伸缩臂连到耳罩；
 * 耳罩是三层同心的圆柱——铝合金外壳、更亮的外盖、贴着耳朵的深色耳垫，右耳罩顶上有数码旋钮。
 * <p>
 * 整体宽度 13.1（原来 14），耳罩的高和深都比原来小一圈，所以戴上去不会显得头两边鼓出来。
 * <p>
 * 几何全部挂在 {@link #headphones} 部件下面，它跟随玩家头部的姿态，转头、点头、潜行都会跟着动。
 * 贴图：{@code textures/entity/headphones.png}（128×64，每 32×32 是一种材质的纯色块）。
 */
public class HeadphonesModel extends HumanoidModel<LivingEntity> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "headphones"), "main");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            PerAsperaAdAstraMod.MODID, "textures/entity/headphones.png");

    // 贴图上各材质色块的左上角
    private static final int MESH_U = 0, MESH_V = 0;
    private static final int STEEL_U = 32, STEEL_V = 0;
    private static final int SHELL_U = 64, SHELL_V = 0;
    private static final int CUSHION_U = 96, CUSHION_V = 0;
    private static final int HINGE_U = 0, HINGE_V = 32;
    private static final int CROWN_U = 32, CROWN_V = 32;

    private final ModelPart rootPart;
    /** 耳机本身的全部几何，挂在玩家头部位置（玩家头部：x -4..4，y -8..0，z -4..4）。 */
    private final ModelPart headphones;

    public HeadphonesModel(ModelPart root) {
        super(root);
        this.rootPart = root;
        this.headphones = root.getChild("head");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);

        // ---- 网面头梁：中间一段平的，两端各一段略低，形成拱形 ----
        head.addOrReplaceChild("canopy", CubeListBuilder.create()
                .texOffs(MESH_U, MESH_V).addBox(-3.3F, -9.15F, -1.1F, 6.6F, 0.9F, 2.2F), PartPose.ZERO);
        head.addOrReplaceChild("canopy_end_left", CubeListBuilder.create()
                .texOffs(MESH_U, MESH_V).addBox(-4.9F, -8.8F, -1.1F, 1.6F, 0.9F, 2.2F), PartPose.ZERO);
        head.addOrReplaceChild("canopy_end_right", CubeListBuilder.create()
                .texOffs(MESH_U, MESH_V).addBox(3.3F, -8.8F, -1.1F, 1.6F, 0.9F, 2.2F), PartPose.ZERO);
        // 头梁两端的包边，把伸缩臂包在里面
        head.addOrReplaceChild("band_left", CubeListBuilder.create()
                .texOffs(HINGE_U, HINGE_V).addBox(-4.9F, -8.3F, -0.9F, 0.8F, 1.0F, 1.8F), PartPose.ZERO);
        head.addOrReplaceChild("band_right", CubeListBuilder.create()
                .texOffs(HINGE_U, HINGE_V).addBox(4.1F, -8.3F, -0.9F, 0.8F, 1.0F, 1.8F), PartPose.ZERO);

        // ---- 不锈钢伸缩臂 ----
        head.addOrReplaceChild("arm_left", CubeListBuilder.create()
                .texOffs(STEEL_U, STEEL_V).addBox(-4.85F, -7.4F, -0.45F, 0.7F, 2.5F, 0.9F), PartPose.ZERO);
        head.addOrReplaceChild("arm_right", CubeListBuilder.create()
                .texOffs(STEEL_U, STEEL_V).addBox(4.15F, -7.4F, -0.45F, 0.7F, 2.5F, 0.9F), PartPose.ZERO);

        // ---- 耳罩：圆柱形，正面看是圆的 ----
        // 耳罩的圆心高度与半径：圆的顶端到 -5.0，底端到 -0.4
        float cy = -2.7F, r = 2.3F;
        // 铝合金外壳
        head.addOrReplaceChild("cup_left", roundPart(SHELL_U, SHELL_V, -6.2F, -4.75F, cy, r, 6), PartPose.ZERO);
        head.addOrReplaceChild("cup_right", roundPart(SHELL_U, SHELL_V, 4.75F, 6.2F, cy, r, 6), PartPose.ZERO);
        // 外侧的亮面外盖，半径略小，像一圈倒角
        head.addOrReplaceChild("cap_left", roundPart(STEEL_U, STEEL_V, -6.5F, -6.2F, cy, r - 0.5F, 5), PartPose.ZERO);
        head.addOrReplaceChild("cap_right", roundPart(STEEL_U, STEEL_V, 6.2F, 6.5F, cy, r - 0.5F, 5), PartPose.ZERO);
        // 贴着耳朵的深色耳垫
        head.addOrReplaceChild("cushion_left", roundPart(CUSHION_U, CUSHION_V, -4.75F, -4.1F, cy, r - 0.15F, 6), PartPose.ZERO);
        head.addOrReplaceChild("cushion_right", roundPart(CUSHION_U, CUSHION_V, 4.1F, 4.75F, cy, r - 0.15F, 6), PartPose.ZERO);

        // 伸缩臂与耳罩之间的连接块，压在耳罩顶端
        head.addOrReplaceChild("joint_left", CubeListBuilder.create()
                .texOffs(HINGE_U, HINGE_V).addBox(-5.4F, -5.5F, -0.55F, 1.2F, 0.8F, 1.1F), PartPose.ZERO);
        head.addOrReplaceChild("joint_right", CubeListBuilder.create()
                .texOffs(HINGE_U, HINGE_V).addBox(4.2F, -5.5F, -0.55F, 1.2F, 0.8F, 1.1F), PartPose.ZERO);

        // ---- 右耳罩顶上的数码旋钮 ----
        head.addOrReplaceChild("crown", CubeListBuilder.create()
                .texOffs(CROWN_U, CROWN_V).addBox(5.0F, -5.4F, -0.5F, 0.8F, 0.3F, 1.0F), PartPose.ZERO);
        // HumanoidModel 的构造函数要求这些部件存在；不放任何方块，纯占位
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 64);
    }

    /**
     * 圆柱形的零件：圆柱的轴是 x 方向（从 x0 到 x1），在 yz 平面上的圆心是 (cy, 0)，半径 r。
     * 用几条等高的横板叠出来，每条的宽窄按圆的弦长算，条数越多越圆。
     * 所有横板共用贴图上的一小块纯色，所以贴图坐标固定在 (u, v)。
     */
    private static CubeListBuilder roundPart(int u, int v, float x0, float x1, float cy, float r, int bands) {
        CubeListBuilder builder = CubeListBuilder.create().texOffs(u, v);
        for (int i = 0; i < bands; i++) {
            float y0 = cy - r + 2.0F * r * i / bands;
            float y1 = cy - r + 2.0F * r * (i + 1) / bands;
            // 这一条中点到圆心的距离，据此算出半弦长
            float mid = (y0 + y1) * 0.5F - cy;
            float half = (float) Math.sqrt(Math.max(0.04F, r * r - mid * mid)) * 0.98F;
            builder.addBox(x0, y0, -half, x1 - x0, y1 - y0, half * 2.0F);
        }
        return builder;
    }

    /** 跟随玩家头部的姿态并绘制。{@code parentHead} 是玩家模型的 head 部件。 */
    public void renderOn(PoseStack poseStack, ModelPart parentHead, MultiBufferSource buffer, int packedLight) {
        this.head.copyFrom(parentHead);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.rootPart.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, -1);
    }

    /**
     * 画物品形态的耳机（物品栏图标、拿在手里）。物品空间是 0..1 的立方体，中心在 (0.5, 0.5, 0.5)。
     * <p>
     * 注意这里不能再乘 1/16：游戏绘制模型部件时自己会把像素换算成方块尺寸，
     * 再缩一次就会小 16 倍。模型空间是 y 朝下，所以先翻成 y 朝上。
     */
    public void renderAsItem(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.translate(0.0F, 5.0F / 16.0F, 0.0F);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.headphones.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
    }

    /** 幼年体缩小并上移，与原版盔甲层一致。 */
    public static void scaleForAge(PoseStack poseStack, LivingEntity entity) {
        if (entity.isBaby()) {
            poseStack.scale(0.75F, 0.75F, 0.75F);
            poseStack.translate(0.0F, 0.5F, 0.0F);
        }
    }
}
