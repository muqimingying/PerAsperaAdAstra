package com.perasperaadastra;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;

import javax.annotation.Nullable;

/**
 * 小嗵实体：一种在森林里偶尔出现的小毛绒生物。
 * <p>
 * 用汉堡喂它有三分之一的机会驯服（和狼一样）；驯服后会跟着主人，
 * 空手右键它可以在"坐下等候"和"跟着走"之间切换。
 * 被玩家打死时有很小的概率掉落和自己毛色相同的小嗵摆件。
 */
public class DollEntity extends TamableAnimal {

    /** 毛色，0 白、1 灰、2 棕、3 蓝、4 粉，与摆件方块状态 color、贴图的下标一致。 */
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(DollEntity.class, EntityDataSerializers.INT);

    public DollEntity(EntityType<? extends TamableAnimal> entityType, Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 10.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COLOR, 0);
    }

    public int getDollColor() {
        return this.entityData.get(COLOR);
    }

    public void setDollColor(int color) {
        this.entityData.set(COLOR, color);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Color", this.getDollColor());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Color")) {
            this.setDollColor(tag.getInt("Color"));
        }
    }

    /** 出生时决定毛色：白色多一些，另外四种各占一部分。刷怪蛋放出来的小嗵会在放进世界之前改成蛋的毛色。 */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData data) {
        int roll = level.getRandom().nextInt(20);
        // 毛色一共五种（0～4）：白色占 40%（8/20），另外四种各占 15%（3/20）
        this.setDollColor(roll < 8 ? 0 : (roll - 8) / 3 + 1);
        return super.finalizeSpawn(level, difficulty, spawnType, data);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
        this.goalSelector.addGoal(2, new PanicGoal(this, 1.25D));
        this.goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0D, 5.0F, 2.0F));
        this.goalSelector.addGoal(4, new TemptGoal(this, 1.0D, stack -> stack.is(PerAsperaAdAstraMod.BURGER.get()), false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    /** 汉堡是小嗵的食物。 */
    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(PerAsperaAdAstraMod.BURGER.get());
    }

    /**
     * 玩家右键它：
     * 没驯服时用汉堡喂，三次里有一次驯服成功；已驯服时用汉堡可以回血；
     * 已驯服时空手右键，让它坐下等候或站起来跟着走。
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (this.isFood(stack)) {
            if (this.isTame()) {
                // 已经是自己的小嗵：吃一个汉堡回 4 点血
                if (!this.level().isClientSide && this.getHealth() < this.getMaxHealth()) {
                    this.heal(4.0F);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    this.gameEvent(net.minecraft.world.level.gameevent.GameEvent.EAT, player);
                    return InteractionResult.sidedSuccess(this.level().isClientSide);
                }
            } else if (!this.level().isClientSide) {
                // 和狼一样：每次有 1/3 的机会驯服成功
                if (this.getRandom().nextInt(3) == 0) {
                    this.tame(player);
                    this.navigation.stop();
                    this.setTarget(null);
                    this.level().broadcastEntityEvent(this, (byte) 7);
                } else {
                    this.level().broadcastEntityEvent(this, (byte) 6);
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                this.gameEvent(net.minecraft.world.level.gameevent.GameEvent.EAT, player);
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            return InteractionResult.CONSUME;
        }

        // 已驯服、空手右键：坐下等候，或者站起来。手里拿着东西时不拦这次操作，让物品照常使用
        if (this.isTame() && !this.isPassenger() && stack.isEmpty()) {
            this.setOrderedToSit(!this.isOrderedToSit());
            this.jumping = false;
            this.navigation.stop();
            this.setTarget(null);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        // 小嗵不繁殖，这里只是满足游戏的要求
        return new DollEntity(PerAsperaAdAstraMod.DOLL_ENTITY.get(), level);
    }

    /**
     * 被玩家打死时，只有很小的概率（5%，每级抢夺多 1%）掉落和自己毛色相同的小嗵摆件。
     */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource damageSource, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, damageSource, recentlyHit);
        if (!recentlyHit) {
            return;
        }
        int looting = 0;
        if (damageSource.getEntity() instanceof net.minecraft.world.entity.LivingEntity killer) {
            looting = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                    level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                            .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING),
                    killer);
        }
        if (this.random.nextFloat() < 0.05F + looting * 0.01F) {
            int color = net.minecraft.util.Mth.clamp(this.getDollColor(), 0, PerAsperaAdAstraMod.DOLL_ITEMS.size() - 1);
            this.spawnAtLocation(new ItemStack(PerAsperaAdAstraMod.DOLL_ITEMS.get(color).get()));
        }
    }

    /** 平时的叫声（用户提供的录音，见 sounds.json 里的 doll_ambient）。 */
    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return PerAsperaAdAstraMod.DOLL_AMBIENT.get();
    }

    /** 受伤的声音（用户提供的录音，见 sounds.json 里的 doll_hurt）。 */
    @Override
    protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return PerAsperaAdAstraMod.DOLL_HURT.get();
    }

    /** 死亡的声音（用户提供的录音，见 sounds.json 里的 doll_death）。 */
    @Override
    protected SoundEvent getDeathSound() {
        return PerAsperaAdAstraMod.DOLL_DEATH.get();
    }

    /** 小嗵的声音响一点：受伤的录音本身很短、很轻，按默认音量几乎听不见。 */
    @Override
    public float getSoundVolume() {
        return 1.0F;
    }

    /** 休息时偶尔冒出几个细小的白色绒毛粒子。 */
    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide && this.getDeltaMovement().horizontalDistanceSqr() < 1.0E-5D && this.random.nextInt(200) == 0) {
            this.level().addParticle(ParticleTypes.SNOWFLAKE,
                    this.getRandomX(0.5D), this.getRandomY(), this.getRandomZ(0.5D), 0.0D, 0.02D, 0.0D);
        }
    }
}
