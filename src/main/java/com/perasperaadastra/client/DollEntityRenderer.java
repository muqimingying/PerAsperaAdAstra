package com.perasperaadastra.client;

import com.perasperaadastra.DollEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * 小嗵实体的渲染器：按实体的毛色取对应的贴图，模型和摆件共用同一个。
 */
public class DollEntityRenderer extends MobRenderer<DollEntity, DollEntityModel> {

    public DollEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new DollEntityModel(context.bakeLayer(DollModel.LAYER)), 0.25F);
    }

    @Override
    public ResourceLocation getTextureLocation(DollEntity entity) {
        return DollModel.texture(entity.getDollColor());
    }
}
