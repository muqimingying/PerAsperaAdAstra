package com.perasperaadastra.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

import java.util.List;
import java.util.Optional;

/**
 * 把唱片加进原版结构的箱子里。写法见
 * data/perasperaadastra/loot_modifiers/*.json：
 * <pre>
 * {
 *   "type": "perasperaadastra:disc_chest",
 *   "conditions": [ { "condition": "neoforge:loot_table_id", "loot_table_id": "minecraft:chests/simple_dungeon" } ],
 *   "chance": 0.4,                       // 每只箱子命中的概率，不写就是 100%
 *   "tables": ["anonymous_discs"],       // 命中后从哪张战利品表取东西；写多张时等概率抽一张
 *   "structures": ["minecraft:village_plains"],   // 可选：这只箱子属于哪个结构
 *   "structure_chance": 0.5,             // 可选：整个结构先掷一次，决定它出不出唱片、出哪张
 *   "unique": true,                      // 可选：整个结构最多出一张
 *   "pieces": ["ship"]                   // 可选：只认结构里的这几个模板片段（模板名，如末地城的 ship）
 * }
 * </pre>
 * tables 里写的是本模组 data/perasperaadastra/loot_table/chests/ 下的文件名。
 */
public class DiscLootModifier extends LootModifier {

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("PerAspera/Loot");

    public static final MapCodec<DiscLootModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance)
            .and(instance.group(
                    Codec.FLOAT.optionalFieldOf("chance", 1.0F).forGetter(m -> m.chance),
                    Codec.STRING.listOf().fieldOf("tables").forGetter(m -> m.tables),
                    Codec.BOOL.optionalFieldOf("unique", false).forGetter(m -> m.unique),
                    Codec.STRING.listOf().optionalFieldOf("structures", List.of()).forGetter(m -> m.structures),
                    Codec.STRING.listOf().optionalFieldOf("pieces", List.of()).forGetter(m -> m.pieces),
                    Codec.FLOAT.optionalFieldOf("structure_chance").forGetter(m -> m.structureChance)))
            .apply(instance, DiscLootModifier::new));

    private final float chance;
    private final List<String> tables;
    private final boolean unique;
    private final List<String> structures;
    private final List<String> pieces;
    private final Optional<Float> structureChance;

    public DiscLootModifier(LootItemCondition[] conditions, float chance, List<String> tables, boolean unique,
                            List<String> structures, List<String> pieces, Optional<Float> structureChance) {
        super(conditions);
        this.chance = chance;
        this.tables = tables;
        this.unique = unique;
        this.structures = structures;
        this.pieces = pieces;
        this.structureChance = structureChance;
    }

    @SuppressWarnings("deprecation")
    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (this.tables.isEmpty() || this.chance <= 0.0F) {
            return generatedLoot;
        }
        ServerLevel level = context.getLevel();
        Vec3 origin = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        if (origin == null) {
            return generatedLoot;
        }
        BlockPos pos = BlockPos.containing(origin);
        // 可选：只认结构里的某几个模板片段（比如末地城只认"ship"那一段）
        if (!this.pieces.isEmpty()) {
            boolean inPiece = false;
            for (String id : this.structures) {
                String name = LootKeys.templateName(LootKeys.pieceAt(level, pos, id));
                if (name != null && this.pieces.contains(name)) {
                    inPiece = true;
                    break;
                }
            }
            if (!inPiece) {
                return generatedLoot;
            }
        }
        DiscLootData data = DiscLootData.get(level);
        String structureKey = this.structureKey(level, pos);

        // 先看这个结构整体的结果（丛林神庙用：一座神庙先决定出不出、出哪一张）
        String table;
        // 键里只用逗号连接表名，不带上 List.toString() 的方括号和空格，存档里的记录更短
        String pickKey = structureKey + "|pick|" + String.join(",", this.tables);
        if (this.structureChance.isPresent()) {
            int choice = data.value(pickKey);
            if (choice == DiscLootData.UNSET) {
                choice = context.getRandom().nextFloat() < this.structureChance.get()
                        ? context.getRandom().nextInt(this.tables.size()) : DiscLootData.NONE;
                data.put(pickKey, choice);
            }
            if (choice == DiscLootData.NONE) {
                return generatedLoot;
            }
            table = this.tables.get(choice);
        } else {
            table = this.tables.get(context.getRandom().nextInt(this.tables.size()));
        }

        // 再按每只箱子的概率掷骰
        if (context.getRandom().nextFloat() >= this.chance) {
            return generatedLoot;
        }

        // 一个结构只能出一张：先到先得，后来打开的箱子什么都拿不到。
        // 键用的是整张 tables 列表而不是这一次抽到的那张：tables 写了多张时（例如林地府邸的佐子/阿姐鼓），
        // 不同箱子抽到不同的歌也必须共用同一个名额；而末地城的两张唱片是两个不同的修改器（tables 不同），名额互不影响。
        if (this.unique && !data.claim(structureKey + "|unique|" + String.join(",", this.tables))) {
            return generatedLoot;
        }

        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath("perasperaadastra", "chests/" + table));
        context.getResolver().get(Registries.LOOT_TABLE, key).ifPresent(holder ->
                holder.value().getRandomItemsRaw(context, LootTable.createStackSplitter(level, generatedLoot::add)));
        // 排查用：debug.log 里能看到是哪张原版表触发了注入、注入了哪张唱片
        LOGGER.debug("[Per Aspera] 唱片注入 {} -> {} @ {}", context.getQueriedLootTableId(), table, pos.toShortString());
        return generatedLoot;
    }

    /**
     * 给这只箱子所属的结构取一个稳定的名字："结构id:包围盒左下角坐标"。
     * 查不到结构时退回到"同一层 8 格内箱子簇的左下角那只箱子"的坐标（见 {@link LootKeys#structureKey}），
     * 这样沙漠神殿这种四只箱子挤在一个房间的结构，即使结构定位失效也仍然整座只出一张。
     */
    private String structureKey(ServerLevel level, BlockPos pos) {
        if (this.structures.isEmpty()) {
            return "pos:" + pos.asLong();
        }
        return LootKeys.structureKey(level, pos, this.structures, 8);
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
