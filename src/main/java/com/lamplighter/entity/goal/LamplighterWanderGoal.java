package com.lamplighter.entity.goal;

import com.lamplighter.entity.LamplighterEntity;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

/**
 * Idle wandering that never fights the freeze / stun / hunt states of the entity.
 */
public class LamplighterWanderGoal extends WaterAvoidingRandomStrollGoal {
    private final LamplighterEntity lamplighter;

    public LamplighterWanderGoal(LamplighterEntity mob, double speedModifier) {
        super(mob, speedModifier);
        this.lamplighter = mob;
    }

    @Override
    public boolean canUse() {
        return canWander() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return canWander() && super.canContinueToUse();
    }

    private boolean canWander() {
        return !lamplighter.isFrozen()
                && !lamplighter.isStunned()
                && lamplighter.getPhase() == LamplighterEntity.PHASE_STALK
                && lamplighter.getTarget() == null
                && !lamplighter.isNearSaltTorch(lamplighter.blockPosition());
    }
}
