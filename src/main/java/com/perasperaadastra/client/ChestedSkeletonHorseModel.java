package com.perasperaadastra.client;

import com.perasperaadastra.ChestedSkeletonHorse;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * 原版马的模型，只是把"马身"这一段公开给箱子渲染层。
 * 原版 HorseModel 的 body 字段是 protected，别处的渲染层拿不到；
 * 箱子必须挂在正在渲染的那份模型的马身上，才能跟着人立、低头这些动作一起动。
 */
public class ChestedSkeletonHorseModel extends HorseModel<ChestedSkeletonHorse> {

    public ChestedSkeletonHorseModel(ModelPart root) {
        super(root);
    }

    /** 当前帧的马身（已经过 setupAnim，带着这一帧的姿态）。 */
    public ModelPart bodyPart() {
        return this.body;
    }
}