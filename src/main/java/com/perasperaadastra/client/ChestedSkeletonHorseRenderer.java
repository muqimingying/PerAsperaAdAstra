package com.perasperaadastra.client;

import com.perasperaadastra.ChestedSkeletonHorse;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * 驮箱骷髅马的渲染器：成年和幼年都用原版骷髅马的模型和贴图，外加一层箱子。
 * <p>
 * 原版的 HorseRenderer 是 final 的，不能继承，所以这里直接用它父类的写法。
 */
public class ChestedSkeletonHorseRenderer extends AbstractHorseRenderer<ChestedSkeletonHorse, ChestedSkeletonHorseModel> {

    // 1.21.1 原版骷髅马贴图是 horse_skeleton.png（旧版的 skeleton_horse.png 已不存在，写错会显示紫黑缺失贴图）
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/horse/horse_skeleton.png");

    public ChestedSkeletonHorseRenderer(EntityRendererProvider.Context context) {
        // 阴影大小和原版 HorseRenderer 一样
        super(context, new ChestedSkeletonHorseModel(context.bakeLayer(ModelLayers.HORSE)), 1.1F);
        this.addLayer(new ChestedSkeletonHorseChestLayer(this, context.bakeLayer(ChestedSkeletonHorseChestLayer.LAYER)));
    }

    @Override
    public ResourceLocation getTextureLocation(ChestedSkeletonHorse entity) {
        return TEXTURE;
    }
}