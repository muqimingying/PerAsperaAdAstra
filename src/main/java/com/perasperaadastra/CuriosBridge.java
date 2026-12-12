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

    /** 该实体是否把耳机戴在任意 Curios 槽位里。 */
    public static boolean isWearingHeadphones(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(handler -> handler.findFirstCurio(PerAsperaAdAstraMod.HEADPHONES.get()))
                .isPresent();
    }
}
