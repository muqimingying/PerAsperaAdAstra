package com.perasperaadastra;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * 指南书物品。
 * <p>
 * 书的内容全部由 Patchouli 读取（data/perasperaadastra/patchouli_books/guide）。
 * Patchouli 只会在物品自带“书 ID”记录时替玩家打开书，而本模组的书是通过 book.json 里的
 * custom_book_item 指向这个自定义物品的，物品上没有这条记录，所以要在这里主动调用
 * Patchouli 的打开书接口；否则右键没有任何反应。
 */
public class GuideBookItem extends Item {

    /** book.json 所在的文件夹名，Patchouli 用它作为书的 ID。 */
    public static final ResourceLocation BOOK_ID = ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "guide");

    public GuideBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 打开书界面的数据包要由服务端发给客户端，所以只在服务端调用；客户端返回成功即可
        if (player instanceof ServerPlayer serverPlayer) {
            PatchouliAPI.get().openBookGUI(serverPlayer, BOOK_ID);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
