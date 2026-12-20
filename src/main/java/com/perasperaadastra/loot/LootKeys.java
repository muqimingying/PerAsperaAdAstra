package com.perasperaadastra.loot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;

import java.util.List;

/**
 * 给“一只箱子属于哪座结构”取稳定名字的工具。
 */
final class LootKeys {

    private LootKeys() {
    }

    /**
     * 优先用结构包围盒："结构id:minX,minY,minZ"。
     * 查不到结构时退回到“同一高度、半径 radius 内所有箱子中 x 最小（再 z 最小）那只”的坐标——
     * 沙漠神殿的四只箱子都在同一个 9×9 的房间里，这样即使结构定位失效，四只箱子也会得到同一个名字。
     */
    static String structureKey(ServerLevel level, BlockPos pos, List<String> structures, int clusterRadius) {
        HolderGetter<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (String id : structures) {
            Structure structure = registry.get(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(id)))
                    .map(Holder::value).orElse(null);
            if (structure == null) {
                continue;
            }
            StructureStart start = level.structureManager().getStructureWithPieceAt(pos, structure);
            if (start != null && start.isValid()) {
                var box = start.getBoundingBox();
                return id + ":" + box.minX() + "," + box.minY() + "," + box.minZ();
            }
        }
        BlockPos anchor = clusterAnchor(level, pos, clusterRadius);
        return anchor != null ? "chests:" + anchor.asLong() : "pos:" + pos.asLong();
    }

    /** 包含 pos 的那个结构片段；找不到返回 null */
    static StructurePiece pieceAt(ServerLevel level, BlockPos pos, String structureId) {
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .get(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(structureId)))
                .map(Holder::value).orElse(null);
        if (structure == null) {
            return null;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, structure);
        if (start == null || !start.isValid()) {
            return null;
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece.getBoundingBox().isInside(pos)) {
                return piece;
            }
        }
        return null;
    }

    /** 模板结构片段的模板名（原版是 protected 字段，由 META-INF/accesstransformer.cfg 开放成公开）。 */
    static String templateName(StructurePiece piece) {
        if (!(piece instanceof TemplateStructurePiece templatePiece)) {
            return null;
        }
        return templatePiece.templateName;
    }

    private static BlockPos clusterAnchor(ServerLevel level, BlockPos pos, int radius) {
        if (!(level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
            return null;
        }
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-radius, 0, -radius), pos.offset(radius, 0, radius))) {
            if (!(level.getBlockState(p).getBlock() instanceof ChestBlock)) {
                continue;
            }
            // 自己也要参与比较：如果当前箱子恰好是这一簇里坐标最小的那只，跳过自己的话会选到第二小的，
            // 同一个房间的不同箱子就会算出不同的键，unique 规则失效
            int x = p.getX();
            int z = p.getZ();
            if (best == null || x < best.getX() || (x == best.getX() && z < best.getZ())) {
                best = new BlockPos(x, p.getY(), z);
            }
        }
        return best != null ? best : pos;
    }
}
