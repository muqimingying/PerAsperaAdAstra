package com.perasperaadastra;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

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

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    // 注意：JUKEBOX_SONG 是动态注册表（随存档从数据包加载），不能在这里注册，
    // 只能提供 data/<modid>/jukebox_song/<id>.json，物品靠 ResourceKey 引用它。
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    /**
     * 用 41 张唱片封面做成的画，每张都是 2×2 个方块大（一般房间只有 3 格高，4×4 的画放不下）。
     * 每张画同时有一个单独的物品，见 {@link #PAINTING_ITEMS}，创造模式标签页里可以直接拿。
     * <p>
     * 注意：画的图案（PaintingVariant）和唱片歌曲一样是"数据包注册表"里的东西，不能在代码里注册，
     * 只能提供数据文件 data/perasperaadastra/painting_variant/&lt;唱片id&gt;.json，
     * 图案文件放在 assets/perasperaadastra/textures/painting/&lt;唱片id&gt;.png。
     */

    // ===== 黑胶唱片机 =====
    public static final DeferredBlock<RecordPlayerBlock> RECORD_PLAYER = BLOCKS.register(
            "record_player",
            () -> new RecordPlayerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> RECORD_PLAYER_ITEM =
            ITEMS.registerSimpleBlockItem("record_player", RECORD_PLAYER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RecordPlayerBlockEntity>> RECORD_PLAYER_BE =
            BLOCK_ENTITIES.register("record_player",
                    () -> BlockEntityType.Builder.of(RecordPlayerBlockEntity::new, RECORD_PLAYER.get()).build(null));

    // ===== 玩偶 =====
    /** 一个可以摆在地上的小摆件，右键点它会跳一下。 */
    public static final DeferredBlock<DollBlock> DOLL = BLOCKS.register(
            "doll",
            () -> new DollBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW)
                    .strength(0.8F)
                    .sound(SoundType.WOOL)));

    /**
     * 小嗵的五种毛色对应的物品，下标就是方块状态 color 的值，也是贴图的下标：
     * 0 白色（最初的配色，物品名仍是 doll）、1 灰色、2 棕色、3 蓝色、4 粉色。
     * 它们放下后是同一个方块，只是颜色不同。
     */
    public static final List<DeferredItem<net.minecraft.world.item.BlockItem>> DOLL_ITEMS = new ArrayList<>();

    static {
        String[] colorIds = {"doll", "doll_gray", "doll_brown", "doll_blue", "doll_pink"};
        for (int color = 0; color < colorIds.length; color++) {
            int finalColor = color;
            DOLL_ITEMS.add(ITEMS.register(colorIds[color], () -> new net.minecraft.world.item.BlockItem(DOLL.get(),
                    new Item.Properties()) {
                // 五种毛色放下后是同一个方块，方块物品默认借用方块自己的名字（"白色小嗵玩偶"），
                // 所以这里改成各用自己的翻译键：block.perasperaadastra.doll_gray 等。
                @Override
                public String getDescriptionId() {
                    return "block." + MODID + "." + colorIds[finalColor];
                }

                // 放下去时带上自己的颜色
                @Override
                protected net.minecraft.world.level.block.state.BlockState getPlacementState(
                        net.minecraft.world.item.context.BlockPlaceContext context) {
                    net.minecraft.world.level.block.state.BlockState state = super.getPlacementState(context);
                    return state == null ? null : state.setValue(DollBlock.COLOR, finalColor);
                }
            }));
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DollBlockEntity>> DOLL_BE =
            BLOCK_ENTITIES.register("doll",
                    () -> BlockEntityType.Builder.of(DollBlockEntity::new, DOLL.get()).build(null));

    // ===== 小嗵实体 =====
    /** 在森林里偶尔出现的小嗵。高约 0.6 格，不会挡路。 */
    public static final DeferredHolder<EntityType<?>, EntityType<DollEntity>> DOLL_ENTITY = ENTITIES.register("doll",
            () -> EntityType.Builder.of(DollEntity::new, MobCategory.CREATURE)
                    .sized(0.5F, 0.62F)
                    .clientTrackingRange(8)
                    .build("doll"));

    /**
     * 小嗵的刷怪蛋：五种毛色各有一颗，下标与 DOLL_ITEMS 的毛色一致，放出来的小嗵就是这颗蛋的毛色。
     * 蛋壳的颜色是毛色，上面的斑点是奶油色（和小嗵的手脚一样）。第一颗沿用原来的编号 doll_spawn_egg。
     */
    public static final List<DeferredItem<DollSpawnEggItem>> DOLL_SPAWN_EGGS = new ArrayList<>();

    static {
        String[] eggIds = {"doll_spawn_egg", "doll_gray_spawn_egg", "doll_brown_spawn_egg", "doll_blue_spawn_egg", "doll_pink_spawn_egg"};
        int[] shellColors = {0xF4F2EE, 0x9896A5, 0x7E663E, 0x7692BA, 0xDBB8C7};
        for (int color = 0; color < eggIds.length; color++) {
            int eggColor = color;
            int shellColor = shellColors[color];
            DOLL_SPAWN_EGGS.add(ITEMS.register(eggIds[color], () -> new DollSpawnEggItem(
                    DOLL_ENTITY, shellColor, 0xF3D9A4, eggColor, new Item.Properties())));
        }
    }

    /** 小嗵受伤的声音。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_HURT = SOUND_EVENTS.register("doll_hurt",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "doll_hurt")));
    /** 小嗵平时的叫声。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_AMBIENT = SOUND_EVENTS.register("doll_ambient",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "doll_ambient")));
    /** 小嗵死亡的声音。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_DEATH = SOUND_EVENTS.register("doll_death",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "doll_death")));

    // ===== 汉堡 =====
    /** 吃了恢复 4.5 格饱食度（9 点），也是驯服小嗵用的食物。 */
    public static final DeferredItem<Item> BURGER = ITEMS.register("burger",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(9).saturationModifier(0.6F).build())));

    // ===== 耳机 =====
    /** 戴上后，唱片的单声道音轨会被替换成立体声版本（见 HeadphoneSoundHandler）。 */
    public static final DeferredItem<HeadphonesItem> HEADPHONES = ITEMS.register("headphones",
            () -> new HeadphonesItem(new Item.Properties().stacksTo(1)));

    // ===== 标签页图标 =====
    /** 只用来当创造模式标签页图标的物品：贴图就是模组的圆形图标。它不在任何标签页里，正常拿不到。 */
    public static final DeferredItem<Item> TAB_ICON = ITEMS.register("tab_icon", () -> new Item(new Item.Properties()));

    // ===== 41 张唱片 =====
    /** 下标与 {@link Disc#ALL()} 一一对应：声音事件、歌曲定义、物品。 */
    public static final List<DeferredHolder<SoundEvent, SoundEvent>> DISC_SOUNDS = new ArrayList<>();
    public static final List<DeferredItem<Item>> DISC_ITEMS = new ArrayList<>();

    static {
        for (int i = 0; i < Disc.ALL.size(); i++) {
            Disc disc = Disc.ALL.get(i);
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(MODID, disc.id());

            DeferredHolder<SoundEvent, SoundEvent> sound = SOUND_EVENTS.register(disc.id(),
                    () -> SoundEvent.createVariableRangeEvent(location));
            DISC_SOUNDS.add(sound);

            // 同一首歌的双声道版本：文件在 sounds.json 里已经登记，但声音事件必须在游戏里注册过才能播放。
            // 只有戴着耳机时才会切到这条音轨（见 HeadphoneSoundHandler）。
            SOUND_EVENTS.register(disc.id() + "_stereo", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(MODID, disc.id() + "_stereo")));

            DISC_ITEMS.add(ITEMS.register(disc.id(),
                    () -> new DiscItem(disc, new Item.Properties().stacksTo(1)
                            .jukeboxPlayable(ResourceKey.create(Registries.JUKEBOX_SONG, location)))));
        }
    }

    /** 创造模式标签页 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + MODID))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> TAB_ICON.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        for (DeferredItem<Item> item : DISC_ITEMS) {
                            output.accept(item.get());
                        }
                        output.accept(RECORD_PLAYER_ITEM.get());
                        output.accept(HEADPHONES.get());
                        output.accept(BURGER.get());
                        for (DeferredItem<DollSpawnEggItem> egg : DOLL_SPAWN_EGGS) {
                            output.accept(egg.get());
                        }
                        for (DeferredItem<net.minecraft.world.item.BlockItem> doll : DOLL_ITEMS) {
                            output.accept(doll.get());
                        }
                    })
                    .build());

    public PerAsperaAdAstraMod(IEventBus modEventBus, ModContainer modContainer) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        SOUND_EVENTS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        ENTITIES.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);

        LOGGER.info("[Per Aspera] 循此苦旅，以达天际。{} 张唱片已就绪", Disc.ALL.size());
    }
}
