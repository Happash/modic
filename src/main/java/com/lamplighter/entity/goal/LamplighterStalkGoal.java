package com.lamplighter.entity.goal;

import com.lamplighter.entity.LamplighterEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

public class LamplighterStalkGoal extends Goal {
    private static final double APPROACH_DISTANCE = 14.0D;
    private static final double STOP_DISTANCE = 8.0D;

    private final LamplighterEntity mob;
    private Player target;

    public LamplighterStalkGoal(LamplighterEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (mob.isFrozen() || mob.isStunned() || mob.getPhase() == LamplighterEntity.PHASE_HUNT
                || mob.isNearSaltTorch(mob.blockPosition())) {
            return false;
        }
        this.target = mob.level().getNearestPlayer(mob, 28.0D);
        return this.target != null && this.target.isAlive()
                && !this.target.isCreative() && !this.target.isSpectator();
    }

    @Override
    public void tick() {
        if (target == null) return;
        mob.getLookControl().setLookAt(target, 15.0F, 15.0F);
        if (mob.isNearSaltTorch(target.blockPosition())) {
            // The player is standing in a salt-protected pocket: watch, but never approach.
            mob.getNavigation().stop();
            return;
        }
        double distance = mob.distanceTo(target);
        if (distance > APPROACH_DISTANCE && !mob.isPlayerLookingAtMe(target)) {
            mob.getNavigation().moveTo(target, 0.85D);
        } else if (distance < STOP_DISTANCE) {
            mob.getNavigation().stop();
        }
    }
}
