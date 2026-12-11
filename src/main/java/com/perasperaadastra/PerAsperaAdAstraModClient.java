package com.perasperaadastra;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 只在客户端加载的代码放这里，专用服务端不会碰它。
 */
@Mod(value = PerAsperaAdAstraMod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID, value = Dist.CLIENT)
public class PerAsperaAdAstraModClient {

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        PerAsperaAdAstraMod.LOGGER.info("[Per Aspera] 客户端启动完成");
    }
}
