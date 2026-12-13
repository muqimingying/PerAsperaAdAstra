package com.perasperaadastra.paint;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 一张用唱片封面做成的画。每一张都是单独的物品，放下去的就是这张画本身，不会随机换成别的图案。
 * <p>
 * 显示方式照原版画来：图标都是同一张空白画，鼠标悬停才看得到是哪一张。
 * 物品名称直接就是画的名字（黄色），下面只跟一行尺寸。
 */
public class CoverPaintingItem extends HangingEntityItem {

    /** 这幅画在游戏里的图案名，例如 perasperaadastra:disc_01。 */
    private final ResourceLocation variant;

    /** 所有封面画都是 3×3 格。 */
    private static final int WIDTH = 3;
    private static final int HEIGHT = 3;

    public CoverPaintingItem(ResourceLocation variant, Item.Properties properties) {
        super(EntityType.PAINTING, properties);
        this.variant = variant;
    }

    /** 没有图案数据时（理论上不会出现）显示的名字。 */
    @Override
    public String getDescriptionId() {
        return "item." + PaintingsMod.MODID + ".cover_painting";
    }

    /** 原版的画就是这么显示名字的：名称就是画的名字，黄色。 */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(titleKey()).withStyle(ChatFormatting.YELLOW);
    }

    /**
     * 名称那一行已经是画的名字了，这里只补尺寸（3x3）。
     * 故意不调用 super：原版 HangingEntityItem 会再塞进名字、作者和尺寸，会重复。
     */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents,
            TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("painting.dimensions", WIDTH, HEIGHT));
    }

    private String titleKey() {
        return "painting." + this.variant.getNamespace() + "." + this.variant.getPath() + ".title";
    }

    @Override
    public ItemStack getDefaultInstance() {
        return withVariant(super.getDefaultInstance());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        if (stack.has(DataComponents.ENTITY_DATA)) {
            return super.useOn(context);
        }
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
                context.getClickedPos(), false);
        // 这一份没有图案数据（例如被别的指令或合成造出来）：补上再放
        UseOnContext fixed = new UseOnContext(context.getLevel(), context.getPlayer(),
                context.getHand(), withVariant(stack.copy()), hit);
        return super.useOn(fixed);
    }

    private ItemStack withVariant(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:painting");
        tag.putString("variant", this.variant.toString());
        stack.set(DataComponents.ENTITY_DATA, CustomData.of(tag));
        return stack;
    }
}
