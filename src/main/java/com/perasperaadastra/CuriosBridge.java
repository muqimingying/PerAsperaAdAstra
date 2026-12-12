package com.perasperaadastra;

import net.minecraft.world.entity.LivingEntity;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * 与 Curios 的桥接层。
 * <p>
 * 这个类只在 {@code ModList.isLoaded("curios")} 为真时才会被加载，
 * 否则 JVM 不会触碰 CuriosApi，不会出现 NoClassDefFoundError。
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

    /** 该实体是否把耳机戴在任意 Curios 槽位里。 */
    public static boolean isWearingHeadphones(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(handler -> handler.findFirstCurio(PerAsperaAdAstraMod.HEADPHONES.get()))
                .isPresent();
    }
}
