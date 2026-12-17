package com.perasperaadastra;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;


/**
 * 黑胶唱片。
 * <p>
 * 物品名统一是「黑胶唱片」（青色，与原版唱片一致），不暴露曲名；
 * 具体的曲目与艺人只在悬停提示里显示一行，样式与原版唱片相同，
 * 这样在物品栏里只能靠封面认碟，和真实的唱片盒一样。
 */
public class DiscItem extends Item {

    private final Disc disc;

    public DiscItem(Disc disc, Properties properties) {
        super(properties);
        this.disc = disc;
    }

    public Disc disc() {
        return this.disc;
    }

    /** 物品名统一用原版唱片那样的青色。 */
    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(ChatFormatting.AQUA);
    }


}
