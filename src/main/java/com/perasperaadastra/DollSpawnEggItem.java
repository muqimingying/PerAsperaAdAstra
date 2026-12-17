package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 小嗵的刷怪蛋，每种毛色一个。
 * <p>
 * 普通的刷怪蛋放出来的小嗵毛色是随机的；这里在放出来之后把毛色改成这颗蛋自己的毛色，
 * 所以白色小嗵刷怪蛋放出来的一定是白色小嗵。
 * <p>
 * 生成走原版 {@link net.minecraft.world.item.SpawnEggItem} 那一套 {@link EntityType#spawn}
 * （会正常调用 finalizeSpawn、触发 NeoForge 的出生事件、处理自定义名称 / ENTITY_DATA 组件、
 * 对刷怪笼使用、判断点到的方块能不能直接生成等），只是生成成功之后再改一下毛色。
 */
public class DollSpawnEggItem extends DeferredSpawnEggItem {

    private final int color;

    public DollSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor,
                            int highlightColor, int color, Item.Properties properties) {
        super(type, backgroundColor, highlightColor, properties);
        this.color = color;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = context.getItemInHand();
        BlockPos clickedPos = context.getClickedPos();
        Direction direction = context.getClickedFace();
        BlockState clickedState = level.getBlockState(clickedPos);

        // 和原版刷怪蛋一样：对着刷怪笼用，是把刷怪笼改成刷这个生物
        if (level.getBlockEntity(clickedPos) instanceof SpawnerBlockEntity spawner) {
            spawner.setEntityId(this.getType(stack), level.getRandom());
            level.sendBlockUpdated(clickedPos, clickedState, clickedState, 3);
            level.gameEvent(context.getPlayer(), GameEvent.BLOCK_CHANGE, clickedPos);
            stack.shrink(1);
            return InteractionResult.CONSUME;
        }

        // 点到的方块没有碰撞形状（草、雪层之类）就生成在它自己这一格，否则生成在相邻的一格
        BlockPos spawnPos = clickedState.getCollisionShape(level, clickedPos).isEmpty()
                ? clickedPos : clickedPos.relative(direction);
        boolean offsetY = !Objects.equals(clickedPos, spawnPos) && direction == Direction.UP;
        Entity entity = this.getType(stack).spawn(serverLevel, stack, context.getPlayer(), spawnPos,
                MobSpawnType.SPAWN_EGG, true, offsetY);
        if (entity == null) {
            return InteractionResult.FAIL;
        }
        if (entity instanceof DollEntity doll) {
            // 出生时 finalizeSpawn 给的是随机毛色，这里改成这颗蛋的毛色
            doll.setDollColor(this.color);
        }
        stack.shrink(1);
        level.gameEvent(context.getPlayer(), GameEvent.ENTITY_PLACE, clickedPos);
        return InteractionResult.CONSUME;
    }
}
