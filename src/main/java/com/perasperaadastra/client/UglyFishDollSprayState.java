package com.perasperaadastra.client;

import com.perasperaadastra.DollBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端记录：谁的头上（大丑鱼玩偶）正在洒水、从第几刻开始的。
 * 由 {@code UglyFishDollSprayPayload} 写入，{@link CuriosUglyFishDollRenderer} 每帧读取来算升起的高度。
 */
public final class UglyFishDollSprayState {

    /** 实体 id → 开始洒水那一刻的客户端游戏时间（刻）。 */
    private static final Map<Integer, Long> SPRAY_START = new ConcurrentHashMap<>();

    private UglyFishDollSprayState() {
    }

    /** 收到服务端通知：这名玩家头上的大丑鱼玩偶现在开始升起洒水。 */
    public static void start(int entityId) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        SPRAY_START.put(entityId, level.getGameTime());
    }

    /** 退出世界或切换维度时清空：离开视野的玩家不会再被查询，记录会一直留着。 */
    public static void clear() {
        SPRAY_START.clear();
    }

    /**
     * 这一刻大丑鱼玩偶升起的高度（格）：前 0.5 秒柔和地升起 {@link DollBlockEntity#SPRAY_HEIGHT} 格，
     * 停在最高点，最后 0.5 秒柔和地落回原处；洒水结束（3 秒）后返回 0 并清掉记录。
     */
    public static float lift(int entityId, float partialTicks) {
        Long start = SPRAY_START.get(entityId);
        if (start == null) {
            return 0.0F;
        }
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            SPRAY_START.remove(entityId);
            return 0.0F;
        }
        float passed = (float) (level.getGameTime() - start) + partialTicks;
        if (passed < 0.0F || passed >= DollBlockEntity.SPRAY_TICKS) {
            if (passed >= DollBlockEntity.SPRAY_TICKS) {
                SPRAY_START.remove(entityId);
            }
            return 0.0F;
        }
        float riseTicks = 10.0F;
        float rising = Mth.clamp(passed / riseTicks, 0.0F, 1.0F);
        float falling = Mth.clamp((DollBlockEntity.SPRAY_TICKS - passed) / riseTicks, 0.0F, 1.0F);
        float linear = Math.min(rising, falling);
        float eased = linear * linear * (3.0F - 2.0F * linear);
        return eased * DollBlockEntity.SPRAY_HEIGHT;
    }
}