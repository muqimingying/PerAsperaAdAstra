package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 小嗵的模型：圆滚滚的毛绒身体，奶油色的三角小角、细手和细腿。
 * <p>
 * 身体是像素风的做法：几块方盒自下而上叠起来，下宽上窄，轮廓像一个蛋。
 * 每一层比下一层只窄一圈，看上去是一级一级收上去的，和原版生物的身体是同一种做法。
 * （之前试过用曲面画成一个光滑的球，贴图被拉伸后很难看，所以改回方盒。）
 * <p>
 * 脸上只有两只黑眼睛和一条平平的嘴，都贴在最宽那一层的正面上，那一面是平的。
 * <p>
 * 五官、角、手、腿、尾巴全部挂在 {@code body} 这一个部件下面：
 * 身体呼吸时放大缩小、待机时左右摇晃，它们都会一起动，不会留在原地。
 * <p>
 * 角（三棱锥）不是方盒，游戏自带的模型部件只会画方盒，所以它在 {@link #render} 里用顶点直接画，位置跟着自己的部件走。
 * <p>
 * 坐标单位是 1/16 方块，y 朝上，脚底在 y=0，脸朝向 -z（北）。
 * 贴图 {@code textures/entity/doll_<颜色>.png}（64×64）：左上是毛绒，左下 16×16 是奶油色，
 * (32,32) 起是黑色。五种毛色各有一张贴图，布局完全一样，只有毛绒的颜色不同，见 {@link #texture}。
 * 这个模型同时用于摆在地上的摆件和小嗵实体（见 {@link DollEntityModel}）。
 */
public class DollModel {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "doll"), "main");

    /** 五种毛色的贴图文件名，下标就是方块状态 color 的值：0 白、1 灰、2 棕、3 蓝、4 粉。 */
    private static final String[] TEXTURES = {"doll_white", "doll_gray", "doll_brown", "doll_blue", "doll_pink"};

    /** 取某一种毛色对应的贴图。 */
    public static ResourceLocation texture(int color) {
        return ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID,
                "textures/entity/" + TEXTURES[Mth.clamp(color, 0, TEXTURES.length - 1)] + ".png");
    }

    // 贴图上几种材质的左上角
    private static final int FUR_U = 0, FUR_V = 0;
    private static final int CREAM_U = 0, CREAM_V = 32;
    private static final int BLACK_U = 32, BLACK_V = 32;
    private static final float TEX_SIZE = 64.0F;
    /** 奶油色区域正中间的一个点：角的顶点全部取这一个颜色。 */
    private static final float CREAM_UV_U = (CREAM_U + 0.5F) / TEX_SIZE;
    private static final float CREAM_UV_V = (CREAM_V + 0.5F) / TEX_SIZE;

    /**
     * 身体的每一层，从下往上：{宽度, 深度, 高度}（像素）。
     * 最下面三层是脸所在的位置，正面是平的。
     */
    private static final float[][] BODY_LAYERS = {
            {5.0F, 4.2F, 1.1F},
            {7.0F, 6.0F, 1.1F},
            {7.6F, 6.6F, 3.0F},
            {6.8F, 6.0F, 1.1F},
            {5.0F, 4.6F, 0.8F},
            {3.2F, 3.0F, 0.6F}};
    /** 身体最底下那一层的高度。腿从身体下面露出来。 */
    private static final float BODY_BOTTOM = 1.6F;
    /** 脸上的五官所在的位置：最宽一层的正面再往外凸出一点。 */
    private static final float FACE_Z = -3.42F;
    private static final float FACE_T = 0.6F;

    // ---- 角的尺寸（像素）----
    private static final float HORN_BASE_R = 0.65F, HORN_TOP_R = 0.25F;
    private static final float HORN_Y0 = -0.3F, HORN_Y1 = 1.1F;
    /** 手臂根部的位置：在身体侧面外，身体呼吸放大时也不会被包进去。 */
    private static final float ARM_X = 3.85F;

    private final ModelPart root;
    private final ModelPart doll;
    private final ModelPart body;
    private final ModelPart armLeft;
    private final ModelPart armRight;
    private final ModelPart legLeft;
    private final ModelPart legRight;
    private final ModelPart hornLeft;
    private final ModelPart hornRight;
    private final ModelPart eyeLeft;
    private final ModelPart eyeRight;
    private final ModelPart mouth;
    private final ModelPart tail;

    public DollModel(ModelPart root) {
        this.root = root;
        // 玩偶的各个部件都挂在 doll 这个父部件下面
        this.doll = root.getChild("doll");
        this.body = this.doll.getChild("body");
        this.armLeft = this.body.getChild("arm_left");
        this.armRight = this.body.getChild("arm_right");
        this.legLeft = this.body.getChild("leg_left");
        this.legRight = this.body.getChild("leg_right");
        this.hornLeft = this.body.getChild("horn_left");
        this.hornRight = this.body.getChild("horn_right");
        this.eyeLeft = this.body.getChild("eye_left");
        this.eyeRight = this.body.getChild("eye_right");
        this.mouth = this.body.getChild("mouth");
        this.tail = this.body.getChild("tail");
    }

    private static CubeListBuilder cream(float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(CREAM_U, CREAM_V).addBox(x, y, z, w, h, d);
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("doll", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition doll = root.getChild("doll");

        // ---- 像素风的蛋形身体：一层一层叠上去。原点在脚底正中 ----
        CubeListBuilder shell = CubeListBuilder.create();
        float layerBottom = BODY_BOTTOM;
        for (int i = 0; i < BODY_LAYERS.length; i++) {
            float[] layer = BODY_LAYERS[i];
            // 每一层从贴图的不同位置取毛绒，避免整圈花纹完全一样
            shell.texOffs(FUR_U, FUR_V + (i * 3) % 15)
                    .addBox(-layer[0] / 2.0F, layerBottom, -layer[1] / 2.0F, layer[0], layer[2] + 0.02F, layer[1]);
            layerBottom += layer[2];
        }
        PartDefinition body = doll.addOrReplaceChild("body", shell, PartPose.ZERO);

        // ---- 眼睛和嘴：只有这两样。眼睛原点在眼睛正中，眨眼时上下压扁 ----
        body.addOrReplaceChild("eye_left", CubeListBuilder.create()
                        .texOffs(BLACK_U, BLACK_V).addBox(-0.65F, -0.75F, FACE_Z, 1.3F, 1.5F, FACE_T),
                PartPose.offset(-1.9F, 5.7F, 0.0F));
        body.addOrReplaceChild("eye_right", CubeListBuilder.create()
                        .texOffs(BLACK_U, BLACK_V).addBox(-0.65F, -0.75F, FACE_Z, 1.3F, 1.5F, FACE_T),
                PartPose.offset(1.9F, 5.7F, 0.0F));
        // 一条平平的嘴
        body.addOrReplaceChild("mouth", CubeListBuilder.create()
                        .texOffs(BLACK_U, BLACK_V + 3).addBox(-0.7F, -0.12F, FACE_Z, 1.4F, 0.24F, FACE_T),
                PartPose.offset(0.0F, 4.6F, 0.0F));

        // ---- 头顶两侧的小角。这里只放一个空的定位点，形状在 render 里画 ----
        body.addOrReplaceChild("horn_left", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-1.9F, 8.6F, 0.0F, 0.0F, 0.0F, 0.4F));
        body.addOrReplaceChild("horn_right", CubeListBuilder.create(),
                PartPose.offsetAndRotation(1.9F, 8.6F, 0.0F, 0.0F, 0.0F, -0.4F));

        // ---- 手臂：原点在肩膀，细细的一条，末端稍微粗一点 ----
        body.addOrReplaceChild("arm_left", cream(-0.4F, -2.4F, -0.55F, 0.8F, 2.4F, 1.1F)
                        .texOffs(CREAM_U, CREAM_V + 5).addBox(-0.6F, -3.8F, -0.65F, 1.2F, 1.5F, 1.3F),
                PartPose.offset(-ARM_X, 5.5F, 0.0F));
        body.addOrReplaceChild("arm_right", cream(-0.4F, -2.4F, -0.55F, 0.8F, 2.4F, 1.1F)
                        .texOffs(CREAM_U, CREAM_V + 5).addBox(-0.6F, -3.8F, -0.65F, 1.2F, 1.5F, 1.3F),
                PartPose.offset(ARM_X, 5.5F, 0.0F));

        // ---- 腿：做法和手一样，细的一条，末端是一只小脚掌 ----
        body.addOrReplaceChild("leg_left", cream(-0.5F, -2.3F, -0.5F, 1.0F, 1.9F, 1.0F)
                        .texOffs(CREAM_U, CREAM_V + 5).addBox(-0.65F, -2.6F, -0.8F, 1.3F, 0.7F, 1.3F),
                PartPose.offset(-1.7F, 2.6F, 0.9F));
        body.addOrReplaceChild("leg_right", cream(-0.5F, -2.3F, -0.5F, 1.0F, 1.9F, 1.0F)
                        .texOffs(CREAM_U, CREAM_V + 5).addBox(-0.65F, -2.6F, -0.8F, 1.3F, 0.7F, 1.3F),
                PartPose.offset(1.7F, 2.6F, 0.9F));

        // ---- 尾巴 ----
        body.addOrReplaceChild("tail", cream(-0.65F, 0.0F, 0.0F, 1.3F, 1.1F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 2.1F, 2.9F, 0.0F, 0.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    /** 摆件用的动作：只有呼吸、摇晃、眨眼和被点一下时的跳动。 */
    public void setupAnim(float time, float hop) {
        this.setupAnim(time, hop, 0.0F, 0.0F, false);
    }

    /**
     * 设置各个部件此刻的角度。
     *
     * @param time     动画时间（游戏刻 + 部分刻）
     * @param hop      跳动进度 0..1；不在跳动时传负数
     * @param legStep  走路时腿摆动的相位，不走路时传 0
     * @param legSwing 走路时腿摆动的幅度 0..1
     * @param sitting  是否坐着
     */
    public void setupAnim(float time, float hop, float legStep, float legSwing, boolean sitting) {
        float breathe = Mth.sin(time * 0.11F);
        float sway = Mth.sin(time * 0.045F);
        float squash = 1.0F + breathe * 0.03F;

        // 眨眼：大约每 4.5 秒一次，一次约 0.25 秒
        float blinkPhase = time % 90.0F;
        float blink = blinkPhase < 5.0F ? Mth.sin(blinkPhase / 5.0F * Mth.PI) : 0.0F;

        // 被点一下跳起来时：整体往上弹（见 DollRenderer.draw），两条腿同时向上抬起，像脚离地的样子。
        // 眼睛、嘴和手都保持平时的样子
        float kick = hop > 0.0F && hop < 1.0F ? Mth.sin(hop * (float) Math.PI) : 0.0F;

        // 身体：所有部件都挂在它下面，所以一起呼吸、一起摇晃。坐着时整体压低
        this.body.xScale = 2.0F - squash;
        this.body.yScale = squash;
        this.body.zScale = 2.0F - squash;
        this.body.yRot = sway * 0.18F;
        this.body.zRot = sway * 0.035F;
        this.body.xRot = breathe * 0.025F - (sitting ? 0.12F : 0.0F);
        this.body.y = sitting ? -1.3F : 0.0F;

        // 手臂：平时垂在两侧轻轻摆
        float armSwing = Mth.sin(time * 0.07F) * 0.12F + Mth.cos(legStep * 0.6662F) * 0.6F * legSwing;
        this.armLeft.xRot = armSwing;
        this.armRight.xRot = -armSwing;
        this.armLeft.zRot = -0.28F - sway * 0.15F - breathe * 0.05F;
        this.armRight.zRot = 0.28F - sway * 0.15F + breathe * 0.05F;

        // 腿：走路时一前一后地摆；跳起来时向上抬；坐着时向前伸平
        if (sitting) {
            this.legLeft.xRot = this.legRight.xRot = 1.45F;
        } else {
            float step = Mth.cos(legStep * 0.6662F) * 1.2F * legSwing;
            this.legLeft.xRot = step + kick * 1.0F;
            this.legRight.xRot = -step + kick * 1.0F;
        }

        // 小角跟着呼吸颤动
        this.hornLeft.zRot = 0.4F + breathe * 0.08F;
        this.hornRight.zRot = -0.4F - breathe * 0.08F;

        // 眼睛和嘴
        this.eyeLeft.yScale = this.eyeRight.yScale = 1.0F - 0.9F * blink;

        // 尾巴
        this.tail.xRot = Mth.sin(time * 0.13F) * 0.25F;
    }

    /** 绘制整个玩偶。 */
    public void render(PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        this.root.render(poseStack, consumer, light, overlay, 0xFFFFFFFF);

        // ---- 角：方盒画不出来，用顶点直接画 ----
        // 先走到身体所在的位置，这样身体呼吸、摇晃时角也跟着动
        this.root.translateAndRotate(poseStack);
        this.doll.translateAndRotate(poseStack);
        this.body.translateAndRotate(poseStack);
        poseStack.pushPose();
        this.hornLeft.translateAndRotate(poseStack);
        // 模型部件只会把自己方盒里的顶点换算成方块尺寸，这里直接写的顶点要自己除以 16，
        // 漏掉这一步的话，角会被画大成百上千倍
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        drawHorn(poseStack.last(), consumer, light, overlay);
        poseStack.popPose();
        poseStack.pushPose();
        this.hornRight.translateAndRotate(poseStack);
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        drawHorn(poseStack.last(), consumer, light, overlay);
        poseStack.popPose();
    }

    /** 三棱锥：底面是一个三角形，越往上越细。 */
    private static void drawHorn(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay) {
        tapered(pose, consumer, 3, HORN_BASE_R, HORN_TOP_R, HORN_Y0, HORN_Y1, light, overlay);
        cap(pose, consumer, 3, HORN_TOP_R, HORN_Y1, light, overlay);
    }

    // ===== 画角用的几何工具：单位是像素 =====

    private static void vertex(VertexConsumer c, PoseStack.Pose p, float x, float y, float z,
                               float nx, float ny, float nz, int light, int overlay) {
        c.addVertex(p, x, y, z)
                .setColor(1.0F, 1.0F, 1.0F, 1.0F)
                .setUv(CREAM_UV_U, CREAM_UV_V)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(p, nx, ny, nz);
    }

    /**
     * 竖着的柱体：底面半径 r0，顶面半径 r1，从 y0 到 y1。r0 和 r1 不一样时就是锥形。
     * 只画侧面，顶面由 {@link #cap} 另外画。
     */
    private static void tapered(PoseStack.Pose p, VertexConsumer c, int sides, float r0, float r1,
                                float y0, float y1, int light, int overlay) {
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * (i + 1) / sides;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            // 法线取这一条边的朝向，侧面之间才有明暗差别，看得出立体
            float nx = c0 + c1, nz = s0 + s1;
            float len = Mth.sqrt(nx * nx + nz * nz);
            nx /= len;
            nz /= len;
            vertex(c, p, r0 * c0, y0, r0 * s0, nx, 0.0F, nz, light, overlay);
            vertex(c, p, r0 * c1, y0, r0 * s1, nx, 0.0F, nz, light, overlay);
            vertex(c, p, r1 * c1, y1, r1 * s1, nx, 0.0F, nz, light, overlay);
            vertex(c, p, r1 * c0, y1, r1 * s0, nx, 0.0F, nz, light, overlay);
        }
    }

    /** 朝上的圆面。 */
    private static void cap(PoseStack.Pose p, VertexConsumer c, int sides, float r, float y, int light, int overlay) {
        float[] up = {0.0F, 1.0F, 0.0F};
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * (i + 1) / sides;
            // 这种顶点格式每次固定读取 4 个顶点，第四个重复第一个，补满一组
            float[] first = {r * (float) Math.cos(a0), y, r * (float) Math.sin(a0)};
            vertex(c, p, 0.0F, y, 0.0F, up[0], up[1], up[2], light, overlay);
            vertex(c, p, first[0], first[1], first[2], up[0], up[1], up[2], light, overlay);
            vertex(c, p, r * (float) Math.cos(a1), y, r * (float) Math.sin(a1), up[0], up[1], up[2], light, overlay);
            vertex(c, p, first[0], first[1], first[2], up[0], up[1], up[2], light, overlay);
        }
    }

    /** 模型整体的高度（像素），用来把它摆在方块和物品空间的中间。 */
    public static float height() {
        return 10.0F;
    }
}
