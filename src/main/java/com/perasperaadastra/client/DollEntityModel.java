package com.perasperaadastra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.perasperaadastra.DollEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * 小嗵实体用的模型：外形和摆件完全相同（同一个 {@link DollModel}），
 * 另外加上走路时腿和手的摆动，以及坐下等候的姿势。
 */
public class DollEntityModel extends EntityModel<DollEntity> {

    private final DollModel doll;

    public DollEntityModel(ModelPart root) {
        this.doll = new DollModel(root);
    }

    @Override
    public void setupAnim(DollEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // 腿摆动的幅度随速度变化；速度很小时当作站着不动
        float swing = Mth.clamp(limbSwingAmount * 1.6F, 0.0F, 1.0F);
        this.doll.setupAnim(ageInTicks, -1.0F, limbSwing, swing, entity.isOrderedToSit());
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        poseStack.pushPose();
        // 游戏画生物时会先把模型上下颠倒、左右镜像（原版生物的模型都是倒着建的），
        // 小嗵的模型是正着建的（脚底在 y=0），所以这里先把它翻回来，否则会头朝下、身体埋进地里。
        // 先翻转、再向下挪 1.501 格（抵消游戏留给出头的那一段高度），让脚底正好落在地面上。
        // 这两行的顺序不能换：先挪再翻的话，挪动的那一段也会被翻到反方向，小嗵就悬在半空里。
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        this.doll.render(poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
    }
}
