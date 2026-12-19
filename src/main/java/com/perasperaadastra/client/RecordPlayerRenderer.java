package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.perasperaadastra.PerAsperaAdAstraMod;
import com.perasperaadastra.RecordPlayerBlock;
import com.perasperaadastra.RecordPlayerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * 黑胶唱片机，造型参考一台带透明防尘盖的木质唱机：
 * 薄薄的胡桃木机身，正面是一条黑色的喇叭网，左边是银色转盘，
 * 右后方是黑色的唱臂，顶部是一块可以掀起来的烟色透明防尘盖。
 * <p>
 * 整台机器都由这里直接写顶点画出来。唱片有没有、是哪一张，
 * 读方块状态和方块实体里同步过来的物品；防尘盖的开合读方块状态里的 open。
 * {@link RecordPlayerItemRenderer} 用同一个 {@link #draw} 画物品栏里的图标，保证两者一致。
 * <p>
 * 坐标全部是 1/16 方块（像素），原点在方块的西南下角，正面朝北，渲染前按方块朝向整体旋转。
 */
public class RecordPlayerRenderer implements BlockEntityRenderer<RecordPlayerBlockEntity> {

    private static final ResourceLocation WHITE =
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "textures/misc/white.png");
    /** 机身贴图 32×32：左上顶面木纹，右上侧面木纹，左下喇叭网，右下深色边条。 */
    private static final ResourceLocation WOOD =
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "textures/block/record_player_wood.png");
    /** 防尘盖贴图：带透明度的烟色。 */
    private static final ResourceLocation LID =
            ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "textures/block/record_player_lid.png");

    // ---- 颜色 ----
    private static final float[] SILVER = {0.78F, 0.79F, 0.82F};
    private static final float[] SILVER_DARK = {0.50F, 0.51F, 0.55F};
    private static final float[] VINYL = {0.045F, 0.045F, 0.055F};
    private static final float[] VINYL_RING = {0.135F, 0.135F, 0.155F};
    private static final float[] BLACK = {0.06F, 0.06F, 0.07F};
    private static final float[] WHITE_COLOR = {1.0F, 1.0F, 1.0F};

    // ---- 机身（像素）----
    private static final float X0 = 1.0F, X1 = 15.0F, Z0 = 1.0F, Z1 = 15.0F;
    /** 机身顶面的高度。 */
    private static final float DECK_Y = 4.2F;

    // ---- 转盘与唱臂的布局（像素）----
    private static final float DISC_X = 7.2F;
    private static final float DISC_Z = 8.4F;
    private static final float PLATTER_TOP = DECK_Y + 0.7F;
    private static final float VINYL_TOP = PLATTER_TOP + 0.3F;
    private static final float PLATTER_R = 5.0F;
    private static final float VINYL_R = 4.55F;
    private static final float LABEL_R = 2.0F;

    private static final float PIVOT_X = 13.4F;
    private static final float PIVOT_Z = 13.4F;
    private static final float ARM_Y = DECK_Y + 1.9F;
    private static final float ARM_LEN = 5.6F;

    private static final float YAW_REST = 0.0F;       // 唱臂停在唱臂托上
    /** 唱臂平移时抬起的角度（度）。抬得低一些：唱头和配重都不会顶到合上的防尘盖，唱针又离得开唱片。 */
    private static final float PITCH_LIFT = 6.0F;
    private static final float YAW_START = 20.9F;     // 唱针落在最外圈
    private static final float YAW_END = 41.8F;       // 唱针走到靠近盘心
    private static final float RPM = 33.333F;         // 黑胶的标准转速，实际显示时放慢一半

    // ---- 防尘盖（像素）----
    /** 铰链在机身后缘，略低于机身顶面，这样盖子关上时底边贴着机身，不会看起来悬空。 */
    private static final float HINGE_Y = DECK_Y - 0.15F;
    /** 铰链离后缘 0.7 像素：盖子立直后整块都落在自己的方块里，玩家才会被它挡住（碰撞范围出不了本格）。 */
    private static final float HINGE_Z = Z1 - 0.7F;
    private static final float LID_LEN = 12.0F;
    private static final float LID_HEIGHT = 3.3F;
    private static final float LID_HALF_WIDTH = 7.0F;
    private static final float LID_THICKNESS = 0.3F;
    /** 完全打开时转过的角度：正好竖直。再往后仰的话，盖子大部分会伸进后面的方块，玩家就能直接穿过去。 */
    private static final float LID_OPEN_ANGLE = 90.0F;

    public RecordPlayerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(RecordPlayerBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        Direction facing = be.getBlockState().getValue(RecordPlayerBlock.FACING);
        // 方块状态里的 has_record 是最可靠的信号：只要它变成 false，就算物品数据还没同步到，也不画唱片。
        // 这样取出唱片后，盘面上的黑胶、转动和唱针都会立刻恢复原状。
        ItemStack record = be.getBlockState().getValue(RecordPlayerBlock.HAS_RECORD) ? be.getTheItem() : ItemStack.EMPTY;
        boolean hasRecord = !record.isEmpty();
        // 唱片还在机器里、但这一遍已经放完了：唱臂抬回托架，黑胶停在最后一圈不再转
        boolean playedOut = hasRecord && be.isClientPlayedOut();
        boolean playing = hasRecord && !playedOut;
        long now = level.getGameTime();

        // 唱针的动作分三步：先抬起，再平移到目标位置上方，最后放下（插入）。
        // 放入唱片时从唱臂托移向唱片，取出唱片时按同样的三步移回来。
        // 抬起、放下各约 0.15 秒，平移约 0.25 秒，按真实时间计算，帧率高低不影响快慢。
        long nowMillis = net.minecraft.Util.getMillis();
        float armSeconds = be.clientArmLastMillis() < 0L ? 0.0F
                : Mth.clamp((nowMillis - be.clientArmLastMillis()) / 1000.0F, 0.0F, 0.1F);
        be.clientArmLastMillis(nowMillis);
        float armMove = be.clientArmMove;
        float armLift = be.clientArmLift;
        boolean arrived = playing ? armMove >= 1.0F : armMove <= 0.0F;
        if (!arrived && armLift < 1.0F) {
            // 第一步：抬起
            armLift = Math.min(1.0F, armLift + armSeconds / 0.15F);
        } else if (!arrived) {
            // 第二步：抬着平移
            armMove = playing ? Math.min(1.0F, armMove + armSeconds / 0.25F)
                    : Math.max(0.0F, armMove - armSeconds / 0.25F);
        } else {
            // 第三步：到了目标位置，放下
            armLift = Math.max(0.0F, armLift - armSeconds / 0.15F);
        }
        be.clientArmMove = armMove;
        be.clientArmLift = armLift;

        // 防尘盖的开合程度：0 = 关着，1 = 完全打开。按帧连续变化（游戏刻 + 部分刻），每一帧都在动。
        float lid = be.clientLid(be.getBlockState().getValue(RecordPlayerBlock.OPEN), now + partialTick);

        float progress = 0.0F;
        float spin = 0.0F;
        ResourceLocation cover = null;
        if (hasRecord) {
            float seconds = be.songLengthSeconds();
            if (seconds <= 0.0F) {
                seconds = 200.0F;
            }
            float totalTicks = seconds * 20.0F;
            float ticks;
            if (playedOut) {
                // 放完了：停在最后一圈的角度（和放完那一刻正好接上），唱针也留在线圈尽头
                ticks = totalTicks;
                progress = 1.0F;
            } else {
                // 动画从音乐真正开始播放那一刻数起；还没开始（唱针正在落下）时停在 0
                long startGameTime = be.clientSongStartGameTime();
                long elapsed = startGameTime < 0L ? 0L : Math.max(0L, now - startGameTime);
                ticks = Mth.clamp(elapsed + partialTick, 0.0F, totalTicks);
                progress = seconds <= 0.0F ? 1.0F : Mth.clamp(ticks / totalTicks, 0.0F, 1.0F);
            }
            // 每刻 10° 是真实的 33⅓ 转，在方块尺寸下显得太急，这里放慢一半。
            spin = (ticks * RPM * 3.0F / 20.0F) % 360.0F;
            cover = coverTexture(record);
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        // 模型的正面朝北。朝东时要把北面顺时针转 90 度，朝西时反过来转，
        // 东、西两个方向的角度不能写反，否则正面会背对玩家。
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> 270.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        }));
        poseStack.translate(-0.5, 0.0, -0.5);
        poseStack.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);

        draw(poseStack, buffer, packedLight, cover, spin, armLift, armMove, progress, lid);

        poseStack.popPose();
    }

    /** 盘心封面贴图的缓存：按唱片物品（注册表里的单例）缓存，渲染器每帧取一次也不用重新拼地址。 */
    private static final Map<net.minecraft.world.item.Item, ResourceLocation> COVER_CACHE = new java.util.IdentityHashMap<>();

    /** 这张唱片对应的盘心封面贴图。 */
    @Nullable
    public static ResourceLocation coverTexture(@Nullable ItemStack record) {
        if (record == null || record.isEmpty()) {
            return null;
        }
        net.minecraft.world.item.Item item = record.getItem();
        ResourceLocation cached = COVER_CACHE.get(item);
        if (cached == null) {
            cached = ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID,
                    "textures/item/" + BuiltInRegistries.ITEM.getKey(item).getPath() + ".png");
            COVER_CACHE.put(item, cached);
        }
        return cached;
    }

    /**
     * 画出一整台唱片机。传入的矩阵必须是"像素空间"（已缩放到 1/16，原点在方块西南下角，正面朝北）。
     *
     * @param cover    盘心封面；为 null 表示没有放唱片
     * @param spin     黑胶的旋转角度
     * @param lift     唱臂抬起的高度，0 = 放下，1 = 抬到最高
     * @param move     唱臂的位置，0 = 在唱臂托上方，1 = 在唱片上方
     * @param progress 歌曲播放进度，决定唱针从外圈走到内圈
     * @param lid      防尘盖打开的程度，0 = 关着，1 = 完全打开
     */
    public static void draw(PoseStack poseStack, MultiBufferSource buffer, int light,
                            @Nullable ResourceLocation cover, float spin, float lift, float move, float progress, float lid) {
        int overlay = OverlayTexture.NO_OVERLAY;

        // ---- 木质机身与正面的喇叭网 ----
        drawPlinth(poseStack, buffer.getBuffer(textureType(WOOD)), light, overlay);

        VertexConsumer plain = buffer.getBuffer(textureType(WHITE));
        PoseStack.Pose pose = poseStack.last();

        // ---- 转盘：银色的盘面加一圈略暗的边 ----
        cylinder(plain, pose, DISC_X, DISC_Z, DECK_Y, DECK_Y + 0.2F, PLATTER_R + 0.2F, SILVER_DARK, light, overlay);
        cylinder(plain, pose, DISC_X, DISC_Z, DECK_Y + 0.2F, PLATTER_TOP, PLATTER_R, SILVER, light, overlay);

        // ---- 黑胶：跟着主轴旋转 ----
        // 缓冲源同一时刻只允许一个共享 RenderType 处于打开状态，一换类型就会把上一个批次关掉，
        // 所以这里只画纯色几何，封面留到最后再画。
        poseStack.pushPose();
        poseStack.translate(DISC_X, 0.0F, DISC_Z);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.translate(-DISC_X, 0.0F, -DISC_Z);
        PoseStack.Pose spinning = poseStack.last();
        if (cover != null) {
            cylinder(plain, spinning, DISC_X, DISC_Z, PLATTER_TOP, VINYL_TOP, VINYL_R, VINYL, light, overlay);
            for (float radius = LABEL_R + 0.5F; radius < VINYL_R - 0.3F; radius += 0.42F) {   // 一圈圈的音轨
                ring(plain, spinning, DISC_X, DISC_Z, VINYL_TOP + 0.01F, radius, radius + 0.09F, VINYL_RING, light, overlay);
            }
        }
        poseStack.popPose();

        // ---- 主轴 ----
        cylinder(plain, pose, DISC_X, DISC_Z, DECK_Y, VINYL_TOP + 0.5F, 0.17F, SILVER, light, overlay);

        // ---- 唱臂：银色的底座，黑色的臂管、配重和唱头 ----
        float yaw = Mth.lerp(move, YAW_REST, Mth.lerp(progress, YAW_START, YAW_END));
        // 不播放时唱针是放下、搁在唱臂托上的；平移之前先绕着转轴抬起来
        float pitch = lift * PITCH_LIFT;
        cylinder(plain, pose, PIVOT_X, PIVOT_Z, DECK_Y, DECK_Y + 0.35F, 1.15F, BLACK, light, overlay);
        cylinder(plain, pose, PIVOT_X, PIVOT_Z, DECK_Y + 0.35F, ARM_Y - 0.4F, 0.8F, SILVER_DARK, light, overlay);
        cylinder(plain, pose, PIVOT_X, PIVOT_Z, ARM_Y - 0.4F, ARM_Y - 0.1F, 0.6F, SILVER, light, overlay);

        poseStack.pushPose();
        poseStack.translate(PIVOT_X, ARM_Y, PIVOT_Z);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        PoseStack.Pose armPose = poseStack.last();
        // 臂管：从转轴朝北伸出
        box(plain, armPose, -0.2F, -0.2F, -ARM_LEN, 0.2F, 0.2F, 0.6F, BLACK, light, overlay);
        // 配重：短一点、细一点，唱臂摆到唱片上方时后端也留在防尘盖里面，盖上盖子不会穿出去
        box(plain, armPose, -0.45F, -0.45F, 0.4F, 0.45F, 0.45F, 0.75F, BLACK, light, overlay);
        // 唱头：下面做成较厚的唱头壳，把唱针的大部分包在里面
        box(plain, armPose, -0.42F, -0.62F, -ARM_LEN - 0.8F, 0.42F, 0.25F, -ARM_LEN + 0.2F, BLACK, light, overlay);
        // 唱针：从唱头壳底面一直伸到唱片的盘面上。放下时尖端落在盘面高度，看着是"扎"在唱片上；
        // 平时（搁在唱臂托上时）尖端正好搁在臂托顶面
        box(plain, armPose, -0.08F, -1.45F, -ARM_LEN - 0.62F, 0.08F, -0.6F, -ARM_LEN - 0.42F, SILVER, light, overlay);
        poseStack.popPose();

        // ---- 唱臂托：不播放时唱臂停在上面 ----
        // 一根立柱，顶面正好和唱头壳底面齐平：唱针整个插在柱子里面，只露出唱头搁在柱顶上
        box(plain, pose, PIVOT_X - 0.45F, DECK_Y, PIVOT_Z - ARM_LEN - 0.8F,
                PIVOT_X + 0.45F, ARM_Y - 0.62F, PIVOT_Z - ARM_LEN + 0.2F, BLACK, light, overlay);

        // ---- 盘心封面：纯色几何全部写完之后才切换贴图 ----
        if (cover != null) {
            poseStack.pushPose();
            poseStack.translate(DISC_X, 0.0F, DISC_Z);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            poseStack.translate(-DISC_X, 0.0F, -DISC_Z);
            VertexConsumer label = buffer.getBuffer(textureType(cover));
            texturedDisc(label, poseStack.last(), DISC_X, DISC_Z, VINYL_TOP + 0.02F, LABEL_R, light, overlay);
            poseStack.popPose();
        }

        // ---- 透明防尘盖：最后画，它是不透明度混合的 ----
        drawLid(poseStack, buffer.getBuffer(RenderType.entityTranslucent(LID)), light, overlay, lid);
    }

    // ===== 机身 =====

    /** 贴图上四块区域的左上角和大小（像素，整张 32×32）。 */
    private static final int TEX = 32;
    private static final float[][] UV_TOP = {{0, 0, 16, 16}};
    private static final float[][] UV_SIDE = {{16, 0, 16, 16}};
    private static final float[][] UV_GRILLE = {{0, 16, 16, 16}};

    private static void drawPlinth(PoseStack poseStack, VertexConsumer c, int light, int overlay) {
        PoseStack.Pose p = poseStack.last();
        // 机身直接落到地面：底面留在 0，不能留缝，否则从侧面看唱片机会像浮空一样
        float y0 = 0.0F;
        // 顶面
        texQuad(c, p,
                new float[]{X0, DECK_Y, Z0}, new float[]{X1, DECK_Y, Z0},
                new float[]{X1, DECK_Y, Z1}, new float[]{X0, DECK_Y, Z1},
                new float[]{0, 1, 0}, UV_TOP, light, overlay);
        // 正面（北）
        texQuad(c, p,
                new float[]{X1, DECK_Y, Z0}, new float[]{X0, DECK_Y, Z0},
                new float[]{X0, y0, Z0}, new float[]{X1, y0, Z0},
                new float[]{0, 0, -1}, UV_SIDE, light, overlay);
        // 背面（南）
        texQuad(c, p,
                new float[]{X0, DECK_Y, Z1}, new float[]{X1, DECK_Y, Z1},
                new float[]{X1, y0, Z1}, new float[]{X0, y0, Z1},
                new float[]{0, 0, 1}, UV_SIDE, light, overlay);
        // 左右两面
        texQuad(c, p,
                new float[]{X0, DECK_Y, Z0}, new float[]{X0, DECK_Y, Z1},
                new float[]{X0, y0, Z1}, new float[]{X0, y0, Z0},
                new float[]{-1, 0, 0}, UV_SIDE, light, overlay);
        texQuad(c, p,
                new float[]{X1, DECK_Y, Z1}, new float[]{X1, DECK_Y, Z0},
                new float[]{X1, y0, Z0}, new float[]{X1, y0, Z1},
                new float[]{1, 0, 0}, UV_SIDE, light, overlay);
        // 正面的喇叭网：比机身正面略微凸出一点，避免和机身表面重叠后闪烁
        float g = 0.04F;
        texQuad(c, p,
                new float[]{X1 - 1.2F, DECK_Y - 0.9F, Z0 - g}, new float[]{X0 + 1.2F, DECK_Y - 0.9F, Z0 - g},
                new float[]{X0 + 1.2F, y0 + 0.6F, Z0 - g}, new float[]{X1 - 1.2F, y0 + 0.6F, Z0 - g},
                new float[]{0, 0, -1}, UV_GRILLE, light, overlay);
        // 底部的深色底座
        VertexConsumer plain = c;
        quad(plain, p,
                new float[]{X0 + 0.4F, y0, Z1 - 0.4F}, new float[]{X1 - 0.4F, y0, Z1 - 0.4F},
                new float[]{X1 - 0.4F, y0, Z0 + 0.4F}, new float[]{X0 + 0.4F, y0, Z0 + 0.4F},
                new float[]{0, -1, 0}, new float[]{0.16F, 0.16F, 0.18F}, light, overlay);
    }

    /**
     * 透明防尘盖：一个五面的薄盒（底面敞开），绕后缘的铰链转动。
     * lid = 0 时平盖在机身上，lid = 1 时立起来并略向后仰。
     */
    private static void drawLid(PoseStack poseStack, VertexConsumer c, int light, int overlay, float lid) {
        poseStack.pushPose();
        poseStack.translate(8.0F, HINGE_Y, HINGE_Z);
        poseStack.mulPose(Axis.XP.rotationDegrees(lid * LID_OPEN_ANGLE));
        PoseStack.Pose p = poseStack.last();

        float hw = LID_HALF_WIDTH;
        float zF = -LID_LEN;              // 盖子的前沿
        float t = LID_THICKNESS;
        float[] up = {0, 1, 0}, down = {0, -1, 0}, north = {0, 0, -1}, south = {0, 0, 1};
        float[] west = {-1, 0, 0}, east = {1, 0, 0};
        float[] color = WHITE_COLOR;

        // 顶板
        quad(c, p, new float[]{-hw, LID_HEIGHT, 0}, new float[]{hw, LID_HEIGHT, 0},
                new float[]{hw, LID_HEIGHT, zF}, new float[]{-hw, LID_HEIGHT, zF}, up, color, light, overlay);
        quad(c, p, new float[]{-hw, LID_HEIGHT - t, zF}, new float[]{hw, LID_HEIGHT - t, zF},
                new float[]{hw, LID_HEIGHT - t, 0}, new float[]{-hw, LID_HEIGHT - t, 0}, down, color, light, overlay);
        // 前板
        quad(c, p, new float[]{hw, LID_HEIGHT, zF}, new float[]{-hw, LID_HEIGHT, zF},
                new float[]{-hw, 0, zF}, new float[]{hw, 0, zF}, north, color, light, overlay);
        quad(c, p, new float[]{-hw, LID_HEIGHT, zF + t}, new float[]{hw, LID_HEIGHT, zF + t},
                new float[]{hw, 0, zF + t}, new float[]{-hw, 0, zF + t}, south, color, light, overlay);
        // 左右两块侧板
        quad(c, p, new float[]{-hw, LID_HEIGHT, 0}, new float[]{-hw, LID_HEIGHT, zF},
                new float[]{-hw, 0, zF}, new float[]{-hw, 0, 0}, west, color, light, overlay);
        quad(c, p, new float[]{-hw + t, LID_HEIGHT, zF}, new float[]{-hw + t, LID_HEIGHT, 0},
                new float[]{-hw + t, 0, 0}, new float[]{-hw + t, 0, zF}, east, color, light, overlay);
        quad(c, p, new float[]{hw, LID_HEIGHT, zF}, new float[]{hw, LID_HEIGHT, 0},
                new float[]{hw, 0, 0}, new float[]{hw, 0, zF}, east, color, light, overlay);
        quad(c, p, new float[]{hw - t, LID_HEIGHT, 0}, new float[]{hw - t, LID_HEIGHT, zF},
                new float[]{hw - t, 0, zF}, new float[]{hw - t, 0, 0}, west, color, light, overlay);
        // 后板（靠铰链的一侧）
        quad(c, p, new float[]{-hw, LID_HEIGHT, -t}, new float[]{hw, LID_HEIGHT, -t},
                new float[]{hw, 0, -t}, new float[]{-hw, 0, -t}, south, color, light, overlay);

        poseStack.popPose();
    }

    /** 每种贴图复用一个 RenderType：它的 equals 是引用比较，每帧新建会让缓冲源反复切批次。 */
    private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();

    private static RenderType textureType(ResourceLocation texture) {
        return TYPES.computeIfAbsent(texture, RenderType::entityCutoutNoCull);
    }

    // ===== 几何工具：全部直接写顶点，单位为像素 =====

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                               float nx, float ny, float nz, float u, float v, float[] color,
                               int light, int overlay) {
        consumer.addVertex(pose, x, y, z)
                .setColor(color[0], color[1], color[2], 1.0F)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static void quad(VertexConsumer c, PoseStack.Pose p, float[] a, float[] b, float[] d, float[] e,
                             float[] n, float[] color, int light, int overlay) {
        vertex(c, p, a[0], a[1], a[2], n[0], n[1], n[2], 0.5F, 0.5F, color, light, overlay);
        vertex(c, p, b[0], b[1], b[2], n[0], n[1], n[2], 0.5F, 0.5F, color, light, overlay);
        vertex(c, p, d[0], d[1], d[2], n[0], n[1], n[2], 0.5F, 0.5F, color, light, overlay);
        vertex(c, p, e[0], e[1], e[2], n[0], n[1], n[2], 0.5F, 0.5F, color, light, overlay);
    }

    /** 贴着贴图上某一块矩形区域的四边形：a 是左上角，b 右上，d 右下，e 左下。 */
    private static void texQuad(VertexConsumer c, PoseStack.Pose p, float[] a, float[] b, float[] d, float[] e,
                                float[] n, float[][] uv, int light, int overlay) {
        float u0 = uv[0][0] / TEX, v0 = uv[0][1] / TEX;
        float u1 = (uv[0][0] + uv[0][2]) / TEX, v1 = (uv[0][1] + uv[0][3]) / TEX;
        float[] white = WHITE_COLOR;
        vertex(c, p, a[0], a[1], a[2], n[0], n[1], n[2], u0, v0, white, light, overlay);
        vertex(c, p, b[0], b[1], b[2], n[0], n[1], n[2], u1, v0, white, light, overlay);
        vertex(c, p, d[0], d[1], d[2], n[0], n[1], n[2], u1, v1, white, light, overlay);
        vertex(c, p, e[0], e[1], e[2], n[0], n[1], n[2], u0, v1, white, light, overlay);
    }

    /** 轴对齐的长方体（不画底面）。 */
    private static void box(VertexConsumer c, PoseStack.Pose p, float x0, float y0, float z0,
                            float x1, float y1, float z1, float[] color, int light, int overlay) {
        quad(c, p, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, new float[]{x0, y1, z0},
                new float[]{0, 1, 0}, color, light, overlay);
        quad(c, p, new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, new float[]{x0, y1, z0},
                new float[]{0, 0, -1}, color, light, overlay);
        quad(c, p, new float[]{x1, y0, z1}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1},
                new float[]{0, 0, 1}, color, light, overlay);
        quad(c, p, new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, new float[]{x0, y1, z1},
                new float[]{-1, 0, 0}, color, light, overlay);
        quad(c, p, new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0},
                new float[]{1, 0, 0}, color, light, overlay);
    }

    private static final int SEGMENTS = 48;

    /** 短圆柱：顶面 + 侧面（底面被挡住，省掉）。 */
    private static void cylinder(VertexConsumer c, PoseStack.Pose p, float cx, float cz, float y0, float y1,
                                 float r, float[] color, int light, int overlay) {
        disc(c, p, cx, cz, y1, r, color, light, overlay);
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = cx + r * (float) Math.cos(a0), z0 = cz + r * (float) Math.sin(a0);
            float x1 = cx + r * (float) Math.cos(a1), z1 = cz + r * (float) Math.sin(a1);
            float[] n = {(x0 + x1) * 0.5F - cx, 0, (z0 + z1) * 0.5F - cz};
            quad(c, p, new float[]{x0, y0, z0}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, new float[]{x0, y1, z0},
                    n, color, light, overlay);
        }
    }

    /**
     * 三角形。这种顶点格式每次固定读取 4 个顶点，只写 3 个的话相邻的三角形会互相错位，
     * 盘面看起来就像被镂空了一块，所以第四个顶点重复第一个，补满一组。
     */
    private static void triangle(VertexConsumer c, PoseStack.Pose p, float[] a, float[] b, float[] d,
                                 float[] n, float uA, float vA, float uB, float vB, float uD, float vD,
                                 float[] color, int light, int overlay) {
        vertex(c, p, a[0], a[1], a[2], n[0], n[1], n[2], uA, vA, color, light, overlay);
        vertex(c, p, b[0], b[1], b[2], n[0], n[1], n[2], uB, vB, color, light, overlay);
        vertex(c, p, d[0], d[1], d[2], n[0], n[1], n[2], uD, vD, color, light, overlay);
        vertex(c, p, a[0], a[1], a[2], n[0], n[1], n[2], uA, vA, color, light, overlay);
    }

    /** 朝上的实心圆盘。 */
    private static void disc(VertexConsumer c, PoseStack.Pose p, float cx, float cz, float y, float r,
                             float[] color, int light, int overlay) {
        float[] up = {0, 1, 0};
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float[] center = {cx, y, cz};
            triangle(c, p, center,
                    new float[]{cx + r * (float) Math.cos(a0), y, cz + r * (float) Math.sin(a0)},
                    new float[]{cx + r * (float) Math.cos(a1), y, cz + r * (float) Math.sin(a1)},
                    up, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F, color, light, overlay);
        }
    }

    /** 朝上的细环（黑胶上的音轨）。 */
    private static void ring(VertexConsumer c, PoseStack.Pose p, float cx, float cz, float y, float r0, float r1,
                             float[] color, int light, int overlay) {
        float[] up = {0, 1, 0};
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            quad(c, p,
                    new float[]{cx + r0 * (float) Math.cos(a0), y, cz + r0 * (float) Math.sin(a0)},
                    new float[]{cx + r1 * (float) Math.cos(a0), y, cz + r1 * (float) Math.sin(a0)},
                    new float[]{cx + r1 * (float) Math.cos(a1), y, cz + r1 * (float) Math.sin(a1)},
                    new float[]{cx + r0 * (float) Math.cos(a1), y, cz + r0 * (float) Math.sin(a1)},
                    up, color, light, overlay);
        }
    }

    /** 朝上的圆盘，贴图按整张方形封面居中裁圆。 */
    private static void texturedDisc(VertexConsumer c, PoseStack.Pose p, float cx, float cz, float y, float r,
                                     int light, int overlay) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS;
            double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = r * (float) Math.cos(a0), z0 = r * (float) Math.sin(a0);
            float x1 = r * (float) Math.cos(a1), z1 = r * (float) Math.sin(a1);
            // 从上往下看时北边是画面上方，所以 v 随 z 增大
            triangle(c, p, new float[]{cx, y, cz},
                    new float[]{cx + x0, y, cz + z0}, new float[]{cx + x1, y, cz + z1},
                    new float[]{0, 1, 0},
                    0.5F, 0.5F,
                    0.5F + x0 / (2 * r), 0.5F + z0 / (2 * r),
                    0.5F + x1 / (2 * r), 0.5F + z1 / (2 * r),
                    WHITE_COLOR, light, overlay);
        }
    }

    /** 这台唱片机的转盘和唱臂在 96 格内都还看得清，比默认的 64 格稍远一点。 */
    @Override
    public int getViewDistance() {
        return 96;
    }
}
