package com.perasperaadastra;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/**
 * 循此苦旅 以达天际 / Per Aspera Ad Astra
 * <p>
 * {@code @Mod} 的值必须和 gradle.properties 里的 mod_id、
 * 以及 src/main/templates/META-INF/neoforge.mods.toml 里的 modId 完全一致。
 */
@Mod(PerAsperaAdAstraMod.MODID)
public class PerAsperaAdAstraMod {

    public static final String MODID = "perasperaadastra";
    public static final Logger LOGGER = LogUtils.getLogger();

    // 注册器：分别管理方块、物品、创造模式标签页
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** 物品：星辰碎片 */
    public static final DeferredItem<Item> STAR_SHARD =
            ITEMS.registerSimpleItem("star_shard", new Item.Properties());

    /** 方块：星辰块 */
    public static final DeferredBlock<Block> STAR_BLOCK = BLOCKS.registerSimpleBlock(
            "star_block",
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)  // 地图上的颜色
                    .strength(5.0F, 6.0F)                 // 硬度 / 爆炸抗性
                    .requiresCorrectToolForDrops()        // 需要正确工具才掉落
                    .sound(SoundType.AMETHYST));          // 音效

    /** 方块的物品形态 */
    public static final DeferredItem<BlockItem> STAR_BLOCK_ITEM =
            ITEMS.registerSimpleBlockItem("star_block", STAR_BLOCK);

    /** 自定义创造模式标签页 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.perasperaadastra"))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> STAR_SHARD.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        output.accept(STAR_SHARD.get());
                        output.accept(STAR_BLOCK_ITEM.get());
                    })
                    .build());

    public PerAsperaAdAstraMod(IEventBus modEventBus, ModContainer modContainer) {
        // 注册器必须挂到模组事件总线上，漏了内容就不会出现在游戏里
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);

        // 演示：往原版「材料」标签页里也放一份星辰碎片
        modEventBus.addListener(this::addCreative);

        LOGGER.info("[Per Aspera] 循此苦旅，以达天际。初始化完成");
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(STAR_SHARD);
        }
    }
}
