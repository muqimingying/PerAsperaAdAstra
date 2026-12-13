package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 客户端和专用服务端都要执行的注册：实体的属性和出生条件。
 */
@EventBusSubscriber(modid = PerAsperaAdAstraMod.MODID)
public class PerAsperaAdAstraModCommon {

    @SubscribeEvent
    static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(PerAsperaAdAstraMod.DOLL_ENTITY.get(), DollEntity.createAttributes().build());
        event.put(PerAsperaAdAstraMod.CHESTED_SKELETON_HORSE.get(), ChestedSkeletonHorse.createAttributes().build());
    }

    /**
     * 拿着耳机、按住 Shift 右键唱片机：把耳机绑定到这台唱片机（已经绑定过就解除）。
     * <p>
     * 必须在这里处理，而不是写在唱片机方块自己的右键方法里：
     * 按住 Shift 时，游戏默认不去调用方块的右键方法，而是直接使用手里的物品（耳机于是被戴到头上）。
     * 这里拦下这次右键，改成绑定，耳机不会被消耗，也不会戴到头上。
     */
    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || !event.getItemStack().is(PerAsperaAdAstraMod.HEADPHONES.get())) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!level.getBlockState(pos).is(PerAsperaAdAstraMod.RECORD_PLAYER.get())) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!level.isClientSide) {
            boolean bound = HeadphonesItem.isBoundTo(stack, level.dimension(), pos);
            if (bound) {
                HeadphonesItem.unbind(stack);
            } else {
                HeadphonesItem.bind(stack, level.dimension(), pos);
            }
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, bound ? 0.8F : 1.6F);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    /** 诊断用：玩家进入世界时，把服务端上该玩家的 Curios 栏位情况写进日志。 */
    @SubscribeEvent
    static void onPlayerJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            PerAsperaAdAstraMod.LOGGER.info("[Per Aspera] 玩家进入世界，服务端栏位：{}", CuriosBridge.describe(player));
        }
    }

    /**
     * 小嗵只生成在 solid 地面上，要求和原版动物一样有足够的光。
     * 生成在哪些生物群系、概率多大，由 data/perasperaadastra/neoforge/biome_modifier/doll_spawns.json 决定。
     */
    @SubscribeEvent
    static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(PerAsperaAdAstraMod.DOLL_ENTITY.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        // 驮箱骷髅马：站在实心的地面上就能生成（和原版马一样要求够亮）
        event.register(PerAsperaAdAstraMod.CHESTED_SKELETON_HORSE.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, net.minecraft.world.entity.Mob::checkMobSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
