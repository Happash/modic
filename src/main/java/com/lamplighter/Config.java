package com.lamplighter;

import net.minecraftforge.common.ForgeConfigSpec;

public class Config {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue ALLOW_EXTINGUISH_TORCHES = BUILDER
            .comment("Позволять Свеченосцу гасить обычные факелы игрока (превращать их в огарки).")
            .define("allowExtinguishTorches", true);

    public static final ForgeConfigSpec.IntValue EXTINGUISH_RADIUS = BUILDER
            .comment("Радиус поиска факелов для гашения (в блоках).")
            .defineInRange("extinguishRadius", 10, 3, 24);

    public static final ForgeConfigSpec.BooleanValue ALLOW_FALSE_LANTERNS = BUILDER
            .comment("Позволять Свеченосцу оставлять Ложные фонари в пещерах как приманки.")
            .define("allowFalseLanterns", true);

    public static final ForgeConfigSpec.DoubleValue FALSE_LANTERN_CHANCE = BUILDER
            .comment("Шанс, что после гашения факела Свеченосец оставит рядом Ложный фонарь (0.0–1.0).")
            .defineInRange("falseLanternChance", 0.25D, 0.0D, 1.0D);

    public static final ForgeConfigSpec.IntValue BELL_STUN_TICKS = BUILDER
            .comment("Длительность оглушения Свеченосца от Звонка шахтёра (20 тиков = 1 сек).")
            .defineInRange("bellStunTicks", 120, 40, 400);

    public static final ForgeConfigSpec.IntValue SALT_TORCH_SAFE_RADIUS = BUILDER
            .comment("Радиус защиты Соляного факела, в который Свеченосец не заходит.")
            .defineInRange("saltTorchSafeRadius", 7, 3, 16);

    public static final ForgeConfigSpec.DoubleValue STOLEN_LIGHT_SPEED_BONUS = BUILDER
            .comment("Бонус к скорости охоты за каждый погашенный факел.")
            .defineInRange("stolenLightSpeedBonus", 0.025D, 0.0D, 0.1D);

    public static final ForgeConfigSpec.BooleanValue ENABLE_NATURAL_SPAWNING = BUILDER
            .comment("Разрешить естественное появление Свеченосца в глубоких тёмных пещерах рядом с игроком.")
            .define("enableNaturalSpawning", true);

    public static final ForgeConfigSpec.IntValue SPAWN_CHECK_INTERVAL_TICKS = BUILDER
            .comment("Как часто проверять условия спавна для каждого игрока (20 тиков = 1 сек).")
            .defineInRange("spawnCheckIntervalTicks", 200, 40, 2400);

    public static final ForgeConfigSpec.DoubleValue SPAWN_CHANCE = BUILDER
            .comment("Шанс успешного спавна за одну проверку (0.0–1.0).")
            .defineInRange("spawnChance", 0.20D, 0.0D, 1.0D);

    public static final ForgeConfigSpec.IntValue MAX_SPAWN_Y = BUILDER
            .comment("Максимальная высота Y, на которой может произойти естественный спавн (0 = глубже уровня моря).")
            .defineInRange("maxSpawnY", 0, -64, 64);

    public static final ForgeConfigSpec.IntValue MAX_LAMPLIGHTERS_NEARBY = BUILDER
            .comment("Сколько Свеченосцев одновременно может находиться рядом с игроком.")
            .defineInRange("maxLamplightersNearby", 1, 1, 4);

    public static final ForgeConfigSpec.IntValue SPAWN_MIN_DISTANCE = BUILDER
            .comment("Минимальное расстояние спавна от игрока (в блоках).")
            .defineInRange("spawnMinDistance", 12, 8, 24);

    public static final ForgeConfigSpec.IntValue SPAWN_MAX_DISTANCE = BUILDER
            .comment("Максимальное расстояние спавна от игрока (в блоках).")
            .defineInRange("spawnMaxDistance", 28, 16, 48);

    public static final ForgeConfigSpec.BooleanValue LORE_PAGES_IN_CHESTS = BUILDER
            .comment("Добавлять обрывки дневника в сундуки заброшенных шахт и простых подземелий.")
            .define("lorePagesInChests", true);

    public static final ForgeConfigSpec SPEC = BUILDER.build();
}
