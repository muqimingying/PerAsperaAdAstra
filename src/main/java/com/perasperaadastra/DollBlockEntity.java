package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 玩偶的方块实体。玩偶本身不存任何数据，这里只用来触发模型的动态绘制，
 * 以及记下"最近一次被点了一下"的时刻，供客户端播放跳动动画。
 */
public class DollBlockEntity extends BlockEntity {

    /** 客户端动画：上一次起跳时的游戏刻；-1 表示还没跳过。 */
    private long clientHopAt = -1L;

    public DollBlockEntity(BlockPos pos, BlockState state) {
        super(PerAsperaAdAstraMod.DOLL_BE.get(), pos, state);
    }

    public void startHop(long gameTime) {
        this.clientHopAt = gameTime;
    }

    public long clientHopAt() {
        return this.clientHopAt;
    }
}
