package com.perasperaadastra.loot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

/**
 * 林地府邸里“直接摆好”的空箱子。
 * <p>
 * 原版府邸模板里的箱子分两种：
 * <ul>
 *   <li>带数据标记的，生成时挂上 {@code minecraft:chests/woodland_mansion} 战利品表——
 *       这些由 {@code loot_modifiers/mansion_zuozi_ajiegu.json} 负责，每只箱子 20% 出一张唱片；</li>
 *   <li>模板里直接放好的 chest 方块（例如 1x2_a9 的箱子大厅、2x2_a2 等房间），不挂任何战利品表，
 *       走不了全局战利品修改器，由这里负责。</li>
 * </ul>
 * 这里：玩家第一次打开府邸里的这类空箱子时，每只箱子 20% 放进一张唱片，
 * 佐子（40）与阿姐鼓（41）各占一半。每只箱子只掷一次，没掷中的以后再开也不会再出。
 */
@EventBusSubscriber(modid = "perasperaadastra")
public class MansionChestRoom {

    private static final String MANSION = "minecraft:woodland_mansion";
    /** 每只箱子出唱片的概率 */
    private static final float CHANCE = 0.2F;
    private static final int[] DISCS = {40, 41};
    /**
     * 和 {@code loot_modifiers/mansion_zuozi_ajiegu.json} 的 {@code tables} 一一对应。
     * 两处用同一个名额键（结构键 + "|unique|" + 用逗号连起来的 tables），
     * 这样"带战利品表的箱子"和"模板里直接摆好的空箱子"整座府邸加起来最多只出一张。
     */
    private static final String UNIQUE_TABLES = "disc_40,disc_41";

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        // 只认主手那一次右键，避免同一只箱子被连续掷两次
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide) {
            return;
        }
        // 潜行 + 手里拿着东西时原版是用物品（比如在旁边放方块），根本不会打开箱子，不掷骰也不占名额
        if (event.getEntity().isSecondaryUseActive() && !event.getItemStack().isEmpty()) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
            return;
        }
        ServerLevel server = (ServerLevel) level;
        BlockEntity be = level.getBlockEntity(pos);
        // 先看有没有战利品表，再判断是否为空：isEmpty() 会顺带把战利品表里的东西生成出来
        if (!(be instanceof RandomizableContainerBlockEntity container) || container.getLootTable() != null) {
            return;
        }
        // 先判空（玩家往箱子里塞过东西就不算空箱子，什么都不做也不占名额），再占名额
        if (!container.isEmpty()) {
            return;
        }
        // 只管林地府邸里的箱子；放在普通箱子/玩家的普通空箱子检查之后，减少结构查询
        if (LootKeys.pieceAt(server, pos, MANSION) == null) {
            return;
        }
        // 整座府邸只掷一次（按结构记录），和 loot_modifiers 那边的 unique 规则用同一个键：
        // 带战利品表的箱子和这里的空箱子加起来，一座府邸最多出一张，掷过之后其它箱子永远不再出唱片。
        String uniqueKey = LootKeys.structureKey(server, pos, List.of(MANSION), 8) + "|unique|" + UNIQUE_TABLES;
        if (!DiscLootData.get(server).claim(uniqueKey)) {
            return;
        }
        // 没掷中也已经占了名额：整座府邸只掷这一次
        if (level.random.nextFloat() >= CHANCE) {
            return;
        }
        int disc = DISCS[level.random.nextInt(DISCS.length)];
        // 放进箱子的随机一格，和原版结构箱子的摆法一致
        int slot = level.random.nextInt(container.getContainerSize());
        container.setItem(slot, com.perasperaadastra.PerAsperaAdAstraMod.DISC_ITEMS.get(disc - 1).get().getDefaultInstance());
        container.setChanged();
    }
}
