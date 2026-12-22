package com.lamplighter.entity.goal;

import com.lamplighter.Config;
import com.lamplighter.entity.LamplighterEntity;
import com.lamplighter.registry.ModBlocks;
import com.lamplighter.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Stalk phase sub-behaviour: walk to the nearest ordinary torch, snuff it out,
 * steal its light and sometimes leave a False Lantern lure behind.
 */
public class LamplighterExtinguishTorchGoal extends Goal {
    private static final int MAX_TRAVEL_TICKS = 240; // 12 seconds to reach a torch
    private static final int SNUFF_DISTANCE_SQR = 6; // ~2.45 blocks

    private final LamplighterEntity mob;
    private BlockPos torchPos;
    private int cooldown = 0;
    private int searchCooldown = 0;
    private int travelTicks = 0;

    public LamplighterExtinguishTorchGoal(LamplighterEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!Config.ALLOW_EXTINGUISH_TORCHES.get() || mob.isFrozen() || mob.isStunned()
                || mob.getPhase() == LamplighterEntity.PHASE_HUNT || mob.getTarget() != null) {
            return false;
        }
        if (mob.isNearSaltTorch(mob.blockPosition())) {
            return false;
        }
        if (cooldown > 0) {
            cooldown--;
            return false;
        }
        if (searchCooldown > 0) {
            searchCooldown--;
            return false;
        }
        this.torchPos = findNearestTorch();
        if (this.torchPos == null) {
            searchCooldown = 20;
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        this.travelTicks = 0;
        mob.setPhase(LamplighterEntity.PHASE_EXTINGUISH);
    }

    @Override
    public boolean canContinueToUse() {
        return torchPos != null
                && travelTicks < MAX_TRAVEL_TICKS
                && !mob.isFrozen()
                && !mob.isStunned()
                && mob.getPhase() == LamplighterEntity.PHASE_EXTINGUISH
                && !mob.isNearSaltTorch(mob.blockPosition())
                && mob.level().getBlockState(torchPos).is(Blocks.TORCH);
    }

    @Override
    public void stop() {
        this.torchPos = null;
        if (mob.getPhase() == LamplighterEntity.PHASE_EXTINGUISH) {
            mob.setPhase(LamplighterEntity.PHASE_STALK);
        }
        if (cooldown <= 0) {
            cooldown = 40;
        }
    }

    @Override
    public void tick() {
        if (torchPos == null) return;
        travelTicks++;
        mob.getNavigation().moveTo(torchPos.getX() + 0.5D, torchPos.getY(), torchPos.getZ() + 0.5D, 0.95D);

        Vec3 center = Vec3.atCenterOf(torchPos);
        if (mob.distanceToSqr(center.x, center.y, center.z) <= SNUFF_DISTANCE_SQR) {
            snuffTorch();
        }
    }

    private void snuffTorch() {
        if (torchPos == null || !mob.level().getBlockState(torchPos).is(Blocks.TORCH)) {
            this.torchPos = null;
            this.cooldown = 40;
            return;
        }
        BlockPos snuffedPos = torchPos;
        mob.level().setBlock(snuffedPos, ModBlocks.EXTINGUISHED_TORCH.get().defaultBlockState(), 3);
        mob.level().playSound(null, snuffedPos, ModSounds.TORCH_SNUFF.get(), SoundSource.HOSTILE, 1.0F, 0.9F);
        mob.addStolenLight();

        // Occasionally leave a False Lantern lure behind
        if (Config.ALLOW_FALSE_LANTERNS.get()
                && mob.getRandom().nextDouble() < Config.FALSE_LANTERN_CHANCE.get()) {
            BlockPos lurePos = snuffedPos.offset(mob.getRandom().nextInt(3) - 1, 0, mob.getRandom().nextInt(3) - 1);
            if (mob.level().isEmptyBlock(lurePos) && !mob.level().isEmptyBlock(lurePos.below())
                    && !mob.isNearSaltTorch(lurePos)) {
                mob.level().setBlock(lurePos, ModBlocks.FALSE_LANTERN.get().defaultBlockState(), 3);
            }
        }

        mob.getNavigation().stop();
        this.torchPos = null;
        this.cooldown = 160;
        mob.setPhase(LamplighterEntity.PHASE_STALK);
    }

    private BlockPos findNearestTorch() {
        int radius = Config.EXTINGUISH_RADIUS.get();
        BlockPos origin = mob.blockPosition();
        BlockPos nearest = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!mob.level().getBlockState(cursor).is(Blocks.TORCH)) {
                        continue;
                    }
                    double distance = cursor.distSqr(origin);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        nearest = cursor.immutable();
                    }
                }
            }
        }
        return nearest;
    }
}
