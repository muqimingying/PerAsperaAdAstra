package com.perasperaadastra.paint;

import java.util.ArrayList;
import java.util.List;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/**
 * 循此苦旅 以达天际 · 封面画（可选附属）。
 * <p>
 * 这里只放 41 幅用唱片封面做成的画：物品、画的数据、贴图、名字。
 * 主模组 {@code perasperaadastra} 不依赖它，装不装都不影响唱片、唱片机这些内容。
 * <p>
 * 画的图案 id 仍然用 {@code perasperaadastra:disc_NN}（和之前版本一致），
 * 这样已经放在墙上的画不会因为拆出附属包而失效。
 */
@Mod(PaintingsMod.MODID)
public class PaintingsMod {

    public static final String MODID = "perasperaadastra_paint";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** 画贴图所在的命名空间（asset_id 与之一致）。 */
    public static final String ART_NAMESPACE = "perasperaadastra";

    private static final int COUNT = 41;

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final List<DeferredItem<Item>> PAINTING_ITEMS = new ArrayList<>();

    static {
        for (int i = 1; i <= COUNT; i++) {
            String disc = String.format("disc_%02d", i);
            PAINTING_ITEMS.add(ITEMS.register("cover_painting_" + disc,
                    () -> new CoverPaintingItem(ResourceLocation.fromNamespaceAndPath(ART_NAMESPACE, disc),
                            new Item.Properties().stacksTo(16))));
        }
    }

    /** 创造模式标签页：41 幅画都在这里。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + MODID))
                    .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                    .icon(() -> new ItemStack(Items.PAINTING))
                    .displayItems((parameters, output) -> {
                        for (DeferredItem<Item> painting : PAINTING_ITEMS) {
                            output.accept(painting.get());
                        }
                    })
                    .build());

    public PaintingsMod(IEventBus modEventBus, ModContainer modContainer) {
        ITEMS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        LOGGER.info("[Per Aspera] 封面画已就绪：{} 幅", COUNT);
    }
}
