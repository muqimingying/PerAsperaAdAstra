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

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        // 只认主手那一次右键，避免同一只箱子被连续掷两次
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
            return;
        }
        ServerLevel server = (ServerLevel) level;
        // 只管林地府邸里的箱子
        if (LootKeys.pieceAt(server, pos, MANSION) == null) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        // 先看有没有战利品表，再判断是否为空：isEmpty() 会顺带把战利品表里的东西生成出来
        if (!(be instanceof RandomizableContainerBlockEntity container) || container.getLootTable() != null) {
            return;
        }
        // 每只箱子只掷一次（按维度 + 坐标记录），所以把箱子清空后再开也不会重复出唱片
        if (!DiscLootData.get(server).claim("mansionchest|" + level.dimension().location() + "|" + pos.asLong())) {
            return;
        }
        if (level.random.nextFloat() >= CHANCE || !container.isEmpty()) {
            return;
        }
        int disc = DISCS[level.random.nextInt(DISCS.length)];
        // 放进箱子的随机一格，和原版结构箱子的摆法一致
        int slot = level.random.nextInt(container.getContainerSize());
        container.setItem(slot, com.perasperaadastra.PerAsperaAdAstraMod.DISC_ITEMS.get(disc - 1).get().getDefaultInstance());
        container.setChanged();
    }
}
