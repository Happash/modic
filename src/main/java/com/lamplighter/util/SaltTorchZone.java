package com.lamplighter.util;

import com.lamplighter.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Shared helper for the protective zone around placed Salt Torches.
 */
public final class SaltTorchZone {
    private SaltTorchZone() {
    }

    /**
     * Finds the closest Salt Torch within {@code radius} horizontally and from 2 blocks below
     * to 3 blocks above {@code center}.
     */
    @Nullable
    public static BlockPos findNearest(Level level, BlockPos center, int radius) {
        BlockPos nearest = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.getX() - radius, center.getY() - 2, center.getZ() - radius,
                center.getX() + radius, center.getY() + 3, center.getZ() + radius)) {
            if (level.getBlockState(pos).is(ModBlocks.SALT_TORCH.get())) {
                double distance = pos.distSqr(center);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    nearest = pos.immutable();
                }
            }
        }
        return nearest;
    }

    public static boolean isProtected(Level level, BlockPos center, int radius) {
        for (BlockPos pos : BlockPos.betweenClosed(
                center.getX() - radius, center.getY() - 2, center.getZ() - radius,
                center.getX() + radius, center.getY() + 3, center.getZ() + radius)) {
            if (level.getBlockState(pos).is(ModBlocks.SALT_TORCH.get())) {
                return true;
            }
        }
        return false;
    }
}
