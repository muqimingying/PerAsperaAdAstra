package com.example.mymod;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 只在客户端加载的代码放这里，专用服务端不会碰它。
 */
@Mod(value = MyMod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = MyMod.MODID, value = Dist.CLIENT)
public class MyModClient {

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        MyMod.LOGGER.info("[MyMod] 客户端启动完成");
    }
}
