package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 丑鱼：一张画着白鱼的纸片。
 * <p>
 * 平时和原版的鱼一样在水里游（同样的游动方式、随机游动和受惊逃跑）。
 * 每隔 {@link #SPRAY_INTERVAL} 刻（33 秒）它会从水里浮出来，飘到水面上方 2 格处洒一次水，
 * 洒完再落回水里；玩家在它身边待满 7 秒，它会飘到玩家头顶上洒水。
 * <p>
 * 只在海洋和河流生物群系的水里生成（见 data 里的 biome_modifier）。
 */
public class UglyFish extends WaterAnimal implements Bucketable {

    private static final EntityDataAccessor<Boolean> SPRAYING = SynchedEntityData.defineId(UglyFish.class, EntityDataSerializers.BOOLEAN);
    /** 是不是刚从桶里放出来的：从桶里放出来的丑鱼会一直留着，不会自然消失。 */
    private static final EntityDataAccessor<Boolean> FROM_BUCKET = SynchedEntityData.defineId(UglyFish.class, EntityDataSerializers.BOOLEAN);

    /** 玩家在身边（3 格内）待满这么久后，丑鱼会飘到玩家头上洒水：140 刻 = 7 秒。 */
    private static final int APPROACH_TICKS = 140;
    /** 平时两次洒水之间的间隔：660 刻 = 33 秒。 */
    private static final int SPRAY_INTERVAL = 660;
    /** 水面上方洒水持续的时间：60 刻 = 3 秒。 */
    private static final int SPRAY_TIME_IDLE = 60;
    /** 在玩家头上洒水持续的时间：60 刻 = 3 秒，洒完就落下来。 */
    private static final int SPRAY_TIME_PLAYER = 60;
    /** 给玩家洒完一次后，过这么久才会再次被玩家吸引：200 刻 = 10 秒。 */
    private static final int PLAYER_COOLDOWN = 200;
    /** 玩家离丑鱼多近算"在身边"（格）。 */
    private static final double NEAR_DISTANCE = 3.0D;
    /** 玩家离丑鱼多远就不再跟着他（格）。 */
    private static final double FOLLOW_DISTANCE = 8.0D;
    /** 浮上水面时的速度（格/刻）。 */
    private static final double RISE_SPEED = 0.2D;
    /** 飘向玩家头上的速度（格/刻）。 */
    private static final double CHASE_SPEED = 0.5D;
    /** 在玩家头顶洒水时跟着玩家移动的速度（格/刻）。 */
    private static final double FOLLOW_SPEED = 0.6D;

    /** 丑鱼现在在做什么：平时游水，还是正在浮上去 / 洒水 / 追玩家。 */
    private enum Mode {
        /** 平时的状态：和水里的鱼一样游。 */
        NONE,
        /** 正从水里浮到水面上方 2 格。 */
        RISE,
        /** 停在水面上方洒水。 */
        SPRAY,
        /** 正飘向玩家头顶。 */
        CHASE,
        /** 停在玩家头顶洒水。 */
        SPRAY_PLAYER,
        /** 头顶下方没有水：飞回出发时的水里。 */
        RETURN
    }

    private static final EntityDataAccessor<Boolean> FACING_CAMERA = SynchedEntityData.defineId(UglyFish.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLOPPING = SynchedEntityData.defineId(UglyFish.class, EntityDataSerializers.BOOLEAN);

    private Mode mode = Mode.NONE;
    private boolean busy;
    /** 距离下一次浮出水面洒水还剩多少刻。 */
    private int sprayCooldown = SPRAY_INTERVAL;
    /** 正在洒水的剩余刻数。 */
    private int sprayTicks;
    /** 玩家在身边已经待了多少刻。 */
    private int nearTicks;
    /** 给玩家洒完水后的冷却。 */
    private int playerCooldown;
    /** 当前状态（浮上去 / 追玩家）已经持续了多少刻，用来判断是不是卡住了。 */
    private int modeTicks;
    private double targetX;
    private double targetY;
    private double targetZ;
    /** 开始追玩家时丑鱼所在的水面位置：头顶下方没有水时就飞回这里。 */
    private double homeX;
    private double homeY;
    private double homeZ;

    public UglyFish(EntityType<? extends WaterAnimal> entityType, Level level) {
        super(entityType, level);
        this.moveControl = new FishMoveControl(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 3.0D);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.goalSelector.addGoal(0, new PanicGoal(this, 1.25D));
        this.goalSelector.addGoal(4, new RandomSwimmingGoal(this, 1.0D, 40));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    /** 和原版鱼一样，在水里朝着想去的方向游。 */
    @Override
    public void travel(Vec3 input) {
        if (this.mode != Mode.NONE) {
            this.travelToTarget();
            return;
        }
        if (this.isEffectiveAi() && this.isInWater()) {
            this.moveRelative(0.01F, input);
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.9D));
            if (this.getTarget() == null) {
                this.setDeltaMovement(this.getDeltaMovement().add(0.0D, -0.005D, 0.0D));
            }
        } else {
            super.travel(input);
        }
    }

    /** 不在水里的时候原地扑腾（和原版鱼一样），并发出和原版鱼一样的扑腾声。 */
    @Override
    public void aiStep() {
        if (!this.isInWater() && this.onGround() && this.verticalCollision) {
            this.setDeltaMovement(this.getDeltaMovement().add(
                    (double) ((this.random.nextFloat() * 2.0F - 1.0F) * 0.2F), 0.22D,
                    (double) ((this.random.nextFloat() * 2.0F - 1.0F) * 0.2F)));
            this.setOnGround(false);
            this.hasImpulse = true;
            if (this.flopCooldown <= 0) {
                this.flopCooldown = 10;
                this.playSound(SoundEvents.COD_FLOP, this.getSoundVolume(), this.getVoicePitch());
            }
        }
        if (this.flopCooldown > 0) {
            this.flopCooldown--;
        }
        super.aiStep();
    }

    private int flopCooldown;

    /** 叫声：偶尔发出的水声（原版鱼没有叫声，这里用鱿鱼的声音代替）。 */
    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SQUID_AMBIENT;
    }

    /** 受伤：和原版鳕鱼一样的声音。 */
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.COD_HURT;
    }

    /** 死亡：和原版鳕鱼一样的声音。 */
    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.COD_DEATH;
    }


    /** 浮出水面洒水时不会溺水。 */
    @Override
    protected void handleAirSupply(int airSupply) {
        if (this.isAlive()) {
            this.setAirSupply(this.getMaxAirSupply());
        }
    }

    /** 不会因为玩家走远而消失。 */
    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ===== 装桶（Bucketable） =====

    @Override
    public boolean fromBucket() {
        return this.entityData.get(FROM_BUCKET);
    }

    @Override
    public void setFromBucket(boolean fromBucket) {
        this.entityData.set(FROM_BUCKET, fromBucket);
    }

    @Override
    public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this, stack);
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this, tag);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(PerAsperaAdAstraMod.UGLY_FISH_BUCKET.get());
    }

    @Override
    public SoundEvent getPickupSound() {
        return SoundEvents.BUCKET_FILL_FISH;
    }

    /** 拿着水桶右键：把丑鱼装进桶里。 */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return Bucketable.bucketMobPickup(player, hand, this)
                .orElseGet(() -> super.mobInteract(player, hand));
    }

    /** 从桶里放出来的丑鱼一直留着，不会因为走远而消失。 */
    @Override
    public boolean requiresCustomPersistence() {
        return super.requiresCustomPersistence() || this.fromBucket();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SPRAYING, false);
        builder.define(FACING_CAMERA, false);
        builder.define(FLOPPING, false);
        builder.define(FROM_BUCKET, false);
    }

    /** 现在是不是正在洒水（客户端用它来做晃动动画）。 */
    public boolean isSpraying() {
        return this.entityData.get(SPRAYING);
    }

    /** 现在是不是在玩家头顶（客户端让纸片正对着玩家）。 */
    public boolean isFacingCamera() {
        return this.entityData.get(FACING_CAMERA);
    }

    /** 现在是不是掉在地上扑腾（客户端让纸片平躺在地上）。 */
    public boolean isFlopping() {
        return this.entityData.get(FLOPPING);
    }

    private void setSpraying(boolean spraying) {
        if (this.entityData.get(SPRAYING) != spraying) {
            this.entityData.set(SPRAYING, spraying);
        }
    }

    private void setFacingCamera(boolean facing) {
        if (this.entityData.get(FACING_CAMERA) != facing) {
            this.entityData.set(FACING_CAMERA, facing);
        }
    }

    private void setFlopping(boolean flopping) {
        if (this.entityData.get(FLOPPING) != flopping) {
            this.entityData.set(FLOPPING, flopping);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SprayCooldown", this.sprayCooldown);
        tag.putBoolean("FromBucket", this.fromBucket());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("SprayCooldown")) {
            this.sprayCooldown = Math.max(0, tag.getInt("SprayCooldown"));
        }
        this.setFromBucket(tag.getBoolean("FromBucket"));
    }

    /**
     * 每一刻的行为（只在服务端）：
     * 正在洒水就把水洒完；玩家在身边待满 7 秒就飘到他头顶洒水；
     * 否则到了 33 秒就浮到水面上方 2 格洒水；剩下的时间交给鱼的 AI 自由游动。
     */
    @Override
    protected void customServerAiStep() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.sprayCooldown > 0) {
            this.sprayCooldown--;
        }
        if (this.playerCooldown > 0) {
            this.playerCooldown--;
        }

        Player player = this.nearestPlayer(FOLLOW_DISTANCE);
        // 冷却期间不计数：每次都要玩家重新在 3 格内待满 7 秒（140 刻），丑鱼才会过来
        boolean near = player != null && this.playerCooldown == 0 && this.distanceTo(player) <= NEAR_DISTANCE;
        this.nearTicks = near ? Math.min(this.nearTicks + 1, APPROACH_TICKS) : 0;
        boolean chase = player != null && this.nearTicks >= APPROACH_TICKS;

        // 1) 正在洒水：停在原地把水洒完
        if (this.mode == Mode.SPRAY) {
            this.spray(serverLevel);
            this.giveBuffs(serverLevel);
            if (--this.sprayTicks <= 0) {
                this.mode = Mode.NONE;
            }
        } else if (this.mode == Mode.SPRAY_PLAYER) {
            if (player != null) {
                // 跟着玩家走：目标始终是玩家头顶上方一点
                this.targetX = player.getX();
                this.targetY = player.getY() + player.getBbHeight() + 1.1D;
                this.targetZ = player.getZ();
            }
            this.spray(serverLevel);
            this.giveBuffs(serverLevel);
            if (player == null || --this.sprayTicks <= 0) {
                // 洒完了：脚下有水就落回去，没有水（比如玩家站在岸上）就飞回出发时的水里
                this.mode = this.hasWaterBelow() ? Mode.NONE : Mode.RETURN;
                this.targetX = this.homeX;
                this.targetY = this.homeY;
                this.targetZ = this.homeZ;
                this.modeTicks = 0;
                this.playerCooldown = PLAYER_COOLDOWN;
                this.nearTicks = 0;
            }
        }

        // 2) 没在洒水：决定接下来是追玩家、浮上去洒水，还是继续游
        if (this.mode == Mode.NONE) {
            this.modeTicks = 0;
            if (chase) {
                this.homeX = this.getX();
                this.homeY = this.getY();
                this.homeZ = this.getZ();
                this.mode = Mode.CHASE;
            } else if (this.sprayCooldown <= 0) {
                double surface = this.waterSurfaceY();
                if (!Double.isNaN(surface)) {
                    this.targetX = this.getX();
                    this.targetY = surface + 2.0D;
                    this.targetZ = this.getZ();
                    this.mode = Mode.RISE;
                }
            }
        }

        // 3) 朝目标飘
        if (this.mode == Mode.RISE) {
            if (this.distanceToTargetSq() < 0.16D) {
                this.snapToTarget();
                this.startSpray(Mode.SPRAY, SPRAY_TIME_IDLE);
                this.sprayCooldown = SPRAY_INTERVAL;
            } else if (++this.modeTicks > 240) {
                // 头顶被冰之类的东西挡住了：这次先放弃，过 5 秒再试
                this.mode = Mode.NONE;
                this.sprayCooldown = 100;
            }
        } else if (this.mode == Mode.CHASE) {
            if (player == null) {
                this.mode = Mode.NONE;
            } else {
                this.targetX = player.getX();
                this.targetY = player.getY() + player.getBbHeight() + 1.1D;
                this.targetZ = player.getZ();
                this.getLookControl().setLookAt(player);
                if (this.distanceToTargetSq() < 1.0D) {
                    this.snapToTarget();
                    this.startSpray(Mode.SPRAY_PLAYER, SPRAY_TIME_PLAYER);
                } else if (++this.modeTicks > 160) {
                    // 一直够不着玩家：先放弃，过几秒再说
                    this.mode = Mode.NONE;
                    this.playerCooldown = 60;
                    this.nearTicks = 0;
                }
            }
        } else if (this.mode == Mode.RETURN) {
            if (this.distanceToTargetSq() < 0.25D) {
                this.snapToTarget();
                this.mode = Mode.NONE;
            } else if (++this.modeTicks > 300) {
                // 实在回不去：只好落下来
                this.mode = Mode.NONE;
            }
        }

        this.setSpraying(this.mode == Mode.SPRAY || this.mode == Mode.SPRAY_PLAYER);
        this.setFacingCamera(this.mode == Mode.CHASE || this.mode == Mode.SPRAY_PLAYER);
        this.setFlopping(this.mode == Mode.NONE && !this.isInWater());
        this.setBusy(this.mode != Mode.NONE);
    }

    /** 脚下这一列往下 16 格以内有没有水。 */
    private boolean hasWaterBelow() {
        BlockPos pos = this.blockPosition();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= 16; i++) {
            if (this.level().getFluidState(cursor.set(pos.getX(), pos.getY() - i, pos.getZ())).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** 洒水时给附近 3 格内的玩家加增益：幸运、抗性提升、生命恢复、伤害吸收，持续 5 秒（洒水期间会一直刷新）。 */
    private void giveBuffs(ServerLevel level) {
        for (Player player : level.players()) {
            if (player.isSpectator() || player.distanceToSqr(this.getX(), this.getY(), this.getZ()) > 3.0D * 3.0D) {
                continue;
            }
            applySprayBuffs(player);
        }
    }

    /** 洒水的增益（大丑鱼实体和戴在头上的大丑鱼玩偶共用）：幸运、抗性提升、生命恢复、伤害吸收，各 5 秒。 */
    public static void applySprayBuffs(Player player) {
        buff(player, MobEffects.LUCK);
        buff(player, MobEffects.DAMAGE_RESISTANCE);
        buff(player, MobEffects.REGENERATION);
        buff(player, MobEffects.ABSORPTION);
    }

    private static void buff(Player player, Holder<MobEffect> effect) {
        // 玩家身上已经有更强或更久的同类效果时不要去覆盖（免得把别人给的长时间增益缩短成 5 秒）
        MobEffectInstance current = player.getEffect(effect);
        if (current != null && (current.getAmplifier() > 0 || current.getDuration() > BUFF_TICKS)) {
            return;
        }
        player.addEffect(new MobEffectInstance(effect, BUFF_TICKS, 0, false, true));
    }

    private static final int BUFF_TICKS = 100;

    /** 开始洒水：进入对应的洒水状态，放一声下雨的音效。 */
    private void startSpray(Mode sprayMode, int ticks) {
        this.mode = sprayMode;
        this.sprayTicks = ticks;
        this.setSpraying(true);
        this.playRainSound();
    }

    private void playRainSound() {
        this.playSound(SoundEvents.WEATHER_RAIN, 0.35F, 1.0F + (this.random.nextFloat() - 0.5F) * 0.2F);
    }

    /** 洒水：从身体下面撒水滴和雨丝、溅起水花，像下了一场小雨。对附近的玩家强制发送，粒子设成"最少"也能看到。 */
    private void spray(ServerLevel level) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        List<ServerPlayer> viewers = viewersNear(level, x, y, z);
        if (viewers.isEmpty()) {
            return;
        }
        rain(viewers, ParticleTypes.FALLING_WATER, x, y + 0.1D, z, 3, 0.5D, 0.05D, 0.5D, 0.3D);
        rain(viewers, ParticleTypes.RAIN, x, y + 0.2D, z, 2, 0.6D, 0.1D, 0.6D, 0.0D);
        if (this.tickCount % 4 == 0) {
            // 水花：落点溅起的小水花
            rain(viewers, ParticleTypes.SPLASH, x, y - 0.6D, z, 3, 0.5D, 0.1D, 0.5D, 0.0D);
        }
    }

    /** 附近 32 格内能看到粒子的玩家（只找一次，这一小段洒水的几种粒子共用）。 */
    private static List<ServerPlayer> viewersNear(ServerLevel level, double x, double y, double z) {
        List<ServerPlayer> viewers = new ArrayList<>();
        double range = 32.0D * 32.0D;
        for (Player player : level.players()) {
            if (player instanceof ServerPlayer serverPlayer && player.distanceToSqr(x, y, z) <= range) {
                viewers.add(serverPlayer);
            }
        }
        return viewers;
    }

    /** 给这些玩家发粒子，忽略"粒子效果：最少"的设置。 */
    private static void rain(List<ServerPlayer> viewers, ParticleOptions type, double x, double y, double z,
                             int count, double xd, double yd, double zd, double speed) {
        for (ServerPlayer viewer : viewers) {
            viewer.serverLevel().sendParticles(viewer, type, true, x, y, z, count, xd, yd, zd, speed);
        }
    }

    /**
     * 离开水面、飘在空中或者洒水的时候，暂停鱼的 AI（不让它自己游走），
     * 由 {@link #travelToTarget()} 负责移动。回到水里以后再恢复。
     */
    private void setBusy(boolean busy) {
        if (busy == this.busy) {
            return;
        }
        this.busy = busy;
        if (busy) {
            this.getNavigation().stop();
            this.goalSelector.disableControlFlag(Goal.Flag.MOVE);
        } else {
            this.goalSelector.enableControlFlag(Goal.Flag.MOVE);
        }
    }

    /** 浮向水面 / 飘向玩家时的移动方式：不受重力，直接朝着目标点飘。 */
    private void travelToTarget() {
        if (this.mode == Mode.SPRAY) {
            // 水面上方：停在原地洒水
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        double dx = this.targetX - this.getX();
        double dy = this.targetY - this.getY();
        double dz = this.targetZ - this.getZ();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0E-4D) {
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        double speed = switch (this.mode) {
            case RISE -> RISE_SPEED;
            case SPRAY_PLAYER -> FOLLOW_SPEED;
            default -> CHASE_SPEED;
        };
        Vec3 motion = dist <= speed
                ? new Vec3(dx, dy, dz)
                : new Vec3(dx / dist * speed, dy / dist * speed, dz / dist * speed);
        this.setDeltaMovement(motion);
        this.move(MoverType.SELF, motion);
        if (motion.horizontalDistanceSqr() > 1.0E-7D) {
            float yaw = (float) (Mth.atan2(motion.z, motion.x) * 180.0F / (float) Math.PI) - 90.0F;
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
    }

    private void snapToTarget() {
        this.setPos(this.targetX, this.targetY, this.targetZ);
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** 离目标位置的距离的平方。 */
    private double distanceToTargetSq() {
        double dx = this.targetX - this.getX();
        double dy = this.targetY - this.getY();
        double dz = this.targetZ - this.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    @Nullable
    private Player nearestPlayer(double range) {
        Player best = null;
        double bestDist = range * range;
        for (Player player : this.level().players()) {
            if (player.isSpectator() || !player.isAlive()) {
                continue;
            }
            double dist = player.distanceToSqr(this.getX(), this.getY(), this.getZ());
            if (dist <= bestDist) {
                bestDist = dist;
                best = player;
            }
        }
        return best;
    }

    /**
     * 丑鱼所在这一列的水面高度（最上面那格水的上一格）；
     * 附近没有水（比如被人带上岸了）时返回 NaN。
     */
    private double waterSurfaceY() {
        Level level = this.level();
        BlockPos.MutableBlockPos cursor = this.blockPosition().mutable();
        int steps = 0;
        // 它可能正贴着水面游，脚下几格才是水，所以往下找一找
        while (!level.getFluidState(cursor).is(FluidTags.WATER)) {
            if (steps++ >= 4) {
                return Double.NaN;
            }
            cursor.move(Direction.DOWN);
        }
        int top = cursor.getY();
        while (top < level.getMaxBuildHeight()
                && level.getFluidState(cursor.setY(top)).is(FluidTags.WATER)) {
            top++;
        }
        return top;
    }

    /** 和原版鱼一样的游动控制：在水里朝目标方向摆尾。 */
    static class FishMoveControl extends MoveControl {
        private final UglyFish fish;

        FishMoveControl(UglyFish fish) {
            super(fish);
            this.fish = fish;
        }

        @Override
        public void tick() {
            if (this.fish.isEyeInFluid(FluidTags.WATER)) {
                this.fish.setDeltaMovement(this.fish.getDeltaMovement().add(0.0D, 0.005D, 0.0D));
            }

            if (this.operation == MoveControl.Operation.MOVE_TO && !this.fish.getNavigation().isDone()) {
                float f = (float) (this.speedModifier * this.fish.getAttributeValue(Attributes.MOVEMENT_SPEED));
                this.fish.setSpeed(Mth.lerp(0.125F, this.fish.getSpeed(), f));
                double d0 = this.wantedX - this.fish.getX();
                double d1 = this.wantedY - this.fish.getY();
                double d2 = this.wantedZ - this.fish.getZ();
                if (d1 != 0.0D) {
                    double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
                    this.fish.setDeltaMovement(this.fish.getDeltaMovement().add(0.0D, (double) this.fish.getSpeed() * (d1 / d3) * 0.1D, 0.0D));
                }

                if (d0 != 0.0D || d2 != 0.0D) {
                    float f1 = (float) (Mth.atan2(d2, d0) * 180.0F / (float) Math.PI) - 90.0F;
                    this.fish.setYRot(this.rotlerp(this.fish.getYRot(), f1, 90.0F));
                    this.fish.yBodyRot = this.fish.getYRot();
                }
            } else {
                this.fish.setSpeed(0.0F);
            }
        }
    }
}