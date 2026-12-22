package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 小嗵的刷怪蛋，每种毛色一个。
 * <p>
 * 普通的刷怪蛋放出来的小嗵毛色是随机的；这里在生成过程中（还没放进世界之前）就把毛色
 * 改成这颗蛋自己的毛色，所以白色小嗵刷怪蛋放出来的一定是白色小嗵。
 * <p>
 * 毛色必须赶在放进世界之前改好：实体一放进世界，服务端就把它的数据发给附近的客户端了。
 * 之前是放进世界之后才改，客户端会先按出生时随机的毛色（多半是白色）画出来，过一会儿才变色。
 * <p>
 * 生成走原版 {@link net.minecraft.world.item.SpawnEggItem} 那一套流程：用
 * {@link EntityType#create} 生成实体（会正常调用 finalizeSpawn、处理自定义名称 / ENTITY_DATA 组件、
 * 判断点到的方块能不能直接生成等），在这之后、放进世界之前改好毛色，再用
 * {@link ServerLevel#addFreshEntityWithPassengers} 放进世界；对刷怪笼使用照旧。
 */
public class DollSpawnEggItem extends DeferredSpawnEggItem {

    private final int color;

    public DollSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor,
                            int highlightColor, int color, Item.Properties properties) {
        super(type, backgroundColor, highlightColor, properties);
        this.color = color;
    }

    /**
     * 生成一只这颗蛋对应毛色的小嗵，但还不放进世界。
     * 位置、朝向、finalizeSpawn、自定义名称、ENTITY_DATA 组件和普通刷怪蛋完全一样，
     * 只是在交给世界之前把毛色定下来。
     */
    @Nullable
    private <T extends Entity> Entity createDollTyped(EntityType<T> type, ServerLevel level, ItemStack stack,
                                                      @Nullable Player player, BlockPos pos, boolean offsetY) {
        Consumer<T> colorSetter = entity -> {
            if (entity instanceof DollEntity doll) {
                // 出生时 finalizeSpawn 给的是随机毛色，这里改成这颗蛋的毛色
                doll.setDollColor(this.color);
            }
        };
        Consumer<T> config = EntityType.appendDefaultStackConfig(colorSetter, level, stack, player);
        return type.create(level, config, pos, MobSpawnType.SPAWN_EGG, true, offsetY);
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
        Player player = context.getPlayer();
        if (player != null && !level.mayInteract(player, clickedPos)) {
            return InteractionResult.FAIL;
        }

        // 和原版刷怪蛋一样：对着刷怪笼用，是把刷怪笼改成刷这个生物
        if (level.getBlockEntity(clickedPos) instanceof SpawnerBlockEntity spawner) {
            spawner.setEntityId(this.getType(stack), level.getRandom());
            level.sendBlockUpdated(clickedPos, clickedState, clickedState, 3);
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, clickedPos);
            stack.consume(1, player);
            return InteractionResult.CONSUME;
        }

        // 点到的方块没有碰撞形状（草、雪层之类）就生成在它自己这一格，否则生成在相邻的一格
        BlockPos spawnPos = clickedState.getCollisionShape(level, clickedPos).isEmpty()
                ? clickedPos : clickedPos.relative(direction);
        boolean offsetY = !Objects.equals(clickedPos, spawnPos) && direction == Direction.UP;
        if (player != null && !player.mayUseItemAt(spawnPos, direction, stack)) {
            return InteractionResult.FAIL;
        }
        Entity entity = this.createDollTyped(this.getType(stack), serverLevel, stack, player, spawnPos, offsetY);
        if (entity == null) {
            return InteractionResult.FAIL;
        }
        serverLevel.addFreshEntityWithPassengers(entity);
        stack.consume(1, player);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, clickedPos);
        return InteractionResult.CONSUME;
    }

    /** 对着水用：和原版刷怪蛋一样直接在水里生成，放出来的同样是这颗蛋的毛色。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof LiquidBlock)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return InteractionResultHolder.fail(stack);
        }
        Entity entity = this.createDollTyped(this.getType(stack), serverLevel, stack, player, pos, false);
        if (entity == null) {
            return InteractionResultHolder.fail(stack);
        }
        serverLevel.addFreshEntityWithPassengers(entity);
        stack.consume(1, player);
        player.awardStat(Stats.ITEM_USED.get(this));
        level.gameEvent(player, GameEvent.ENTITY_PLACE, entity.position());
        return InteractionResultHolder.consume(stack);
    }
}