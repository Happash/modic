package com.lamplighter.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Protective torch: pale, sputtering flame with white salt embers.
 * The protection logic itself lives in {@code SaltTorchZone} and the entity AI.
 */
public class SaltTorchBlock extends TorchBlock {
    public SaltTorchBlock(Properties properties) {
        super(properties, ParticleTypes.FLAME);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.72D;
        double z = pos.getZ() + 0.5D;

        // Pale, sputtering flame.
        if (random.nextFloat() < 0.55F) {
            level.addParticle(ParticleTypes.FLAME,
                    x + (random.nextDouble() - 0.5D) * 0.16D, y, z + (random.nextDouble() - 0.5D) * 0.16D,
                    0.0D, 0.006D, 0.0D);
        }
        // Fine white embers from the halite crystals.
        if (random.nextFloat() < 0.16F) {
            level.addParticle(ParticleTypes.END_ROD,
                    x + (random.nextDouble() - 0.5D) * 0.34D, y - 0.15D + random.nextDouble() * 0.25D,
                    z + (random.nextDouble() - 0.5D) * 0.34D,
                    0.0D, 0.012D, 0.0D);
        }
        if (random.nextFloat() < 0.20F) {
            level.addParticle(ParticleTypes.WHITE_ASH,
                    x + (random.nextDouble() - 0.5D) * 0.30D, y - 0.25D + random.nextDouble() * 0.2D,
                    z + (random.nextDouble() - 0.5D) * 0.30D,
                    0.0D, 0.008D, 0.0D);
        }
    }
}
