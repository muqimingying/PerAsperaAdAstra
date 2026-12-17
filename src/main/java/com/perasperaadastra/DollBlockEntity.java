package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 玩偶的方块实体。玩偶本身不存任何数据，这里只用来让模型每帧动态绘制（见客户端 {@code DollRenderer}）。
 */
public class DollBlockEntity extends BlockEntity {

    public DollBlockEntity(BlockPos pos, BlockState state) {
        super(PerAsperaAdAstraMod.DOLL_BE.get(), pos, state);
    }
}