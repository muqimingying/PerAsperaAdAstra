package com.perasperaadastra.compat;

import com.perasperaadastra.DollBlock;
import com.perasperaadastra.PerAsperaAdAstraMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * 和 Jade（玉）的兼容。玩偶一个方块有六种样式，Jade 默认只会显示方块本体的名字「白色小嗵玩偶」，
 * 这里把它换成玩家看着的那一种的名字，并让中键选取得到对应样式的物品。
 * 这个类只在装了 Jade 时才会被加载。
 */
@WailaPlugin(PerAsperaAdAstraMod.MODID)
public class JadeCompat implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new DollComponent(), DollBlock.class);
        registration.usePickedResult(PerAsperaAdAstraMod.DOLL.get());
    }

    /** 把玩偶的标题换成当前样式的物品名。 */
    public static class DollComponent implements IBlockComponentProvider {

        @Override
        public ResourceLocation getUid() {
            return ResourceLocation.fromNamespaceAndPath(PerAsperaAdAstraMod.MODID, "doll");
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor access, IPluginConfig config) {
            BlockState state = access.getBlockState();
            if (state.getBlock() instanceof DollBlock) {
                int color = state.getValue(DollBlock.COLOR);
                if (color < PerAsperaAdAstraMod.DOLL_ITEMS.size()) {
                    String descriptionId = PerAsperaAdAstraMod.DOLL_ITEMS.get(color).get().getDescriptionId();
                    tooltip.replace(JadeIds.CORE_OBJECT_NAME, Component.translatable(descriptionId));
                }
            }
        }
    }
}
