package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import com.perasperaadastra.Disc;
import com.perasperaadastra.DiscItem;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一张真正的黑胶唱片：黑色的盘面、一圈圈的音轨、正中间是这首歌的封面，中心有轴孔。
 * <p>
 * 唱片位于物品空间的 XY 平面上，封面朝向 +z。
 * <p>
 * 物品栏里有两种显示：默认显示这张唱片完整的方形封面；鼠标指着它并按住 Shift 时，才改用下面的 3D 黑胶模型。
 * 拿在手上、丢在地上时始终是 3D 黑胶；放进展示框时显示完整封面。
 * 封面直接用原图贴上去，而不是先画进一张 16×16 的小图，因此清晰度只取决于封面文件本身。
 */
public class DiscItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final ResourceLocation WHITE =
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "textures/misc/white.png");

    /** 盘面半径（像素，1 方块 = 16 像素）。图标区域是 16×16，所以直径 14.8 几乎占满。 */
    private static final float RADIUS = 7.4F;
    /** 封面的半径。 */
    private static final float LABEL_R = 3.1F;
    private static final float THICKNESS = 0.3F;

    private static final float[] VINYL = {0.045F, 0.045F, 0.055F};
    private static final float[] VINYL_RING = {0.14F, 0.14F, 0.16F};
    private static final float[] HOLE = {0.0F, 0.0F, 0.0F};
    private static final float[] WHITE_COLOR = {1.0F, 1.0F, 1.0F};

    private static final int SEGMENTS = 48;
    private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();

    public DiscItemRenderer() {
        super(net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher(),
                net.minecraft.client.Minecraft.getInstance().getEntityModels());
    }

    private static RenderType type(ResourceLocation texture) {
        return TYPES.computeIfAbsent(texture, RenderType::entityCutoutNoCull);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ResourceLocation cover = RecordPlayerRenderer.coverTexture(stack);
        if (cover == null) {
            return;
        }
        // 展示框里显示完整封面，做法和原版平面物品放进展示框时完全一样：
        // 把"左下角在原点、边长 1"的封面绕方块中心转 180°、放大 2 倍。
        // 展示框自己会先把物品缩小到半格，这里放大 2 倍正好抵消，封面铺满整个方块
        if (displayContext == ItemDisplayContext.FIXED) {
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.5F, 0.5F);
            poseStack.scale(2.0F, 2.0F, 2.0F);
            // 展示框自己已经把物品转了 180°（ItemFrameRenderer 里 180 - yRot），原版平面物品的 fixed
            // 变换里再转 180° 把封面正面对着人。少了这一步我们看的是封面背面，图案左右颠倒。
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            // 展示框里的物品是在整个场景最后一起画的，这里不能提前提交，也不能改光照设置，
            // 否则同一面墙上其它展示框里的物品会被一起照亮。和原版一样只排队，由游戏统一绘制
            BakedModel model = Minecraft.getInstance().getModelManager().getModel(coverModelLocation(stack));
            List<BakedQuad> quads = model.getQuads(null, null, RandomSource.create(42L));
            Minecraft.getInstance().getItemRenderer().renderQuadList(poseStack,
                    buffer.getBuffer(Sheets.cutoutBlockSheet()), quads, stack, packedLight, packedOverlay);
            poseStack.popPose();
            return;
        }
        // 物品栏里默认显示完整封面；只有鼠标正指着这一张、并且按住 Shift 时，才改用 3D 黑胶模型
        if (displayContext == ItemDisplayContext.GUI && !(Screen.hasShiftDown() && isPointedAt(stack))) {
            renderCover(stack, poseStack, buffer, packedLight, packedOverlay);
            return;
        }
        poseStack.pushPose();
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        // 物品模型应当占据 0..1 的立体空间，中心在 (8, 8, 8)，否则在地面上会偏出物品所在的位置
        poseStack.translate(8.0F, 8.0F, 8.0F);
        PoseStack.Pose pose = poseStack.last();
        int overlay = OverlayTexture.NO_OVERLAY;
        VertexConsumer plain = buffer.getBuffer(type(WHITE));

        // 正面：先整面铺黑，音轨是几圈略亮的细环
        fan(plain, pose, THICKNESS, RADIUS, 1.0F, VINYL, packedLight, overlay);
        for (float radius = LABEL_R + 0.7F; radius < RADIUS - 0.6F; radius += 0.5F) {
            ring(plain, pose, THICKNESS + 0.01F, radius, radius + 0.1F, VINYL_RING, packedLight, overlay);
        }
        ring(plain, pose, THICKNESS + 0.01F, RADIUS - 0.4F, RADIUS - 0.15F, VINYL_RING, packedLight, overlay);
        // 背面与侧边
        fan(plain, pose, -THICKNESS, RADIUS, -1.0F, VINYL, packedLight, overlay);
        edge(plain, pose, packedLight, overlay);

        // 正中间的封面与轴孔。换贴图要切换渲染类型，所以放在最后。
        VertexConsumer label = buffer.getBuffer(type(cover));
        texturedFan(label, pose, THICKNESS + 0.02F, LABEL_R, packedLight, overlay);
        // 轴孔：回到纯色贴图，重新取一次缓冲即可
        fan(buffer.getBuffer(type(WHITE)), pose, THICKNESS + 0.04F, 0.32F, 1.0F, HOLE, packedLight, overlay);
        poseStack.popPose();
    }

    /** 这一帧里已经画到格子里的唱片，按画的先后排列。每一帧开始时清空，见 beginFrame。 */
    private static final List<ItemStack> DRAWN_THIS_FRAME = new ArrayList<>();

    /** 每一帧画界面之前调用一次。 */
    public static void beginFrame() {
        DRAWN_THIS_FRAME.clear();
    }

    /**
     * 正在画的这张唱片，是不是鼠标指着的那一格里的。
     * <p>
     * 物品栏里可能有几张一模一样的唱片，光比较"是不是同一张唱片"没法区分是哪一格，
     * 所以这样判断：界面是按格子的顺序一个一个画物品的，
     * 这里记下这是这一帧里第几次画这张唱片，再数一数鼠标指着的格子前面有几格里是同一张唱片，两者相等就是指着的那一格。
     */
    private static boolean isPointedAt(ItemStack stack) {
        DRAWN_THIS_FRAME.add(stack);
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.screen instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        // 鼠标位置要换算成界面坐标
        double mouseX = minecraft.mouseHandler.xpos() * minecraft.getWindow().getGuiScaledWidth() / minecraft.getWindow().getScreenWidth();
        double mouseY = minecraft.mouseHandler.ypos() * minecraft.getWindow().getGuiScaledHeight() / minecraft.getWindow().getScreenHeight();
        double left = screen.getGuiLeft();
        double top = screen.getGuiTop();
        Slot hovered = null;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive()
                    && mouseX >= left + slot.x && mouseX < left + slot.x + 16
                    && mouseY >= top + slot.y && mouseY < top + slot.y + 16) {
                hovered = slot;
            }
        }
        if (hovered == null || !ItemStack.isSameItemSameComponents(hovered.getItem(), stack)) {
            return false;
        }
        // 鼠标指着的格子前面，有几格里放的是同一张唱片
        int sameBefore = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive() && slot.index < hovered.index
                    && ItemStack.isSameItemSameComponents(slot.getItem(), stack)) {
                sameBefore++;
            }
        }
        // 这是这一帧里第几次画这张唱片（上面已经把这一次记进去了，所以减 1）
        int drawnBefore = -1;
        for (ItemStack drawn : DRAWN_THIS_FRAME) {
            if (ItemStack.isSameItemSameComponents(drawn, stack)) {
                drawnBefore++;
            }
        }
        return drawnBefore == sameBefore;
    }

    /**
     * 这张唱片的"纯封面"模型的位置。额外登记的模型必须用 standalone 这个变体名，
     * 这是这个版本的游戏对"不由方块或物品直接引用的模型"的硬性要求。
     */
    /** 41 张唱片各自的封面模型位置，启动时建好；渲染时每帧都要查，不再每次新建对象。 */
    private static final ModelResourceLocation[] COVER_MODELS = Disc.ALL.stream()
            .map(disc -> new ModelResourceLocation(
                    ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, disc.id() + "_cover"), "standalone"))
            .toArray(ModelResourceLocation[]::new);

    public static ModelResourceLocation coverModelLocation(Disc disc) {
        // 按 id 的编号取（disc_07 → 下标 6），和 Disc.ALL 的顺序一致
        int index = Integer.parseInt(disc.id().substring("disc_".length())) - 1;
        return COVER_MODELS[index];
    }

    private static ModelResourceLocation coverModelLocation(ItemStack stack) {
        if (stack.getItem() instanceof DiscItem discItem) {
            return coverModelLocation(discItem.disc());
        }
        return null;
    }

    /**
     * 在物品栏里显示完整的封面：取"纯封面"模型烘焙好的那个面，按普通平面物品的方式画出来，
     * 所以大小、清晰度和光照都与原版的平面物品一致。
     */
    private static void renderCover(ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
                                    int packedLight, int packedOverlay) {
        ModelResourceLocation location = coverModelLocation(stack);
        if (location == null) {
            return;
        }
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(location);
        List<BakedQuad> quads = model.getQuads(null, null, RandomSource.create(42L));
        // 平面物品要用平面光照（不做明暗渐变）。封面的明暗是在真正提交到屏幕时才计算的，
        // 所以必须先把这一批画完提交，再恢复立体物品的光照；提前恢复会让封面被压暗。
        Lighting.setupForFlatItems();
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        Minecraft.getInstance().getItemRenderer().renderQuadList(poseStack, consumer, quads, stack, packedLight, packedOverlay);
        if (buffer instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(Sheets.cutoutBlockSheet());
        }
        Lighting.setupFor3DItems();
    }

    /** 朝向 +z（nz = 1）或 -z（nz = -1）的纯色圆盘。 */
    private static void fan(VertexConsumer c, PoseStack.Pose p, float z, float r, float nz, float[] color,
                            int light, int overlay) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            // 每组固定读 4 个顶点，最后一个重复第一个，否则相邻的三角形会串位，盘面像是被镂空
            float x0 = r * (float) Math.cos(a0), y0 = r * (float) Math.sin(a0);
            float x1 = r * (float) Math.cos(a1), y1 = r * (float) Math.sin(a1);
            vertex(c, p, 0.0F, 0.0F, z, nz, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, x0, y0, z, nz, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, x1, y1, z, nz, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, 0.0F, 0.0F, z, nz, color, 0.5F, 0.5F, light, overlay);
        }
    }

    /** 朝向 +z 的细环。 */
    private static void ring(VertexConsumer c, PoseStack.Pose p, float z, float r0, float r1, float[] color,
                             int light, int overlay) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vertex(c, p, r0 * c0, r0 * s0, z, 1.0F, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, r1 * c0, r1 * s0, z, 1.0F, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, r1 * c1, r1 * s1, z, 1.0F, color, 0.5F, 0.5F, light, overlay);
            vertex(c, p, r0 * c1, r0 * s1, z, 1.0F, color, 0.5F, 0.5F, light, overlay);
        }
    }

    /** 唱片的侧边。 */
    private static void edge(VertexConsumer c, PoseStack.Pose p, int light, int overlay) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float nx = (c0 + c1) * 0.5F, ny = (s0 + s1) * 0.5F;
            side(c, p, RADIUS * c0, RADIUS * s0, -THICKNESS, nx, ny, light, overlay);
            side(c, p, RADIUS * c1, RADIUS * s1, -THICKNESS, nx, ny, light, overlay);
            side(c, p, RADIUS * c1, RADIUS * s1, THICKNESS, nx, ny, light, overlay);
            side(c, p, RADIUS * c0, RADIUS * s0, THICKNESS, nx, ny, light, overlay);
        }
    }

    /** 贴着封面的圆盘：整张方形封面居中裁圆，上方对应图片顶部。 */
    private static void texturedFan(VertexConsumer c, PoseStack.Pose p, float z, float r, int light, int overlay) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = r * (float) Math.cos(a0), y0 = r * (float) Math.sin(a0);
            float x1 = r * (float) Math.cos(a1), y1 = r * (float) Math.sin(a1);
            vertex(c, p, 0.0F, 0.0F, z, 1.0F, WHITE_COLOR, 0.5F, 0.5F, light, overlay);
            vertex(c, p, x0, y0, z, 1.0F, WHITE_COLOR, 0.5F + x0 / (2 * r), 0.5F - y0 / (2 * r), light, overlay);
            vertex(c, p, x1, y1, z, 1.0F, WHITE_COLOR, 0.5F + x1 / (2 * r), 0.5F - y1 / (2 * r), light, overlay);
            vertex(c, p, 0.0F, 0.0F, z, 1.0F, WHITE_COLOR, 0.5F, 0.5F, light, overlay);
        }
    }

    private static void vertex(VertexConsumer c, PoseStack.Pose p, float x, float y, float z, float nz,
                               float[] color, float u, float v, int light, int overlay) {
        c.addVertex(p, x, y, z)
                .setColor(color[0], color[1], color[2], 1.0F)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(p, 0.0F, 0.0F, nz);
    }

    private static void side(VertexConsumer c, PoseStack.Pose p, float x, float y, float z,
                             float nx, float ny, int light, int overlay) {
        c.addVertex(p, x, y, z)
                .setColor(VINYL[0], VINYL[1], VINYL[2], 1.0F)
                .setUv(0.5F, 0.0F)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(p, nx, ny, 0.0F);
    }
}
