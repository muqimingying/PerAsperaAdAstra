package com.perasperaadastra;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * 与 Curios 的桥接层。
 * <p>
 * Curios 是本模组的必需前置（见 neoforge.mods.toml），所以这里可以直接调用 CuriosApi。
 */
public final class CuriosBridge {

    private CuriosBridge() {
    }

    /** 该实体戴着的耳机。没戴、或者耳机不在任何 Curios 槽位里时返回空。 */
    public static net.minecraft.world.item.ItemStack findHeadphones(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(handler -> handler.findFirstCurio(PerAsperaAdAstraMod.HEADPHONES.get()))
                .map(slot -> slot.stack())
                .orElse(net.minecraft.world.item.ItemStack.EMPTY);
    }

    /** 该实体头上（Curios 头饰栏）是否戴着大丑鱼玩偶。 */
    public static boolean isWearingUglyFishDoll(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(handler -> handler.findFirstCurio(
                        PerAsperaAdAstraMod.DOLL_ITEMS.get(DollBlock.UGLY_FISH_COLOR).get()))
                .isPresent();
    }

    /**
     * 把耳机直接放进头饰栏的第一个空位，代替打开 Curios 的界面手动放置。
     * 只能在服务端调用。放不进去（没有头饰栏或没有空位）时返回 false，耳机不会被改动。
     */
    public static boolean equipToHeadSlot(LivingEntity entity, net.minecraft.world.item.ItemStack stack) {
        return CuriosApi.getCuriosInventory(entity)
                .map(handler -> {
                    top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler head =
                            handler.getCurios().get("head");
                    if (head == null) {
                        return false;
                    }
                    top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler stacks = head.getStacks();
                    for (int i = 0; i < stacks.getSlots(); i++) {
                        if (stacks.getStackInSlot(i).isEmpty()) {
                            stacks.setStackInSlot(i, stack.copy());
                            // 和原版穿装备一样：触发 EQUIP 游戏事件（幽匿感测体能听到）并播放装备音效
                            entity.gameEvent(GameEvent.EQUIP);
                            entity.playSound(SoundEvents.ARMOR_EQUIP_GENERIC.value(), 1.0F, 1.0F);
                            return true;
                        }
                    }
                    return false;
                })
                .orElse(false);
    }

    /** 诊断用：这个实体的 Curios 栏位情况，写进日志用来排查界面打不开的问题。 */
    public static String describe(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .map(handler -> {
                    StringBuilder text = new StringBuilder("有 Curios 物品栏");
                    handler.getCurios().forEach((id, slots) -> text.append("，")
                            .append(id).append("×").append(slots.getStacks().getSlots()));
                    return text.toString();
                })
                .orElse("没有 Curios 物品栏");
    }

}
