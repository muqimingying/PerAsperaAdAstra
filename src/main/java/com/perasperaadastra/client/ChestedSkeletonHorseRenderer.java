package com.perasperaadastra.client;

import com.perasperaadastra.ChestedSkeletonHorse;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 驮箱骷髅马的渲染器：成年和幼年都用原版骷髅马的模型和贴图，外加一层箱子。
 * <p>
 * 原版的 HorseRenderer 是 final 的，不能继承，所以这里直接用它父类的写法。
 */
public class ChestedSkeletonHorseRenderer extends AbstractHorseRenderer<ChestedSkeletonHorse, HorseModel<ChestedSkeletonHorse>> {

    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/horse/skeleton_horse.png");

    public ChestedSkeletonHorseRenderer(EntityRendererProvider.Context context) {
        // 阴影大小和原版 HorseRenderer 一样
        super(context, new HorseModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.HORSE)), 1.1F);
        this.addLayer(new ChestedSkeletonHorseChestLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(ChestedSkeletonHorse entity) {
        return TEXTURE;
    }
}
