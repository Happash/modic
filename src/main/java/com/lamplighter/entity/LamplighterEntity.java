package com.lamplighter.entity;

import com.lamplighter.Config;
import com.lamplighter.entity.goal.LamplighterExtinguishTorchGoal;
import com.lamplighter.entity.goal.LamplighterHuntGoal;
import com.lamplighter.entity.goal.LamplighterStalkGoal;
import com.lamplighter.entity.goal.LamplighterWanderGoal;
import com.lamplighter.registry.ModSounds;
import com.lamplighter.util.SaltTorchZone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class LamplighterEntity extends Monster implements GeoEntity {
    /** Wanders, watches the player, freezes under a distant stare. */
    public static final int PHASE_STALK = 0;
    /** Walks to a torch and snuffs it out (may leave a False Lantern lure). */
    public static final int PHASE_EXTINGUISH = 1;
    /** Actively chases and attacks the player. */
    public static final int PHASE_HUNT = 3;

    private static final double FREEZE_DISTANCE = 6.5D;
    private static final int CLOSE_STARE_HUNT_TICKS = 50;

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(LamplighterEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STOLEN_LIGHT =
            SynchedEntityData.defineId(LamplighterEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FROZEN =
            SynchedEntityData.defineId(LamplighterEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().thenLoop("animation.lamplighter.idle");
    private static final RawAnimation WALK_ANIM = RawAnimation.begin().thenLoop("animation.lamplighter.walk");
    private static final RawAnimation FREEZE_ANIM = RawAnimation.begin().thenLoop("animation.lamplighter.freeze");
    private static final RawAnimation HUNT_ANIM = RawAnimation.begin().thenLoop("animation.lamplighter.hunt");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int stunTicks = 0;
    private int stareTicks = 0;
    private int huntCooldown = 0;

    public LamplighterEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 40;
        this.setMaxUpStep(1.25F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 90.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.FOLLOW_RANGE, 36.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_PHASE, PHASE_STALK);
        this.entityData.define(DATA_STOLEN_LIGHT, 0);
        this.entityData.define(DATA_FROZEN, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new LamplighterHuntGoal(this));
        this.goalSelector.addGoal(2, new LamplighterExtinguishTorchGoal(this));
        this.goalSelector.addGoal(3, new LamplighterStalkGoal(this));
        this.goalSelector.addGoal(5, new LamplighterWanderGoal(this, 0.7D));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
    }

    public int getStolenLight() {
        return this.entityData.get(DATA_STOLEN_LIGHT);
    }

    public void addStolenLight() {
        this.entityData.set(DATA_STOLEN_LIGHT, Math.min(12, getStolenLight() + 1));
    }

    public boolean isFrozen() {
        return this.entityData.get(DATA_FROZEN);
    }

    public void setFrozen(boolean frozen) {
        this.entityData.set(DATA_FROZEN, frozen);
    }

    public boolean isStunned() {
        return this.stunTicks > 0;
    }

    /**
     * Starts (or switches) the hunt. Idempotent while already hunting the same target,
     * so it is safe to call every tick from the AI loop.
     */
    public void triggerHunt(LivingEntity target) {
        if (this.isStunned() || this.huntCooldown > 0) return;
        if (target == null || !target.isAlive()) return;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return;
        if (isNearSaltTorch(target.blockPosition())) return;

        boolean alreadyHuntingTarget = this.getPhase() == PHASE_HUNT && this.getTarget() == target;
        this.setPhase(PHASE_HUNT);
        this.setTarget(target);
        this.setFrozen(false);
        this.stareTicks = 0;
        if (!alreadyHuntingTarget) {
            this.playSound(ModSounds.ENTITY_HUNT.get(), 1.6F, 0.85F);
        }
    }

    public void stopHunting() {
        if (this.getPhase() == PHASE_HUNT) {
            this.setPhase(PHASE_STALK);
        }
        this.setTarget(null);
        this.setFrozen(false);
    }

    public void stunByBell(Player player, int durationTicks) {
        this.stunTicks = durationTicks;
        this.huntCooldown = durationTicks + 100;
        this.stareTicks = 0;
        this.setPhase(PHASE_STALK);
        this.setTarget(null);
        this.setFrozen(true);

        // Push back away from the bell sound
        Vec3 away = this.position().subtract(player.position());
        if (away.lengthSqr() > 1.0E-4D) {
            away = away.normalize().scale(0.85D);
            this.setDeltaMovement(away.x, 0.2D, away.z);
        }
    }

    public boolean isNearSaltTorch(BlockPos pos) {
        return SaltTorchZone.isProtected(this.level(), pos, Config.SALT_TORCH_SAFE_RADIUS.get());
    }

    public boolean isPlayerLookingAtMe(Player player) {
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 toEntity = new Vec3(
                this.getX() - player.getX(),
                this.getEyeY() - player.getEyeY(),
                this.getZ() - player.getZ()
        );
        double dist = toEntity.length();
        if (dist < 1.0E-4D) return true;
        double tolerance = 1.0D - 0.08D / Math.max(dist * 0.15D, 0.5D);
        return look.dot(toEntity.normalize()) > tolerance && player.hasLineOfSight(this);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !this.level().isClientSide && source.getEntity() instanceof Player player
                && !player.isCreative() && !player.isSpectator()) {
            triggerHunt(player);
        }
        return hurt;
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide) {
            spawnAmbientParticles();
            return;
        }

        if (this.stunTicks > 0) {
            this.stunTicks--;
            this.getNavigation().stop();
            return;
        }
        if (this.huntCooldown > 0) {
            this.huntCooldown--;
        }

        // Salt torches burn the entity's resolve: leave the protected zone and drop the chase.
        BlockPos nearestSaltTorch = SaltTorchZone.findNearest(
                this.level(), this.blockPosition(), Config.SALT_TORCH_SAFE_RADIUS.get());
        if (nearestSaltTorch != null) {
            if (this.getPhase() != PHASE_STALK || this.getTarget() != null) {
                this.setPhase(PHASE_STALK);
                this.setTarget(null);
            }
            this.setFrozen(false);
            Vec3 away = this.position().subtract(Vec3.atCenterOf(nearestSaltTorch));
            away = new Vec3(away.x, 0.0D, away.z);
            if (away.lengthSqr() > 1.0E-4D) {
                away = away.normalize().scale(8.0D);
                this.getNavigation().moveTo(this.getX() + away.x, this.getY(), this.getZ() + away.z, 1.15D);
            }
        } else {
            updateStalkingAndHunting();
        }

        if (this.getPhase() == PHASE_HUNT && this.getTarget() != null
                && this.distanceTo(this.getTarget()) < 12.0F) {
            this.getTarget().addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
        }

        if (this.getPhase() == PHASE_HUNT && this.getTarget() != null
                && isNearSaltTorch(this.getTarget().blockPosition())) {
            stopHunting();
        }
    }

    private void updateStalkingAndHunting() {
        Player nearest = this.level().getNearestPlayer(this, 24.0D);
        if (nearest == null || !nearest.isAlive() || nearest.isCreative() || nearest.isSpectator()) {
            this.setFrozen(false);
            if (this.stareTicks > 0) {
                this.stareTicks--;
            }
            if (this.getPhase() == PHASE_HUNT) {
                stopHunting();
            }
            return;
        }

        double distance = this.distanceTo(nearest);
        boolean lookedAt = isPlayerLookingAtMe(nearest);
        boolean playerProtected = isNearSaltTorch(nearest.blockPosition());

        if (this.getPhase() == PHASE_HUNT) {
            this.setFrozen(false);
        } else if (lookedAt && distance > FREEZE_DISTANCE) {
            // Watching from a safe distance pins the entity in place for as long as you keep looking.
            this.setFrozen(true);
            this.getNavigation().stop();
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            this.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
            if (this.stareTicks > 0) {
                this.stareTicks = Math.max(0, this.stareTicks - 2);
            }
        } else {
            this.setFrozen(false);
            if (lookedAt && distance <= FREEZE_DISTANCE) {
                // Staring at it point-blank provokes an attack.
                this.stareTicks++;
            } else if (this.stareTicks > 0) {
                this.stareTicks--;
            }
        }

        int lightLevel = this.level().getMaxLocalRawBrightness(nearest.blockPosition());
        boolean shouldHunt = !playerProtected
                && (this.stareTicks > CLOSE_STARE_HUNT_TICKS || (lightLevel <= 2 && distance < 9.0D));
        if (shouldHunt) {
            triggerHunt(nearest);
        }
    }

    private void spawnAmbientParticles() {
        // Subtle soot / stolen cyan light particles from the exposed ribcage
        if (this.random.nextFloat() < 0.25F) {
            this.level().addParticle(
                    this.getStolenLight() > 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMOKE,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.45D,
                    this.getY() + 1.55D + (this.random.nextDouble() - 0.5D) * 0.3D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.45D,
                    0.0D, 0.01D, 0.0D
            );
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(ModSounds.ENTITY_STEP.get(), 0.7F, 0.8F + this.random.nextFloat() * 0.2F);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.ENTITY_HUM.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.LANTERN_CLICK.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.TORCH_SNUFF.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", getPhase());
        tag.putInt("StolenLight", getStolenLight());
        tag.putInt("StunTicks", this.stunTicks);
        tag.putInt("HuntCooldown", this.huntCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPhase(tag.getInt("Phase"));
        this.entityData.set(DATA_STOLEN_LIGHT, tag.getInt("StolenLight"));
        this.stunTicks = Math.max(0, tag.getInt("StunTicks"));
        this.huntCooldown = Math.max(0, tag.getInt("HuntCooldown"));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_controller", 4, state -> {
            if (this.isFrozen()) {
                return state.setAndContinue(FREEZE_ANIM);
            }
            if (this.getPhase() == PHASE_HUNT && state.isMoving()) {
                return state.setAndContinue(HUNT_ANIM);
            }
            if (state.isMoving()) {
                return state.setAndContinue(WALK_ANIM);
            }
            return state.setAndContinue(IDLE_ANIM);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
