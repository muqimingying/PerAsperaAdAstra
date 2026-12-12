package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

import java.util.function.Supplier;

/**
 * 小嗵的刷怪蛋，每种毛色一个。
 * <p>
 * 普通的刷怪蛋放出来的小嗵毛色是随机的；这里在放出来之后把毛色改成这颗蛋自己的毛色，
 * 所以白色小嗵刷怪蛋放出来的一定是白色小嗵。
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
        Direction direction = context.getClickedFace();
        BlockPos pos = context.getClickedPos().relative(direction);
        Entity entity = this.getDefaultType().create(level);
        if (entity == null) {
            return InteractionResult.FAIL;
        }
        Vec3 spawnPos = new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        entity.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, direction.toYRot(), 0.0F);
        entity.setYHeadRot(direction.toYRot());
        if (entity instanceof DollEntity doll) {
            doll.yBodyRot = direction.toYRot();
            doll.yHeadRot = doll.yBodyRot;
            // 出生时毛色是随机的，这里改成这颗蛋的毛色
            doll.setDollColor(this.color);
        }
        if (!serverLevel.noCollision(entity)) {
            return InteractionResult.FAIL;
        }
        serverLevel.addFreshEntityWithPassengers(entity);
        level.gameEvent(context.getPlayer(), GameEvent.ENTITY_PLACE, pos);
        stack.consume(1, context.getPlayer());
        return InteractionResult.CONSUME;
    }
}
