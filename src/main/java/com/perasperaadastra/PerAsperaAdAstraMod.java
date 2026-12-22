package com.perasperaadastra;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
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
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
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
    /**
     * 本模组自己的音效（小嗵的叫声、唱片机盖子的声音）单独放在一个命名空间里。
     * 音频包（perasperaadastra-extras）里带了一个资源包，它用自己的
     * {@code assets/perasperaadastra/sounds.json} 定义了唱片的声音；同名的文件会整个盖掉本模组
     * 原来的 {@code assets/perasperaadastra/sounds.json}，导致小嗵的音效消失。
     * 换到独立的命名空间后，两边各用各的 sounds.json，互不覆盖。
     */
    public static final String SFX_NAMESPACE = MODID + "_sfx";
    public static final DeferredRegister<SoundEvent> SFX_SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, SFX_NAMESPACE);
    // 注意：JUKEBOX_SONG 是动态注册表（随存档从数据包加载），不能在这里注册，
    // 只能提供 data/<modid>/jukebox_song/<id>.json，物品靠 ResourceKey 引用它。
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MODID);
    /** 记录玩家是否已经领过开局赠送的指南书，避免之后每次登录或死亡重生都重复发放。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> GUIDE_BOOK_GIVEN =
            ATTACHMENT_TYPES.register("guide_book_given",
                    () -> AttachmentType.builder(() -> false)
                            .serialize(Codec.BOOL)
                            .copyOnDeath()
                            .build());
    /** 唱片箱子地物（风袭砂砾丘陵、蘑菇岛、黑森林、大型橡树、末地小岛）。 */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, MODID);
    public static final DeferredHolder<net.minecraft.world.level.levelgen.feature.Feature<?>, com.perasperaadastra.worldgen.DiscChestFeature> DISC_CHEST_FEATURE =
            FEATURES.register("disc_chest", com.perasperaadastra.worldgen.DiscChestFeature::new);
    /** 把唱片加进原版结构箱子的战利品修改器类型。 */
    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>> LOOT_MODIFIER_SERIALIZERS =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);
    public static final DeferredHolder<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>, com.mojang.serialization.MapCodec<com.perasperaadastra.loot.DiscLootModifier>> DISC_CHEST_LOOT_MODIFIER =
            LOOT_MODIFIER_SERIALIZERS.register("disc_chest", () -> com.perasperaadastra.loot.DiscLootModifier.CODEC);
    // ===== 黑胶唱片机 =====
    public static final DeferredBlock<RecordPlayerBlock> RECORD_PLAYER = BLOCKS.register(
            "record_player",
            // noOcclusion：机身只有 14×14、7.5 像素高，不是完整的方块。
            // 不加的话游戏会把它当成整块实体，贴着的地面朝上的那一面被整个省掉不画，
            // 从机身四周的空隙看下去就是透明的。
            () -> new RecordPlayerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> RECORD_PLAYER_ITEM =
            ITEMS.registerSimpleBlockItem("record_player", RECORD_PLAYER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RecordPlayerBlockEntity>> RECORD_PLAYER_BE =
            BLOCK_ENTITIES.register("record_player",
                    () -> BlockEntityType.Builder.of(RecordPlayerBlockEntity::new, RECORD_PLAYER.get()).build(null));

    // ===== 玩偶 =====
    /** 一个可以摆在地上的小摆件，右键点它会叫一声。 */
    public static final DeferredBlock<DollBlock> DOLL = BLOCKS.register(
            "doll",
            () -> new DollBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW)
                    .strength(0.8F)
                    .sound(SoundType.WOOL)
                    // 玩偶只占方块的一小部分，不该遮住底下地面朝上的那一面
                    .noOcclusion()));

    /**
     * 玩偶对应的物品，下标就是方块状态 color 的值：
     * 0 白色（最初的配色，物品名仍是 doll）、1 灰色、2 棕色、3 蓝色、4 粉色的小嗵，5 大丑鱼。
     * 它们放下后是同一个方块，只是样式不同。
     */
    public static final List<DeferredItem<net.minecraft.world.item.BlockItem>> DOLL_ITEMS = new ArrayList<>();

    static {
        String[] colorIds = {"doll", "doll_gray", "doll_brown", "doll_blue", "doll_pink", "doll_ugly_fish"};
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

    // ===== 驮箱骷髅马 =====
    /** 风袭森林里的骷髅马，生下来就驮着一只装了《馬》唱片的箱子。 */
    public static final DeferredHolder<EntityType<?>, EntityType<ChestedSkeletonHorse>> CHESTED_SKELETON_HORSE = ENTITIES.register(
            "chested_skeleton_horse", () -> EntityType.Builder.of(ChestedSkeletonHorse::new, MobCategory.CREATURE)
                    .sized(1.3965F, 1.6F)
                    .eyeHeight(1.52F)
                    .clientTrackingRange(10)
                    .fireImmune()
                    .build("chested_skeleton_horse"));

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

    /**
     * 驮箱骷髅马的刷怪蛋。蛋壳是骨白色，斑点是深灰；
     * 放出来的是原版那套驮箱马逻辑（身上带箱子，箱子里是《馬》）。
     */
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> HORSE_SPAWN_EGG =
            ITEMS.register("chested_skeleton_horse_spawn_egg",
                    () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(
                            CHESTED_SKELETON_HORSE, 0xE8E6DF, 0x4A4A46, new Item.Properties()));

    // ===== 丑鱼 =====
    /**
     * 丑鱼：一张画着白鱼的纸片，平时和普通的鱼一样在海里、河里游。
     * 每隔 33 秒浮到水面上方 2 格洒一次水；玩家在它身边待满 7 秒它会飘到玩家头上洒水。宽 1 格、高半格。
     */
    public static final DeferredHolder<EntityType<?>, EntityType<UglyFish>> UGLY_FISH = ENTITIES.register("ugly_fish",
            () -> EntityType.Builder.of(UglyFish::new, MobCategory.WATER_CREATURE)
                    .sized(1.0F, 0.5F)
                    .clientTrackingRange(8)
                    .build("ugly_fish"));

    /** 丑鱼的刷怪蛋。蛋壳是浅蓝色，斑点是深蓝色，像画着鱼的水面。 */
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> UGLY_FISH_SPAWN_EGG =
            ITEMS.register("ugly_fish_spawn_egg",
                    () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(
                            UGLY_FISH, 0xDCEFF7, 0x1E3A5F, new Item.Properties()));

    /** 丑鱼桶：对着水右键放出丑鱼，拿着水桶右键丑鱼可以把它装进桶里。 */
    public static final DeferredItem<net.minecraft.world.item.MobBucketItem> UGLY_FISH_BUCKET =
            ITEMS.register("ugly_fish_bucket",
                    () -> new net.minecraft.world.item.MobBucketItem(UGLY_FISH.get(),
                            net.minecraft.world.level.material.Fluids.WATER,
                            net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH,
                            new Item.Properties().stacksTo(1)));

    /** 小嗵受伤的声音。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_HURT = SFX_SOUND_EVENTS.register("doll_hurt",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SFX_NAMESPACE, "doll_hurt")));
    /** 小嗵平时的叫声。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_AMBIENT = SFX_SOUND_EVENTS.register("doll_ambient",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SFX_NAMESPACE, "doll_ambient")));
    /** 小嗵死亡的声音。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_DEATH = SFX_SOUND_EVENTS.register("doll_death",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SFX_NAMESPACE, "doll_death")));

    /**
     * 唱片机防尘盖打开/合上的声音。音效文件用的是原版箱子的那一组，
     * 但事件是自己的，所以字幕显示"唱片机：打开防尘盖"，而不是"箱子：开启"。
     */
    public static final DeferredHolder<SoundEvent, SoundEvent> RECORD_PLAYER_LID_OPEN =
            SFX_SOUND_EVENTS.register("record_player_lid_open",
                    () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SFX_NAMESPACE, "record_player_lid_open")));
    public static final DeferredHolder<SoundEvent, SoundEvent> RECORD_PLAYER_LID_CLOSE =
            SFX_SOUND_EVENTS.register("record_player_lid_close",
                    () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SFX_NAMESPACE, "record_player_lid_close")));

    // ===== 汉堡 =====
    /** 吃了恢复 4.5 格饱食度（9 点），也是驯服小嗵用的食物。 */
    public static final DeferredItem<Item> BURGER = ITEMS.register("burger",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(9).saturationModifier(0.6F).build())));

    // ===== 耳机 =====
    /** 戴上后，唱片的单声道音轨会被替换成立体声版本（见 HeadphoneSoundHandler）。 */
    public static final DeferredItem<HeadphonesItem> HEADPHONES = ITEMS.register("headphones",
            () -> new HeadphonesItem(new Item.Properties().stacksTo(1)));

    // ===== 指南书 =====
    /**
     * 指南书。书的内容全由 Patchouli 读取（data/perasperaadastra/patchouli_books/guide），
     * book.json 里用 custom_book_item 指向这个物品；右键时由 GuideBookItem 调用 Patchouli 的接口打开书页。
     */
    public static final DeferredItem<GuideBookItem> GUIDE_BOOK = ITEMS.register("guide_book", () -> new GuideBookItem(new Item.Properties().stacksTo(1)));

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

    /**
     * 创造栏里唱片的排列顺序：封面相同的排在一起，组内按唱片编号。
     * 分组依据是封面图片的内容（{@code tools/gen-paintings.py} 用同一套分组合并画作），
     * 其中 disc_07 的封面和 Live 场次那组不同，但按内容归进同一组。
     */
    private static final int[] TAB_ORDER = {
            1,
            2, 4, 6, 18, 27, 32, 33, 34,
            3, 5, 7, 12, 15, 19, 21, 22, 24, 26, 28, 29, 31, 36,
            8, 9, 10, 11, 13, 14, 16, 17, 20,
            23, 25,
            30, 35, 37, 38, 39,
            40, 41};

    /** 创造模式标签页 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + MODID))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> TAB_ICON.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(GUIDE_BOOK.get());
                        // 按封面分组排：同一张专辑封面的几首歌挨在一起，创造栏里不会东一张西一张
                        for (int disc : TAB_ORDER) {
                            output.accept(DISC_ITEMS.get(disc - 1).get());
                        }
                        output.accept(RECORD_PLAYER_ITEM.get());
                        output.accept(HEADPHONES.get());
                        output.accept(BURGER.get());
                        for (DeferredItem<DollSpawnEggItem> egg : DOLL_SPAWN_EGGS) {
                            output.accept(egg.get());
                        }
                        output.accept(HORSE_SPAWN_EGG.get());
                        output.accept(UGLY_FISH_SPAWN_EGG.get());
                        output.accept(UGLY_FISH_BUCKET.get());
                        for (DeferredItem<net.minecraft.world.item.BlockItem> doll : DOLL_ITEMS) {
                            output.accept(doll.get());
                        }
                    })
                    .build());

    public PerAsperaAdAstraMod(IEventBus modEventBus, ModContainer modContainer) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        SOUND_EVENTS.register(modEventBus);
        SFX_SOUND_EVENTS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        ENTITIES.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        FEATURES.register(modEventBus);
        LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
        ATTACHMENT_TYPES.register(modEventBus);
        // 大丑鱼玩偶戴在头上时，服务端用它通知客户端开始播放"升起洒水"的动画
        modEventBus.addListener(PerAsperaAdAstraMod::onRegisterPayloads);

        LOGGER.info("[Per Aspera] 循此苦旅，以达天际。{} 张唱片已就绪", Disc.ALL.size());
    }

    private static void onRegisterPayloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(UglyFishDollSprayPayload.TYPE, UglyFishDollSprayPayload.STREAM_CODEC,
                UglyFishDollSprayPayload::handle);
    }
}
