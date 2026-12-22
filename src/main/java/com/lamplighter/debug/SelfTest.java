package com.lamplighter.debug;

import com.lamplighter.Config;
import com.lamplighter.LamplighterMod;
import com.lamplighter.block.FalseLanternBlock;
import com.lamplighter.entity.LamplighterEntity;
import com.lamplighter.event.ModForgeEvents;
import com.lamplighter.registry.ModBlocks;
import com.lamplighter.registry.ModEntities;
import com.lamplighter.registry.ModItems;
import com.lamplighter.util.SaltTorchZone;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * TEMPORARY integration harness (removed before release). Run via /lamplighter_selftest run <scenario>.
 */
@Mod.EventBusSubscriber(modid = LamplighterMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SelfTest {
    private static final int CHAMBER_MIN = 200;
    private static final int CHAMBER_MAX = 245;
    private static final int FLOOR_Y = -60;
    private static final int ROOF_Y = -55;
    private static final double FEET_Y = -59.0D;
    private static final double CX = 220.5D;
    private static final double CZ = 220.5D;

    private static Field playersField;
    private static ServerLevel level;
    private static TestPlayer fake;
    private static LamplighterEntity entity;
    private static String scenario;
    private static int tick;
    private static boolean bellRung;

    private SelfTest() {
    }

    /** FakePlayer is invulnerable by design; this variant lets melee damage land and records it. */
    private static final class TestPlayer extends FakePlayer {
        private float damageTaken;
        private int hits;

        private TestPlayer(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override
        public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
            return false;
        }

        @Override
        public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
            boolean result = super.hurt(source, amount);
            if (result) {
                this.damageTaken += amount;
                this.hits++;
            }
            return result;
        }
    }

    private static Field playersField() throws Exception {
        if (playersField == null) {
            for (String name : new String[]{"players", "f_143244_"}) {
                try {
                    Field f = ServerLevel.class.getDeclaredField(name);
                    f.setAccessible(true);
                    if (List.class.isAssignableFrom(f.getType())) {
                        playersField = f;
                        break;
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }
            if (playersField == null) {
                throw new NoSuchFieldException("ServerLevel.players");
            }
        }
        return playersField;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lamplighter_selftest")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("clear").executes(ctx -> {
                    reset();
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("selftest cleared"), false);
                    return 1;
                }))
                .then(Commands.literal("run")
                        .then(Commands.argument("scenario", StringArgumentType.word()).executes(ctx -> {
                            String name = StringArgumentType.getString(ctx, "scenario");
                            try {
                                start(ctx.getSource().getLevel(), name);
                                ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("selftest started: " + name), false);
                                return 1;
                            } catch (Exception e) {
                                LamplighterMod.LOGGER.error("SELFTEST failed to start {}", name, e);
                                return 0;
                            }
                        }))));
    }

    @SuppressWarnings("unchecked")
    private static void reset() {
        scenario = null;
        tick = 0;
        bellRung = false;
        if (level != null) {
            if (fake != null) {
                try {
                    ((List<ServerPlayer>) playersField().get(level)).remove(fake);
                } catch (Exception e) {
                    LamplighterMod.LOGGER.error("SELFTEST failed to remove fake player", e);
                }
                fake.discard();
                fake = null;
            }
            for (LamplighterEntity e : level.getEntitiesOfClass(LamplighterEntity.class,
                    new AABB(-30000000, -128, -30000000, 30000000, 512, 30000000))) {
                e.discard();
            }
            entity = null;
        }
    }

    private static void start(ServerLevel serverLevel, String name) throws Exception {
        level = serverLevel;
        reset();
        // No real players are online, so force-load every chamber chunk to keep entities ticking.
        for (int cx = CHAMBER_MIN >> 4; cx <= CHAMBER_MAX >> 4; cx++) {
            for (int cz = CHAMBER_MIN >> 4; cz <= CHAMBER_MAX >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
            }
        }
        buildChamber();
        level.setDayTime(18000L);
        fake = new TestPlayer(level, new GameProfile(UUID.randomUUID(), "LT_Test"));
        fake.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0D);
        fake.setHealth(1000.0F);
        List<ServerPlayer> players = (List<ServerPlayer>) playersField().get(level);
        players.add(fake);
        scenario = name;
        tick = 0;

        switch (name) {
            case "stare_far" -> {
                placeFake(CX, FEET_Y, 236.5D, 180.0F, -8.0F);
                spawnEntity(CX, FEET_Y, CZ);
            }
            case "stare_close" -> {
                placeFake(CX, FEET_Y, 226.5D, 180.0F, -8.0F);
                placeBlock(221, -59, 228, Blocks.GLOWSTONE);
                spawnEntity(CX, FEET_Y, CZ);
            }
            case "bell" -> {
                placeFake(CX, FEET_Y, 236.5D, 0.0F, 0.0F);
                fake.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MINERS_BELL.get()));
                spawnEntity(CX, FEET_Y, 221.5D);
            }
            case "salt" -> {
                placeFake(CX, FEET_Y, 236.5D, 180.0F, -8.0F);
                placeBlock(222, -59, 237, ModBlocks.SALT_TORCH.get());
                spawnEntity(CX, FEET_Y, 230.5D);
            }
            case "extinguish" -> {
                placeFake(CX, FEET_Y, 236.5D, 0.0F, 0.0F);
                placeBlock(222, -59, 220, Blocks.TORCH);
                placeBlock(218, -59, 221, Blocks.TORCH);
                placeBlock(221, -59, 218, Blocks.TORCH);
                spawnEntity(CX, FEET_Y, 221.5D);
            }
            case "false_lantern" -> {
                placeFake(CX, FEET_Y, 232.0D, 0.0F, 0.0F);
                placeBlock(221, -59, 230, ModBlocks.FALSE_LANTERN.get());
                spawnEntity(CX, FEET_Y, 219.5D);
            }
            case "natural_spawn" -> {
                // Partition the chamber so roughly half of the ring around the player is out of sight.
                for (int z = CHAMBER_MIN; z <= CHAMBER_MAX; z++) {
                    for (int y = FLOOR_Y + 1; y <= ROOF_Y - 1; y++) {
                        placeBlock(214, y, z, Blocks.STONE);
                    }
                }
                placeFake(CX, FEET_Y, CZ, 180.0F, 0.0F);
            }
            default -> throw new IllegalArgumentException("unknown scenario " + name);
        }
        log("SETUP " + state() + " lightAtFake=" + level.getMaxLocalRawBrightness(fake.blockPosition()));
    }

    @SuppressWarnings("unchecked")
    private static void buildChamber() {
        for (int x = CHAMBER_MIN; x <= CHAMBER_MAX; x++) {
            for (int z = CHAMBER_MIN; z <= CHAMBER_MAX; z++) {
                for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 4; y++) {
                    placeBlock(x, y, z, Blocks.AIR);
                }
                placeBlock(x, FLOOR_Y, z, Blocks.STONE);
                placeBlock(x, ROOF_Y, z, Blocks.STONE);
            }
        }
    }

    private static void placeBlock(int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3);
    }

    private static void placeFake(double x, double y, double z, float yaw, float pitch) {
        fake.moveTo(x, y, z, yaw, pitch);
        fake.setYHeadRot(yaw);
        fake.setYBodyRot(yaw);
        fake.setDeltaMovement(Vec3.ZERO);
        fake.fallDistance = 0.0F;
    }

    private static LamplighterEntity spawnEntity(double x, double y, double z) {
        LamplighterEntity e = ModEntities.LAMPLIGHTER.get().create(level);
        if (e == null) throw new IllegalStateException("could not create Lamplighter");
        e.moveTo(x, y, z, 0.0F, 0.0F);
        e.setPersistenceRequired();
        level.addFreshEntity(e);
        entity = e;
        return e;
    }

    private static void log(String message) {
        LamplighterMod.LOGGER.info("SELFTEST [{}] {}", scenario, message);
    }

    private static String fmt(Vec3 p) {
        return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", p.x, p.y, p.z);
    }

    private static String state() {
        String target = entity == null || entity.getTarget() == null ? "null"
                : entity.getTarget().getName().getString() + "@" + fmt(entity.getTarget().position());
        return "tick=" + tick
                + " entity=" + (entity == null ? "null" : fmt(entity.position()))
                + " phase=" + (entity == null ? "?" : entity.getPhase())
                + " frozen=" + (entity == null ? "?" : entity.isFrozen())
                + " stunned=" + (entity == null ? "?" : entity.isStunned())
                + " target=" + target
                + " stolen=" + (entity == null ? "?" : entity.getStolenLight())
                + " fakeHealth=" + (fake == null ? "?" : fake.getHealth())
                + " damageTaken=" + (fake == null ? "?" : fake.damageTaken + "/" + fake.hits)
                + " fake=" + (fake == null ? "null" : fmt(fake.position()));
    }

    private static boolean blockIs(int x, int y, int z, Block block) {
        return level.getBlockState(new BlockPos(x, y, z)).is(block);
    }

    private static int countBlocks(Block block, int x1, int y1, int z1, int x2, int y2, int z2) {
        int count = 0;
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    if (level.getBlockState(new BlockPos(x, y, z)).is(block)) count++;
                }
            }
        }
        return count;
    }

    private static double horizontalDistanceToBlock(double x, double z, BlockPos pos) {
        double dx = x - (pos.getX() + 0.5D);
        double dz = z - (pos.getZ() + 0.5D);
        return Math.sqrt(dx * dx + dz * dz);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || scenario == null) {
            return;
        }
        tick++;
        switch (scenario) {
            case "stare_far" -> {
                if (tick == 20 && entity != null) {
                    Vec3 look = fake.getViewVector(1.0F).normalize();
                    Vec3 toEntity = new Vec3(entity.getX() - fake.getX(), entity.getEyeY() - fake.getEyeY(), entity.getZ() - fake.getZ());
                    Player nearest = level.getNearestPlayer(entity, 24.0D);
                    log("DIAG look=" + fmt(look) + " toEntityNorm=" + fmt(toEntity.normalize())
                            + " dot=" + String.format(Locale.ROOT, "%.4f", look.dot(toEntity.normalize()))
                            + " dist=" + String.format(Locale.ROOT, "%.2f", toEntity.length())
                            + " lookAt=" + entity.isPlayerLookingAtMe(fake)
                            + " hasLOS=" + fake.hasLineOfSight(entity)
                            + " nearest=" + (nearest == null ? "null" : nearest.getName().getString())
                            + " alive=" + fake.isAlive() + " spectator=" + fake.isSpectator() + " creative=" + fake.isCreative()
                            + " fakeEye=" + fmt(fake.getEyePosition()) + " entityEye=" + String.format(Locale.ROOT, "%.2f", entity.getEyeY())
                            + " fakeRot=" + fake.getYRot() + "/" + fake.getXRot() + " yHead=" + fake.getYHeadRot()
                            + " entityTickCount=" + entity.tickCount + " removed=" + entity.isRemoved());
                }
                if (tick == 60) {
                    log("CHK1 " + state() + " (expect frozen=true, phase=0, target=null)");
                } else if (tick == 120) {
                    log("CHK2 " + state() + " (expect still frozen=true, phase=0, target=null, health=1000)");
                    finish();
                }
            }
            case "stare_close" -> {
                if (tick == 60) {
                    var path = entity.getNavigation().getPath();
                    log("CHK1 " + state() + " lightAtFake=" + level.getMaxLocalRawBrightness(fake.blockPosition())
                            + " pathEnd=" + (path == null ? "null" : path.getEndNode().x + "," + path.getEndNode().y + "," + path.getEndNode().z
                            + " done=" + path.isDone() + " next=" + path.getNextNodeIndex() + "/" + path.getNodeCount())
                            + " wanted=" + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", entity.getMoveControl().getWantedX(),
                            entity.getMoveControl().getWantedY(), entity.getMoveControl().getWantedZ())
                            + " delta=" + fmt(entity.getDeltaMovement())
                            + " walkSpeed=" + String.format(Locale.ROOT, "%.4f", entity.walkAnimation.speed())
                            + " (expect phase=3 HUNT, target=fake, frozen=false)");
                } else if (tick == 74) {
                    log("DIAG74 goals=" + entity.goalSelector.getRunningGoals().map(g -> g.getGoal().getClass().getSimpleName() + ":" + g.isRunning()).toList()
                            + " canUseHunt=" + new com.lamplighter.entity.goal.LamplighterHuntGoal(entity).canUse()
                            + " distSqr=" + entity.distanceToSqr(fake.getX(), fake.getY(), fake.getZ())
                            + " perceived=" + entity.getPerceivedTargetDistanceSquareForMeleeAttack(fake)
                            + " inRange=" + entity.isWithinMeleeAttackRange(fake)
                            + " reachSqr=" + ((entity.getBbWidth() * 2.0F) * (entity.getBbWidth() * 2.0F) + fake.getBbWidth())
                            + " attackAnim=" + entity.attackAnim + " fakeHurtTime=" + fake.hurtTime + " fakeInvuln=" + fake.invulnerableTime
                            + " fakeDead=" + fake.isDeadOrDying() + " fakeHealth=" + fake.getHealth()
                            + " fakeInvulnerableTo=" + fake.isInvulnerableTo(entity.damageSources().mobAttack(entity))
                            + " fakeInvulnerableFlag=" + fake.isInvulnerable() + " canAttack=" + entity.canAttack(fake)
                            + " hasLOS=" + entity.getSensing().hasLineOfSight(fake));
                    boolean direct = entity.doHurtTarget(fake);
                    log("DIAG74 doHurtTarget=" + direct + " damageTaken=" + fake.damageTaken + " hits=" + fake.hits + " fakeHealth=" + fake.getHealth());
                } else if (tick == 100) {
                    log("CHK2 " + state() + " (expect damageTaken > 0, i.e. melee hit landed)");
                    finish();
                } else if (tick > 60 && tick % 10 == 0) {
                    var p2 = entity.getNavigation().getPath();
                    log("TRACE tick=" + tick + " pos=" + fmt(entity.position()) + " delta=" + fmt(entity.getDeltaMovement())
                            + " zza=" + entity.zza + " path=" + (p2 == null ? "null" : "next=" + p2.getNextNodeIndex() + "/" + p2.getNodeCount() + " done=" + p2.isDone())
                            + " wanted=" + String.format(Locale.ROOT, "%.2f,%.2f,%.2f", entity.getMoveControl().getWantedX(), entity.getMoveControl().getWantedY(), entity.getMoveControl().getWantedZ())
                            + " hColl=" + entity.horizontalCollision + " onGround=" + entity.onGround()
                            + " fakeBB=" + fake.getBoundingBox().minZ + ".." + fake.getBoundingBox().maxZ
                            + " entBB=" + entity.getBoundingBox().minZ + ".." + entity.getBoundingBox().maxZ
                            + " navDone=" + entity.getNavigation().isDone()
                            + " speedField=" + entity.getSpeed()
                            + " speedAttr=" + entity.getAttributeValue(Attributes.MOVEMENT_SPEED));
                    java.util.List<String> nearby = new java.util.ArrayList<>();
                    for (net.minecraft.world.entity.Entity other : level.getEntities(entity, entity.getBoundingBox().inflate(4.0D))) {
                        nearby.add(other.getType() + "@" + fmt(other.position()) + " bb=" + other.getBoundingBox());
                    }
                    log("NEARBY " + nearby);
                    Vec3 before = entity.position();
                    entity.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0.0D, 0.0D, 0.1D));
                    log("MANUALMOVE dz=" + (entity.getZ() - before.z) + " hColl=" + entity.horizontalCollision + " pos=" + fmt(entity.position()));
                }
            }
            case "bell" -> {
                if (tick == 60) {
                    log("CHK1 " + state() + " (expect phase=3 HUNT, target=fake)");
                    boolean used = ModItems.MINERS_BELL.get().use(level, fake, InteractionHand.MAIN_HAND).getResult().consumesAction();
                    ItemStack bell = fake.getItemInHand(InteractionHand.MAIN_HAND);
                    log("RANG_BELL used=" + used + " bellDamage=" + bell.getDamageValue()
                            + " cooldown=" + fake.getCooldowns().isOnCooldown(ModItems.MINERS_BELL.get()));
                    bellRung = true;
                } else if (tick == 63) {
                    log("CHK2 " + state() + " (expect phase=0, stunned=true, frozen=true, target=null, bellDamage=1)");
                } else if (tick == 200) {
                    log("CHK3 " + state() + " (expect stunned=false, phase=0, target=null: cooldown still blocks hunt)");
                    finish();
                }
            }
            case "salt" -> {
                if (tick == 80) {
                    log("CHK1 " + state() + " nearSalt=" + SaltTorchZone.isProtected(level, fake.blockPosition(),
                            Config.SALT_TORCH_SAFE_RADIUS.get())
                            + " distToSaltTorch=" + String.format(Locale.ROOT, "%.2f",
                            horizontalDistanceToBlock(entity.getX(), entity.getZ(), new BlockPos(222, -59, 237)))
                            + " (expect phase=0, target=null, no damage, entity outside salt zone)");
                } else if (tick == 150) {
                    log("CHK2 " + state() + " distToSaltTorch=" + String.format(Locale.ROOT, "%.2f",
                            horizontalDistanceToBlock(entity.getX(), entity.getZ(), new BlockPos(222, -59, 237)))
                            + " (expect phase=0, target=null, health=1000)");
                    finish();
                }
            }
            case "extinguish" -> {
                if (tick == 30) {
                    log("CHK1 " + state()
                            + " torchesLeft=" + countBlocks(Blocks.TORCH, 210, -60, 210, 230, -58, 230)
                            + " extinguished=" + countBlocks(ModBlocks.EXTINGUISHED_TORCH.get(), 210, -60, 210, 230, -58, 230)
                            + " falseLanterns=" + countBlocks(ModBlocks.FALSE_LANTERN.get(), 210, -60, 210, 230, -58, 230)
                            + " (expect extinguished>=1, stolen>=1, phase=0)");
                } else if (tick == 80) {
                    log("CHK2 " + state()
                            + " torchesLeft=" + countBlocks(Blocks.TORCH, 210, -60, 210, 230, -58, 230)
                            + " extinguished=" + countBlocks(ModBlocks.EXTINGUISHED_TORCH.get(), 210, -60, 210, 230, -58, 230)
                            + " (expect extinguished=1, stolen=1, phase=0: cooldown active)");
                    finish();
                }
            }
            case "false_lantern" -> {
                if (tick == 25) {
                    log("CHK1 " + state()
                            + " lanternLit=" + blockIs(221, -59, 230, ModBlocks.FALSE_LANTERN.get())
                            + " state=" + level.getBlockState(new BlockPos(221, -59, 230))
                            + " (expect lit=false, phase=3 HUNT, target=fake despite 12-block distance)");
                    finish();
                }
            }
            case "natural_spawn" -> {
                if (tick == 5) {
                    resetFakeOnly();
                    placeFake(CX, FEET_Y, CZ, 180.0F, 0.0F);
                    int spawned = 0;
                    int tries = 0;
                    for (; tries < 80 && spawned == 0; tries++) {
                        spawned = level.getEntitiesOfClass(LamplighterEntity.class,
                                fake.getBoundingBox().inflate(48.0D)).size();
                        if (spawned == 0) {
                            ModForgeEvents.attemptNaturalSpawn(fake);
                        }
                    }
                    spawned = level.getEntitiesOfClass(LamplighterEntity.class,
                            fake.getBoundingBox().inflate(48.0D)).size();
                    String extra = "NONE";
                    if (spawned > 0) {
                        LamplighterEntity e = level.getEntitiesOfClass(LamplighterEntity.class,
                                fake.getBoundingBox().inflate(48.0D)).get(0);
                        BlockPos p = e.blockPosition();
                        double dx = e.getX() - fake.getX();
                        double dz = e.getZ() - fake.getZ();
                        extra = "pos=" + fmt(e.position())
                                + " y=" + e.getY()
                                + " lightAtSpawn=" + level.getMaxLocalRawBrightness(p)
                                + " dist=" + String.format(Locale.ROOT, "%.1f", Math.sqrt(dx * dx + dz * dz))
                                + " inSaltZone=" + SaltTorchZone.isProtected(level, p, Config.SALT_TORCH_SAFE_RADIUS.get());
                    }
                    log("CHK1 tries=" + tries + " spawned=" + spawned + " " + extra
                            + " (expect spawned=1, y<=0, light<=4, dist 12..28, inSaltZone=false)");
                    finish();
                }
            }
            default -> finish();
        }
    }

    private static void resetFakeOnly() {
        // The fake player is already registered; just ensure it is at full health.
        fake.setHealth(1000.0F);
        fake.clearFire();
    }

    private static void finish() {
        log("DONE");
        reset();
    }
}
