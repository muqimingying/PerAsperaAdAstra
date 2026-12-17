package com.perasperaadastra;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * 驮箱骷髅马：行为和外观照原版骷髅马，区别只在于它生下来就驮着一只箱子，箱子里必然有《馬》唱片。
 * <p>
 * 继承的是原版驴、骡子用的"驮箱马"，所以箱子是原版那一套：
 * 潜行右键打开箱子，马死亡时箱子会掉出来，箱内物品随存档保存。
 * 只在风袭森林自然生成，见 data/perasperaadastra/neoforge/biome_modifier/skeleton_horse_spawns.json。
 */
public class ChestedSkeletonHorse extends AbstractChestedHorse {

    /** 《馬》是第 35 张唱片（列表下标 34）。 */
    private static final int DISC_INDEX = 34;
    /** 驮箱马的第 0 格是鞍，第 1 格起就是箱子里的 15 个位置（1.21.1 起马铠改用独立的装备槽，不再占背包第 1 格）。 */
    private static final int FIRST_CHEST_SLOT = 1;

    public ChestedSkeletonHorse(EntityType<? extends ChestedSkeletonHorse> type, Level level) {
        super(type, level);
        // 驴和骡子不能奔跑，骷髅马可以
        this.canGallop = true;
    }

    /** 和原版骷髅马一样的生命值与速度。 */
    public static AttributeSupplier.Builder createAttributes() {
        return createBaseHorseAttributes().add(Attributes.MAX_HEALTH, 15.0).add(Attributes.MOVEMENT_SPEED, 0.2F);
    }

    @Override
    protected void randomizeAttributes(net.minecraft.util.RandomSource random) {
        this.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(generateJumpStrength(random::nextDouble));
    }

    /** 生成时就装好箱子，并放进《馬》。 */
    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                        @Nullable SpawnGroupData data) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, type, data);
        if (!this.hasChest()) {
            // 对第 499 号"栏位"放一只箱子，原版会据此把马标记为驮箱并建好箱子栏位
            this.getSlot(499).set(new ItemStack(Items.CHEST));
            this.getInventory().setItem(FIRST_CHEST_SLOT, new ItemStack(PerAsperaAdAstraMod.DISC_ITEMS.get(DISC_INDEX).get()));
        }
        return result;
    }

    // ===== 以下照抄原版骷髅马 =====

    @Override
    protected void addBehaviourGoals() {
    }

    @Override
    protected float getWaterSlowDown() {
        return 0.96F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return this.isEyeInFluid(FluidTags.WATER) ? SoundEvents.SKELETON_HORSE_AMBIENT_WATER : SoundEvents.SKELETON_HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SKELETON_HORSE_DEATH;
    }

    @Override
    protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return SoundEvents.SKELETON_HORSE_HURT;
    }

    @Override
    protected SoundEvent getSwimSound() {
        if (this.onGround()) {
            return SoundEvents.SKELETON_HORSE_STEP_WATER;
        }
        return SoundEvents.SKELETON_HORSE_SWIM;
    }

    @Override
    protected void playJumpSound() {
        if (this.isInWater()) {
            this.playSound(SoundEvents.SKELETON_HORSE_JUMP_WATER, 0.4F, 1.0F);
        } else {
            super.playJumpSound();
        }
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    /** 骷髅马不能繁殖。 */
    @Override
    @Nullable
    public AgeableMob getBreedOffspring(net.minecraft.server.level.ServerLevel level, AgeableMob otherParent) {
        return null;
    }

    /**
     * 潜行右键：打开背上的箱子。原版跛箱马要求“已驯服”才肯开箱（AbstractHorse#openCustomInventoryScreen 里检查 isTamed），
     * 但骷髅马无法驯服（原版 SkeletonHorse#mobInteract 未驯服时直接 PASS），所以这里不走原版那个入口，自己直接打开。
     * 没驯服时：拿着东西右键，马会生气；其它交给原版。
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() && !this.isBaby() && !this.isVehicle() && this.hasChest()) {
            if (!this.level().isClientSide) {
                player.openHorseInventory(this, this.getInventory());
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        InteractionResult result = super.mobInteract(player, hand);
        if (result.consumesAction() || this.isTamed() || this.isVehicle()) {
            return result;
        }
        if (!player.getItemInHand(hand).isEmpty()) {
            this.makeMad();
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return result;
    }
}
