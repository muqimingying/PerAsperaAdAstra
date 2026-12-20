package com.perasperaadastra;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 大丑鱼玩偶戴在头上（Curios 头饰栏）时的行为：
 * <p>
 * 每隔 33 秒（{@link #SPRAY_INTERVAL_TICKS} 刻）它升上 1 格洒一次水，共 3 秒（{@link DollBlockEntity#SPRAY_TICKS} 刻）：
 * 前 0.5 秒升起、停在最高点洒水、最后 0.5 秒落下。和摆在地上的大丑鱼玩偶一样：
 * 只在升到顶时开始洒水（雨声、水滴），开始落下就停；停在最高点期间给戴着的玩家
 * 加上和大丑鱼实体洒水时相同的增益（{@link UglyFish#applySprayBuffs}）。
 * <p>
 * 升起的动画靠 {@link UglyFishDollSprayPayload} 通知附近客户端（见 {@code CuriosUglyFishDollRenderer}）。
 */
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID)
public final class UglyFishDollHandler {

    /** 两次洒水之间的间隔：33 秒。 */
    private static final int SPRAY_INTERVAL_TICKS = 660;
    /** 升起和落下各用的时间（刻），与摆在地上的玩偶一致。 */
    private static final float SPRAY_RISE_TICKS = 10.0F;

    /** 每个戴着玩偶的玩家各自的计时（只在服务端用，不存档）。 */
    private static final Map<UUID, Wearer> WEARERS = new HashMap<>();

    private static final class Wearer {
        /** 距离下一次开始洒水还剩多少刻。 */
        int cooldown = SPRAY_INTERVAL_TICKS;
        /** 正在洒水时还剩多少刻；0 表示没在洒。 */
        int sprayTicks;
        /** 洒水的雨声是否正响着（用来在开始落下时掐掉）。 */
        boolean rainSound;
    }

    private UglyFishDollHandler() {
    }

    /** 每个玩家每 20 刻才真正查一次 Curios 物品栏（查一次开销不小），中间的刻沿用上次结果。 */
    private static final int WEARING_CHECK_INTERVAL = 20;
    private static final Map<UUID, Boolean> WEARING_CACHE = new HashMap<>();

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean wearing = isWearing(player);
        Wearer state = WEARERS.get(player.getUUID());
        if (!wearing) {
            if (state != null) {
                if (state.rainSound) {
                    stopRain(player);
                }
                WEARERS.remove(player.getUUID());
            }
            return;
        }
        if (state == null) {
            state = new Wearer();
            WEARERS.put(player.getUUID(), state);
        }
        if (state.sprayTicks > 0) {
            int passed = DollBlockEntity.SPRAY_TICKS - state.sprayTicks;
            state.sprayTicks--;
            // 升到顶（10 刻）才开始洒水、给增益，开始落下（第 50 刻）就停
            boolean atTop = passed >= SPRAY_RISE_TICKS && passed < DollBlockEntity.SPRAY_TICKS - SPRAY_RISE_TICKS;
            if (atTop) {
                if (!state.rainSound) {
                    state.rainSound = true;
                    playRain(player);
                }
                UglyFish.applySprayBuffs(player);
                sprayParticles(player, passed);
            } else if (state.rainSound) {
                state.rainSound = false;
                stopRain(player);
            }
            if (state.sprayTicks == 0) {
                state.cooldown = SPRAY_INTERVAL_TICKS;
            }
        } else if (--state.cooldown <= 0) {
            state.sprayTicks = DollBlockEntity.SPRAY_TICKS;
            // 通知附近玩家（包括自己）：头上的鱼开始升起，客户端据此播放升降动画
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new UglyFishDollSprayPayload(player.getId()));
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WEARERS.remove(player.getUUID());
            WEARING_CACHE.remove(player.getUUID());
        }
    }

    /** 玩家头上现在有没有大丑鱼玩偶：每个玩家每 {@link #WEARING_CHECK_INTERVAL} 刻查一次 Curios，其余刻沿用结果。 */
    private static boolean isWearing(ServerPlayer player) {
        if (player.isSpectator()) {
            return false;
        }
        UUID id = player.getUUID();
        Boolean cached = WEARING_CACHE.get(id);
        if (cached == null || player.tickCount % WEARING_CHECK_INTERVAL == 0) {
            cached = CuriosBridge.isWearingUglyFishDoll(player);
            WEARING_CACHE.put(id, cached);
        }
        return cached;
    }

    /** 在玩家头顶上方（升起来的鱼所在的位置）放一声雨声。用 PLAYERS 音源，方便待会儿精确掐掉。 */
    private static void playRain(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), sprayHeight(player), player.getZ(),
                SoundEvents.WEATHER_RAIN, SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    /** 让附近玩家停止播放这道洒水雨声（原版雨声本身有好几秒长，不掐会拖到落下以后）。 */
    private static void stopRain(ServerPlayer center) {
        ServerLevel level = center.serverLevel();
        ClientboundStopSoundPacket packet = new ClientboundStopSoundPacket(
                SoundEvents.WEATHER_RAIN.getLocation(), SoundSource.PLAYERS);
        double x = center.getX();
        double y = sprayHeight(center);
        double z = center.getZ();
        double range = 64.0 * 64.0;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= range) {
                player.connection.send(packet);
            }
        }
    }

    /** 洒水时水滴落下的高度：头顶上方再升起 1 格。 */
    private static double sprayHeight(ServerPlayer player) {
        return player.getY() + player.getEyeHeight() + 0.25D + DollBlockEntity.SPRAY_HEIGHT;
    }

    /** 和摆在地上的大丑鱼玩偶一样：每 2 刻撒水滴和雨丝，每 8 刻在脚边溅水花。 */
    private static void sprayParticles(ServerPlayer player, int passed) {
        ServerLevel level = player.serverLevel();
        double x = player.getX();
        double y = sprayHeight(player);
        double z = player.getZ();
        if (passed % 2 == 0) {
            level.sendParticles(ParticleTypes.FALLING_WATER, x, y, z, 4, 0.35D, 0.1D, 0.35D, 0.05D);
            level.sendParticles(ParticleTypes.RAIN, x, y + 0.1D, z, 3, 0.4D, 0.05D, 0.4D, 0.0D);
        }
        if (passed % 8 == 0) {
            level.sendParticles(ParticleTypes.SPLASH, x, player.getY() + 0.05D, z, 4, 0.4D, 0.05D, 0.4D, 0.0D);
        }
    }
}