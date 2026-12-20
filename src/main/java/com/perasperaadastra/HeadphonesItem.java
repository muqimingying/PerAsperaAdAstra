package com.perasperaadastra;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 耳机。
 * <p>
 * Curios 是本模组的必需前置，耳机只能放进「头饰」栏
 * （由 {@code data/curios/tags/item/head.json} 声明），原版头盔位一律不接受。
 * <p>
 * 戴上之前要先绑定一台唱片机：拿着耳机、按住 Shift 右键唱片机（见 {@code RecordPlayerBlock}）。
 * 绑定后戴着它，这台唱片机播出的唱片才是双声道（见 {@code HeadphoneSoundHandler}）；
 * 物品提示里会写明"已绑定"。
 */
public class HeadphonesItem extends Item implements Equipable {

    /** 绑定信息存在物品自带的"自定义数据"里：这两个键是唱片机的坐标和所在的维度。 */
    private static final String TAG_POS = "BoundRecordPlayer";
    private static final String TAG_DIMENSION = "BoundDimension";

    public HeadphonesItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    /** 原版头盔位一律拒绝：耳机属于 Curios 的头饰栏，只有一个入口。 */
    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) {
        return false;
    }

    /** 右键行为：直接戴进 Curios 的头饰栏。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack stack = player.getItemInHand(usedHand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (CuriosBridge.equipToHeadSlot(player, stack)) {
            // 创造模式不消耗（和原版方块、道具一致）
            stack.consume(1, player);
            return InteractionResultHolder.consume(stack);
        }
        PerAsperaAdAstraMod.LOGGER.info("[Per Aspera] 耳机没能戴进 Curios 头饰栏：{}", CuriosBridge.describe(player));
        return InteractionResultHolder.pass(stack);
    }

    /** 把这副耳机绑定到某台唱片机。 */
    public static void bind(ItemStack stack, ResourceKey<Level> dimension, BlockPos pos) {
        CompoundTag tag = data(stack);
        tag.putIntArray(TAG_POS, new int[]{pos.getX(), pos.getY(), pos.getZ()});
        tag.putString(TAG_DIMENSION, dimension.location().toString());
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
    }

    /** 解除绑定。 */
    public static void unbind(ItemStack stack) {
        CompoundTag tag = data(stack);
        tag.remove(TAG_POS);
        tag.remove(TAG_DIMENSION);
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
    }

    /** 上一次比较过的维度及其名字；唱片机通常都在同一维度里，不用每次都把维度名重新拼一遍。 */
    private static ResourceKey<Level> cachedDimension;
    private static String cachedDimensionName = "";

    /** 这副耳机是否绑定在这个维度的这个位置上（只读，不复制物品数据；每刻都会调，要快）。 */
    public static boolean isBoundTo(ItemStack stack, ResourceKey<Level> dimension, BlockPos pos) {
        net.minecraft.world.item.component.CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return false;
        }
        CompoundTag tag = customData.getUnsafe();
        int[] bound = tag.getIntArray(TAG_POS);
        if (bound.length != 3
                || bound[0] != pos.getX() || bound[1] != pos.getY() || bound[2] != pos.getZ()) {
            return false;
        }
        if (dimension != cachedDimension) {
            cachedDimension = dimension;
            cachedDimensionName = dimension.location().toString();
        }
        return cachedDimensionName.equals(tag.getString(TAG_DIMENSION));
    }

    private static CompoundTag data(ItemStack stack) {
        net.minecraft.world.item.component.CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null ? new CompoundTag() : customData.copyTag();
    }

    /** 物品提示：绑定了的耳机写明"已绑定"。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (isBound(stack)) {
            tooltip.add(Component.translatable("tooltip.perasperaadastra.headphones.bound").withStyle(ChatFormatting.AQUA));
        }
    }

    private static boolean isBound(ItemStack stack) {
        net.minecraft.world.item.component.CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.getUnsafe().getIntArray(TAG_POS).length == 3;
    }
}
