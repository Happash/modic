package com.lamplighter.event;

import com.lamplighter.Config;
import com.lamplighter.LamplighterMod;
import com.lamplighter.entity.LamplighterEntity;
import com.lamplighter.registry.ModEntities;
import com.lamplighter.registry.ModItems;
import com.lamplighter.util.SaltTorchZone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Server-side gameplay glue:
 * - organic spawning of The Lamplighter in deep, dark caves for survival players;
 * - adding the diary pages to vanilla mine shafts / dungeon chest loot.
 */
@Mod.EventBusSubscriber(modid = LamplighterMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModForgeEvents {
    private static final int REQUIRED_AIR_BLOCKS = 4; // entity is 3.2 blocks tall
    private static final int MAX_LIGHT_FOR_SPAWN = 4;
    private static final double PLAYER_SAFE_SPAWN_DISTANCE = 10.0D;

    private ModForgeEvents() {
    }

    // ---------------------------------------------------------------------
    // Natural spawning
    // ---------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        int interval = Config.SPAWN_CHECK_INTERVAL_TICKS.get();
        if (interval <= 0 || level.getGameTime() % interval != 0L) {
            return;
        }
        attemptNaturalSpawn(player);
    }

    /**
     * One natural-spawn roll for the given survival player. Also used by the integration self-test.
     */
    public static boolean attemptNaturalSpawn(ServerPlayer player) {
        if (!Config.ENABLE_NATURAL_SPAWNING.get()) {
            return false;
        }
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (player.getY() > Config.MAX_SPAWN_Y.get()) {
            return false;
        }
        if (level.getMaxLocalRawBrightness(player.blockPosition()) > MAX_LIGHT_FOR_SPAWN) {
            return false;
        }
        if (SaltTorchZone.isProtected(level, player.blockPosition(), Config.SALT_TORCH_SAFE_RADIUS.get())) {
            return false;
        }

        int maxNearby = Config.MAX_LAMPLIGHTERS_NEARBY.get();
        List<LamplighterEntity> nearby = level.getEntitiesOfClass(
                LamplighterEntity.class, player.getBoundingBox().inflate(48.0D));
        if (nearby.size() >= maxNearby) {
            return false;
        }
        if (level.random.nextDouble() > Config.SPAWN_CHANCE.get()) {
            return false;
        }
        return trySpawnNearPlayer(level, player);
    }

    private static boolean trySpawnNearPlayer(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.random;
        int minDistance = Config.SPAWN_MIN_DISTANCE.get();
        int maxDistance = Math.max(minDistance + 1, Config.SPAWN_MAX_DISTANCE.get());
        int maxY = Config.MAX_SPAWN_Y.get();
        int minY = level.getMinBuildHeight() + 1;
        int topY = Math.min(maxY, level.getMaxBuildHeight() - REQUIRED_AIR_BLOCKS - 1);
        int saltRadius = Config.SALT_TORCH_SAFE_RADIUS.get();
        BlockPos playerPos = player.blockPosition();

        for (int attempt = 0; attempt < 32; attempt++) {
            double angle = random.nextDouble() * (Math.PI * 2.0D);
            double distance = minDistance + random.nextDouble() * (maxDistance - minDistance);
            int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
            int startY = Mth.clamp(playerPos.getY() + random.nextInt(13) - 6, minY, topY);

            for (int y = Math.min(topY, startY + 6); y >= Math.max(minY, startY - 10); y--) {
                BlockPos floorPos = new BlockPos(x, y - 1, z);
                BlockPos spawnPos = floorPos.above();
                if (spawnPos.getY() > topY) {
                    continue;
                }
                if (!isValidSpawnPosition(level, floorPos, spawnPos, player, saltRadius)) {
                    continue;
                }
                if (!isClearOfPlayers(level, spawnPos)) {
                    continue;
                }

                LamplighterEntity entity = ModEntities.LAMPLIGHTER.get().create(level);
                if (entity == null) {
                    return false;
                }
                entity.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D,
                        random.nextFloat() * 360.0F, 0.0F);
                entity.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnPos),
                        MobSpawnType.NATURAL, null, null);
                if (!level.noCollision(entity)) {
                    continue;
                }
                return level.addFreshEntity(entity);
            }
        }
        return false;
    }

    private static boolean isValidSpawnPosition(ServerLevel level, BlockPos floorPos, BlockPos spawnPos,
                                                ServerPlayer player, int saltRadius) {
        BlockState floor = level.getBlockState(floorPos);
        if (!floor.isFaceSturdy(level, floorPos, Direction.UP) || floor.is(Blocks.BEDROCK)) {
            return false;
        }
        for (int i = 0; i < REQUIRED_AIR_BLOCKS; i++) {
            if (!level.isEmptyBlock(spawnPos.above(i))) {
                return false;
            }
        }
        if (level.getMaxLocalRawBrightness(spawnPos) > MAX_LIGHT_FOR_SPAWN) {
            return false;
        }
        if (SaltTorchZone.isProtected(level, spawnPos, saltRadius)) {
            return false;
        }
        // Never pop into view: the entity should appear from darkness or behind a corner.
        Vec3 sample = new Vec3(spawnPos.getX() + 0.5D, spawnPos.getY() + 1.6D, spawnPos.getZ() + 0.5D);
        return level.clip(new ClipContext(
                player.getEyePosition(), sample,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType()
                != HitResult.Type.MISS;
    }

    private static boolean isClearOfPlayers(ServerLevel level, BlockPos spawnPos) {
        Vec3 center = new Vec3(spawnPos.getX() + 0.5D, spawnPos.getY() + 0.5D, spawnPos.getZ() + 0.5D);
        double minSqr = PLAYER_SAFE_SPAWN_DISTANCE * PLAYER_SAFE_SPAWN_DISTANCE;
        for (Player player : level.players()) {
            if (player.distanceToSqr(center) < minSqr) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------
    // Chest loot: diary pages
    // ---------------------------------------------------------------------

    @SubscribeEvent
    public static void onLootTableLoad(LootTableLoadEvent event) {
        if (!Config.LORE_PAGES_IN_CHESTS.get()) {
            return;
        }
        String name = event.getName().toString();
        if ("minecraft:chests/abandoned_mineshaft".equals(name)) {
            event.getTable().addPool(buildLorePool(6));
        } else if ("minecraft:chests/simple_dungeon".equals(name)) {
            event.getTable().addPool(buildLorePool(12));
        }
    }

    /**
     * One roll: either one of the three diary pages (weight 1 each) or nothing (weight {@code emptyWeight}).
     * E.g. emptyWeight=6 gives 3/9 = 33% chance for a page in an abandoned mineshaft chest.
     */
    private static LootPool buildLorePool(int emptyWeight) {
        return LootPool.lootPool()
                .name("lamplighter_lore")
                .setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(ModItems.DIARY_PAGE_1.get()).setWeight(1).setQuality(2))
                .add(LootItem.lootTableItem(ModItems.DIARY_PAGE_2.get()).setWeight(1).setQuality(2))
                .add(LootItem.lootTableItem(ModItems.DIARY_PAGE_3.get()).setWeight(1).setQuality(2))
                .add(EmptyLootItem.emptyItem().setWeight(emptyWeight))
                .build();
    }
}
