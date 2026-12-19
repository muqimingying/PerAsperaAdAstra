package com.perasperaadastra.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在指定位置放一只装着固定唱片的箱子。
 * <p>
 * 这些位置原版没有箱子，所以只能用地物来放：
 * <ul>
 *   <li>{@code buried}：埋在地表以下 5~14 格的实心方块里（风袭砂砾丘陵）。</li>
 *   <li>{@code under_mushroom}：巨型蘑菇的菌柄正下方一格（蘑菇岛、黑森林）。</li>
 *   <li>{@code under_large_oak}：大型橡树的树干正下方一格。</li>
 *   <li>{@code surface}：末地小岛的“重心”那一列的地表上面一格。</li>
 * </ul>
 * 箱子的内容物是一张必定出唱片的战利品表，所以箱子里必然有这张唱片。
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.perasperaadastra.PerAsperaAdAstraMod.MODID)
public class DiscChestFeature extends Feature<DiscChestConfiguration> {

    /** "一片区域只能有一个"用的区域边长（方块）。512×512 约等于一座中等大小的蘑菇岛。 */
    private static final int AREA_SIZE = 512;
    private static final int AREA_SHIFT = Integer.numberOfTrailingZeros(AREA_SIZE);
    private static final double LARGE_OAK_CHANCE = 0.3;
    private static final double SURFACE_CHANCE = 0.02;
    /** 存档里"区域已占"记录的键前缀：area|<维度>|<区域与唱片> */
    private static final String AREA_DATA_PREFIX = "area|";

    /**
     * 已经放过的区域。按 "维度 → {区域坐标:唱片}" 记录，一个区域同一张唱片只放一次。
     * 世界生成跑在别的线程上，这里先在内存里占位（{@link ConcurrentHashMap}），
     * 再交给主线程写进存档（{@link com.perasperaadastra.loot.DiscLootData}），服务器重启后也能读回来。
     */
    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Set<String>> CLAIMED_AREAS =
            new ConcurrentHashMap<>();

    /** 服务器关闭或切换存档时清空内存里的记录；下次加载主世界时会从存档读回来。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        CLAIMED_AREAS.clear();
    }

    /** 加载主世界时，把上次存档里记下的区域占用读回内存，服务器重启后同一片区域不会再出第二只。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onLevelLoad(net.neoforged.neoforge.event.level.LevelEvent.Load event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel)
                || serverLevel != serverLevel.getServer().overworld()) {
            return;
        }
        for (String key : com.perasperaadastra.loot.DiscLootData.get(serverLevel).keysWithPrefix(AREA_DATA_PREFIX)) {
            String[] parts = key.split("\\|", 3);
            if (parts.length != 3) {
                continue;
            }
            ResourceLocation dimId = ResourceLocation.tryParse(parts[1]);
            if (dimId != null) {
                CLAIMED_AREAS.computeIfAbsent(ResourceKey.create(Registries.DIMENSION, dimId), k -> ConcurrentHashMap.newKeySet())
                        .add(parts[2]);
            }
        }
    }

    public DiscChestFeature() {
        super(DiscChestConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<DiscChestConfiguration> context) {
        DiscChestConfiguration config = context.config();
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        BlockPos chestPos = switch (config.mode()) {
            case BURIED -> findBuried(level, origin, cursor, random);
            case UNDER_MUSHROOM -> findUnderMushroom(level, origin, cursor);
            case UNDER_LARGE_OAK -> random.nextFloat() < LARGE_OAK_CHANCE
                    ? findUnderLargeOak(level, origin, cursor) : null;
            case SURFACE -> random.nextFloat() < SURFACE_CHANCE ? findIslandCenter(level, origin, cursor) : null;
        };
        if (chestPos == null) {
            return false;
        }
        // 箱子落在本区块之外（比如岛心在隔壁区块）时这一轮什么都不做，留给隔壁区块自己生成；先别把区域占掉
        if (!level.ensureCanWrite(chestPos)) {
            return false;
        }

        // 先原子地占住这块区域（生成线程不止一个，检查和占位必须一步完成）；箱子没放成就让出来
        if (config.onePerArea() && !tryClaimArea(level, chestPos, config.table())) {
            return false;
        }
        if (!placeChest(level, chestPos, config.table(), random)) {
            if (config.onePerArea()) {
                releaseArea(level, chestPos, config.table());
            }
            return false;
        }
        if (config.onePerArea()) {
            saveAreaClaim(level, chestPos, config.table());
        }
        return true;
    }

    private static String areaKey(BlockPos pos, String table) {
        return (pos.getX() >> AREA_SHIFT) + "," + (pos.getZ() >> AREA_SHIFT) + ":" + table;
    }

    /** 占住这块区域；已经被占（或被别的生成线程抢先占住）时返回 false。 */
    private static boolean tryClaimArea(WorldGenLevel level, BlockPos pos, String table) {
        Set<String> areas = CLAIMED_AREAS.computeIfAbsent(level.getLevel().dimension(), key -> ConcurrentHashMap.newKeySet());
        return areas.add(areaKey(pos, table));
    }

    /** 箱子没放成，把刚才占的区域让出来。 */
    private static void releaseArea(WorldGenLevel level, BlockPos pos, String table) {
        Set<String> areas = CLAIMED_AREAS.get(level.getLevel().dimension());
        if (areas != null) {
            areas.remove(areaKey(pos, table));
        }
    }

    /** 把占位写进存档。世界生成跑在别的线程上，交给主线程去写。 */
    private static void saveAreaClaim(WorldGenLevel level, BlockPos pos, String table) {
        net.minecraft.server.level.ServerLevel serverLevel = level.getLevel();
        String key = AREA_DATA_PREFIX + serverLevel.dimension().location() + "|" + areaKey(pos, table);
        serverLevel.getServer().execute(() -> {
            try {
                com.perasperaadastra.loot.DiscLootData.get(serverLevel.getServer().overworld()).claim(key);
            } catch (RuntimeException ignored) {
                // 服务器正在关闭时可能写不进去，忽略即可
            }
        });
    }

    /** 从地表往下数 5~14 格，找到一串连续三格实心方块，把最下面那格换成箱子。 */
    private static BlockPos findBuried(WorldGenLevel level, BlockPos origin, BlockPos.MutableBlockPos cursor, RandomSource random) {
        int x = origin.getX();
        int z = origin.getZ();
        int minY = level.getMinBuildHeight();
        int surface = topNonAir(level, x, z, cursor);
        if (surface < minY + 20) {
            return null;
        }
        // 用世界生成自己的随机数（工作线程安全），不去动主线程的 level.getRandom()
        int y = surface - 5 - random.nextInt(10);
        while (y > minY + 2) {
            cursor.set(x, y, z);
            if (isSolidGround(level.getBlockState(cursor))
                    && isSolidGround(level.getBlockState(cursor.move(0, 1, 0)))
                    && isSolidGround(level.getBlockState(cursor.move(0, 1, 0)))) {
                cursor.set(x, y, z);
                return new BlockPos(x, y, z);
            }
            y--;
        }
        return null;
    }

    /** 在本区块的所有柱子里找巨型蘑菇的菌柄，返回菌柄正下方一格。 */
    private static BlockPos findUnderMushroom(WorldGenLevel level, BlockPos origin, BlockPos.MutableBlockPos cursor) {
        ChunkPos chunk = new ChunkPos(origin);
        int minY = level.getMinBuildHeight() + 1;
        int maxY = level.getMaxBuildHeight() - 2;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = chunk.getMinBlockX() + dx;
                int z = chunk.getMinBlockZ() + dz;
                int top = Math.min(maxY, topNonAir(level, x, z, cursor));
                // 绝大部分柱子的最上面一格不是巨型蘑菇（只是树叶、草之类），直接跳过，不用整列往下扫
                if (!isMushroom(level.getBlockState(cursor.set(x, top, z)))) {
                    continue;
                }
                // 从菌盖/菌柄顶部往下走到菌柄底部；至少要有 4 格高才算巨型蘑菇
                int base = top;
                int height = 0;
                while (base > minY && isMushroom(level.getBlockState(cursor.set(x, base, z)))) {
                    base--;
                    height++;
                }
                if (height >= 4 && isGround(level.getBlockState(cursor.set(x, base, z)))) {
                    return new BlockPos(x, base, z);
                }
            }
        }
        return null;
    }

    /** 在本区块找大型橡树：某段橡木原木上面还是原木、侧面也连着原木（树枝的分叉点），返回树干正下方一格。 */
    private static BlockPos findUnderLargeOak(WorldGenLevel level, BlockPos origin, BlockPos.MutableBlockPos cursor) {
        ChunkPos chunk = new ChunkPos(origin);
        int minY = level.getMinBuildHeight() + 1;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = chunk.getMinBlockX() + dx;
                int z = chunk.getMinBlockZ() + dz;
                int top = topNonAir(level, x, z, cursor);
                for (int y = Math.min(top, level.getMaxBuildHeight() - 3); y >= Math.max(minY, top - 18); y--) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).is(Blocks.OAK_LOG)) {
                        continue;
                    }
                    if (!level.getBlockState(cursor.move(0, 1, 0)).is(Blocks.OAK_LOG)) {
                        continue;
                    }
                    boolean branch = level.getBlockState(cursor.set(x + 1, y, z)).is(Blocks.OAK_LOG)
                            || level.getBlockState(cursor.set(x - 1, y, z)).is(Blocks.OAK_LOG)
                            || level.getBlockState(cursor.set(x, y, z + 1)).is(Blocks.OAK_LOG)
                            || level.getBlockState(cursor.set(x, y, z - 1)).is(Blocks.OAK_LOG);
                    if (!branch) {
                        continue;
                    }
                    int base = y;
                    while (base > minY && level.getBlockState(cursor.set(x, base, z)).is(Blocks.OAK_LOG)) {
                        base--;
                    }
                    if (isGround(level.getBlockState(cursor.set(x, base, z)))) {
                        return new BlockPos(x, base, z);
                    }
                    break;
                }
            }
        }
        return null;
    }

    /** 扫描末地小岛轮廓的半径和高度范围。小岛一般直径 20 格上下，重心和边缘高差不超过十几格。 */
    private static final int ISLAND_SCAN_RADIUS = 20;
    private static final int ISLAND_Y_BAND = 12;
    /** 末地主岛中心附近这么多格以内不生成（主岛半径一百格出头）。 */
    private static final int MAIN_ISLAND_CLEARANCE = 180;

    /**
     * 以原点为起点扫出这座末地小岛的轮廓，取所有岛柱的“重心”作为岛的中间，箱子放在那一列的地表上。
     * 重心那一列碰巧不是岛时（岛形很扁），退而找离重心最近的岛柱。读不到的邻区块直接跳过。
     */
    private static BlockPos findIslandCenter(WorldGenLevel level, BlockPos origin, BlockPos.MutableBlockPos cursor) {
        // 末地主岛就在坐标原点周围（半径一百多格），这一圈一律不生成
        double distSq = (double) origin.getX() * origin.getX() + (double) origin.getZ() * origin.getZ();
        if (distSq < MAIN_ISLAND_CLEARANCE * (double) MAIN_ISLAND_CLEARANCE) {
            return null;
        }
        int originTop = topNonAir(level, origin.getX(), origin.getZ(), cursor);
        cursor.set(origin.getX(), originTop, origin.getZ());
        if (!level.getBlockState(cursor).is(Blocks.END_STONE)) {
            return null;
        }
        Map<Long, Boolean> reachableChunks = new HashMap<>();
        double sumX = 0;
        double sumZ = 0;
        int columns = 0;
        int readable = 0;
        for (int dx = -ISLAND_SCAN_RADIUS; dx <= ISLAND_SCAN_RADIUS; dx++) {
            for (int dz = -ISLAND_SCAN_RADIUS; dz <= ISLAND_SCAN_RADIUS; dz++) {
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                if (!chunkReadable(level, reachableChunks, x, z)) {
                    continue;
                }
                readable++;
                if (islandTop(level, x, z, originTop, cursor) >= 0) {
                    sumX += x;
                    sumZ += z;
                    columns++;
                }
            }
        }
        if (columns == 0) {
            return null;
        }
        // 只在小岛放箱子：末地主岛（以及别处的大岛）整片都是末地石，43×43 的扫描框几乎被填满
        if (columns * 10 >= readable * 7) {
            return null;
        }
        int centerX = (int) Math.floor(sumX / columns + 0.5);
        int centerZ = (int) Math.floor(sumZ / columns + 0.5);
        for (int r = 0; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int top = islandTop(level, centerX + dx, centerZ + dz, originTop, cursor);
                    if (top >= 0) {
                        return new BlockPos(centerX + dx, top + 1, centerZ + dz);
                    }
                }
            }
        }
        return null;
    }

    /** 这一列在原点高度 ±{@link #ISLAND_Y_BAND} 内最高的方块是不是末地石；是就返回它的高度，否则 -1。 */
    private static int islandTop(WorldGenLevel level, int x, int z, int originTop, BlockPos.MutableBlockPos cursor) {
        int y = Math.min(level.getMaxBuildHeight() - 1, originTop + ISLAND_Y_BAND);
        int bottom = Math.max(level.getMinBuildHeight(), originTop - ISLAND_Y_BAND);
        for (; y >= bottom; y--) {
            BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (!state.isAir()) {
                return state.is(Blocks.END_STONE) ? y : -1;
            }
        }
        return -1;
    }

    /** 世界生成时只能读当前区块周围的几个区块，读不到的列不参与统计 */
    private static boolean chunkReadable(WorldGenLevel level, Map<Long, Boolean> cache, int x, int z) {
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        return cache.computeIfAbsent(key, k -> level.getChunk(x >> 4, z >> 4, ChunkStatus.EMPTY, false) != null);
    }

    /**
     * 这一列从上往下第一个不是空气的方块的 y。
     * 先问这一列的高度图（世界生成期间放上去的方块也会更新它），从那个高度开始往下找，
     * 不再从世界顶部一路扫到底；读不到高度图的列才退回整列扫描。
     */
    private static int topNonAir(WorldGenLevel level, int x, int z, BlockPos.MutableBlockPos cursor) {
        int y = level.getMaxBuildHeight() - 1;
        var chunk = level.getChunk(x >> 4, z >> 4, ChunkStatus.EMPTY, false);
        if (chunk != null) {
            try {
                y = Math.min(y, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15));
            } catch (NullPointerException ignored) {
                // 这个区块还没有高度图（例如旁边尚未生成的区块），退回整列扫描
            }
        }
        for (; y > level.getMinBuildHeight(); y--) {
            if (!level.getBlockState(cursor.set(x, y, z)).isAir()) {
                return y;
            }
        }
        return level.getMinBuildHeight();
    }

    private static boolean isMushroom(BlockState state) {
        return state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.BROWN_MUSHROOM_BLOCK)
                || state.is(Blocks.RED_MUSHROOM_BLOCK);
    }

    /** 可以被箱子替换掉的地面方块。 */
    private static boolean isGround(BlockState state) {
        return state.isSolid() && !state.is(Blocks.CHEST) && !state.is(Blocks.BEDROCK);
    }

    private static boolean isSolidGround(BlockState state) {
        return isGround(state) || state.is(Blocks.GRAVEL) || state.is(Blocks.SAND);
    }

    /** 27 格箱子正中间那一格。 */
    private static final int CENTER_SLOT = 13;

    /**
     * 放箱子，并把唱片直接摆进正中间那一格。
     * <p>
     * 不挂战利品表：战利品表是开箱那一刻才掷的，落在哪一格由游戏随机决定，
     * 想让唱片固定居中就只能自己塞。
     */
    private static boolean placeChest(WorldGenLevel level, BlockPos pos, String table, RandomSource random) {
        if (!level.ensureCanWrite(pos)) {
            return false;
        }
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.Container container)) {
            return false;
        }
        if (table.startsWith("disc_")) {
            int index;
            try {
                index = Integer.parseInt(table.substring("disc_".length()));
            } catch (NumberFormatException e) {
                index = -1;
            }
            if (index >= 1 && index <= com.perasperaadastra.PerAsperaAdAstraMod.DISC_ITEMS.size()) {
                container.setItem(CENTER_SLOT,
                        new net.minecraft.world.item.ItemStack(
                                com.perasperaadastra.PerAsperaAdAstraMod.DISC_ITEMS.get(index - 1).get()));
                container.setChanged();
                return true;
            }
        }
        // 不是单曲表就照旧挂战利品表
        if (container instanceof RandomizableContainer randomizable) {
            randomizable.setLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                    ResourceLocation.fromNamespaceAndPath("perasperaadastra", "chests/" + table)), random.nextLong());
        }
        return true;
    }
}
