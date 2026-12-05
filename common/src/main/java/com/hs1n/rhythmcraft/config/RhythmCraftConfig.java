package com.hs1n.rhythmcraft.config;

import com.hs1n.heynightlib.config.SimpleJsonConfig;
import com.hs1n.rhythmcraft.core.RhythmDifficulty;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmMode;
import com.hs1n.rhythmcraft.feature.fishing.FishingTier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RhythmCraftConfig {
    private static final SimpleJsonConfig<RhythmCraftConfig> HOLDER =
            new SimpleJsonConfig<>("rhythmcraft", RhythmCraftConfig.class, RhythmCraftConfig::new);

    public FishingConfig fishing = new FishingConfig();
    public ForgingConfig forging = new ForgingConfig();
    public EnchantingConfig enchanting = new EnchantingConfig();
    public BrewingConfig brewing = new BrewingConfig();
    public ArchaeologyConfig archaeology = new ArchaeologyConfig();
    public SmeltingConfig smelting = new SmeltingConfig();
    public TradingConfig trading = new TradingConfig();

    public static RhythmCraftConfig get() {
        return HOLDER.get();
    }

    public static RhythmCraftConfig reload() {
        return HOLDER.reload();
    }

    public static void save() {
        HOLDER.save();
    }

    public ModuleSection section(RhythmFeatureType type) {
        return switch (type) {
            case FISHING -> fishing;
            case FORGING -> forging;
            case ENCHANTING -> enchanting;
            case BREWING -> brewing;
            case ARCHAEOLOGY -> archaeology;
            case SMELTING -> smelting;
            case TRADING -> trading;
        };
    }

    public static class ModuleSection {
        public boolean enabled = true;
        public RhythmMode mode = RhythmMode.PIANO;
        public RhythmDifficulty difficulty = RhythmDifficulty.NORMAL;
        public int startCountdownSec = 2;
        public int noteScrollTimeMs = 1450;
        public double perfectWindowMs = 60.0;
        public double goodWindowMs = 135.0;
        public double comboMultiplierStep = 0.05;
        public double maxRewardMultiplier = 2.0;
        public double successAccuracyThreshold = 0.55;
        public double perfectAccuracyThreshold = 0.90;
        public double perfectComboRatioThreshold = 0.75;
        public int sessionTimeoutMs = 60000;
        public int maxLatencyToleranceMs = 3500;
        public int minPressIntervalMs = 35;

        public RhythmMode resolvedMode() {
            return mode != null ? mode : RhythmMode.PIANO;
        }

        public RhythmDifficulty resolvedDifficulty() {
            return difficulty != null ? difficulty : RhythmDifficulty.NORMAL;
        }
    }

    public static final class FishingConfig extends ModuleSection {
        public boolean allowInCreative = true;
        public boolean autoStartOnBite = false;
        public int waterLostGraceTicks = 20;
        public boolean abortOnDamage = true;
        public boolean announceRareCatch = false;

        public int laneCount = 4;
        public List<Integer> laneKeyCodes = new ArrayList<>(List.of(68, 70, 74, 75));
        public double perfectBonusDropChance = 1.0;
        public int xpLossPerMiss = 8;
        public int baseCatchXp = 6;
        public int perfectBonusXp = 20;

        public OsuSettings osu = new OsuSettings();
        public DuelSettings duel = new DuelSettings();
        public Map<String, String> environmentTimbres = defaultTimbres();
        public Map<String, TierProfile> tiers = defaultTiers();

        public FishingConfig() {
            this.startCountdownSec = 3;
            this.perfectComboRatioThreshold = 0.80;
        }

        public int laneKeyCode(int lane) {
            if (laneKeyCodes != null && lane >= 0 && lane < laneKeyCodes.size()) {
                return laneKeyCodes.get(lane);
            }
            int[] fallback = {68, 70, 74, 75, 83, 76};
            return fallback[Math.clamp(lane, 0, fallback.length - 1)];
        }

        public String timbreFor(String envKey) {
            if (environmentTimbres == null) return "harp";
            return environmentTimbres.getOrDefault(envKey, environmentTimbres.getOrDefault("default", "harp"));
        }

        public TierProfile tierProfile(FishingTier tier) {
            if (tiers != null) {
                TierProfile p = tiers.get(tier.configKey());
                if (p != null) return p;
            }
            return defaultTier(tier);
        }

        private static Map<String, String> defaultTimbres() {
            Map<String, String> map = new LinkedHashMap<>();
            map.put("ocean", "bell");
            map.put("river", "harp");
            map.put("swamp", "bass");
            map.put("warm_water", "flute");
            map.put("cave", "chime");
            map.put("default", "harp");
            return map;
        }

        private static Map<String, TierProfile> defaultTiers() {
            Map<String, TierProfile> map = new LinkedHashMap<>();
            for (FishingTier tier : FishingTier.values()) {
                map.put(tier.configKey(), defaultTier(tier));
            }
            return map;
        }

        private static TierProfile defaultTier(FishingTier tier) {
            return switch (tier) {
                case JUNK -> new TierProfile(true, 88.0, 10, 0.55, 0.05, false, 1.0, 0.05, 3);
                case COMMON_FISH -> new TierProfile(true, 104.0, 10, 0.72, 0.10, false, 1.0, 0.06, 4);
                case TREASURE -> new TierProfile(true, 120.0, 25, 0.85, 0.28, true, 1.14, 0.14, 4);
                case RARE -> new TierProfile(true, 136.0, 45, 0.96, 0.42, true, 1.18, 0.20, 4);
            };
        }
    }

    public static final class ForgingConfig extends ModuleSection {
        public double goodCostDiscount = 0.25;
        public double perfectCostDiscount = 0.30;
        public double fullPerfectCostDiscount = 0.60;
        public double perfectDurabilityRestore = 0.15;
        public double fullPerfectDurabilityRestore = 0.35;
        public double forgingUnbreakingChance = 0.25;
        public double forgingMendingChance = 0.05;
        public boolean preventAnvilDamageOnSuccess = true;
        public boolean removeAnvilTooExpensive = true;
        public double baseBpm = 104.0;
        public int baseDurationSec = 8;
        public String timbre = "iron_xylophone";
        public double duelFeintRatio = 0.12;
    }

    public static final class EnchantingConfig extends ModuleSection {
        public boolean refundLapisOnSuccess = true;
        public boolean boostEnchantLevelOnPerfect = true;
        public boolean allowOvercapEnchantments = false;
        public int maxEnchantmentLevelCap = 10;
        public int bonusLevelRefundOnGood = 1;
        public double baseBpm = 110.0;
        public int baseDurationSec = 9;
        public String timbre = "chime";
        public double duelFeintRatio = 0.15;

        public EnchantingConfig() {
            this.mode = RhythmMode.OSU;
        }
    }

    public static final class BrewingConfig extends ModuleSection {
        public double bonusPotionChance = 0.25;
        public double perfectBonusPotionChance = 0.50;
        public double perfectDurationBoost = 0.35;
        public int maxEffectAmplifierCap = 3;
        public double baseBpm = 108.0;
        public int baseDurationSec = 8;
        public String timbre = "pling";
        public double duelFeintRatio = 0.10;

        public BrewingConfig() {
            this.mode = RhythmMode.DUEL;
        }
    }

    public static final class ArchaeologyConfig extends ModuleSection {
        public int perfectExtraRareRolls = 2;
        public double perfectBonusTrophyChance = 0.40;
        public double fullPerfectBonusTrophyChance = 1.00;
        public double perfectValuableTrophyChance = 0.50;
        public double fullPerfectValuableTrophyChance = 1.00;
        public List<ValuableTrophyEntry> valuableTrophyPool = defaultValuableTrophies();
        public double baseBpm = 100.0;
        public int baseDurationSec = 8;
        public String timbre = "xylophone";
        public double duelFeintRatio = 0.08;

        public ArchaeologyConfig() {
            this.mode = RhythmMode.OSU;
        }

        public static List<ValuableTrophyEntry> defaultValuableTrophies() {
            List<ValuableTrophyEntry> list = new ArrayList<>();
            list.add(new ValuableTrophyEntry("minecraft:diamond", 1, 1));
            list.add(new ValuableTrophyEntry("minecraft:emerald", 1, 2));
            list.add(new ValuableTrophyEntry("minecraft:gold_ingot", 2, 3));
            list.add(new ValuableTrophyEntry("minecraft:experience_bottle", 2, 2));
            list.add(new ValuableTrophyEntry("minecraft:name_tag", 1, 1));
            list.add(new ValuableTrophyEntry("minecraft:amethyst_shard", 2, 4));
            return list;
        }
    }

    public static final class ValuableTrophyEntry {
        public String itemId = "minecraft:diamond";
        public int minCount = 1;
        public int maxCount = 1;

        public ValuableTrophyEntry() {}

        public ValuableTrophyEntry(String itemId, int minCount, int maxCount) {
            this.itemId = itemId;
            this.minCount = minCount;
            this.maxCount = maxCount;
        }
    }

    public static final class SmeltingConfig extends ModuleSection {
        public int perfectBonusItems = 1;
        public int fullPerfectBonusItems = 2;
        public int perfectBonusXp = 10;
        public int fullPerfectBonusXp = 25;
        public double baseBpm = 102.0;
        public int baseDurationSec = 8;
        public String timbre = "bell";
        public double duelFeintRatio = 0.10;

        public SmeltingConfig() {
            this.mode = RhythmMode.PULSE;
        }
    }

    public static final class TradingConfig extends ModuleSection {
        public double perfectDiscountRefund = 0.25;
        public double fullPerfectDiscountRefund = 0.50;
        public int perfectBonusEmeralds = 1;
        public int fullPerfectBonusEmeralds = 2;
        public int perfectBonusXp = 8;
        public int fullPerfectBonusXp = 20;
        public double baseBpm = 106.0;
        public int baseDurationSec = 8;
        public String timbre = "pling";
        public double duelFeintRatio = 0.12;

        public TradingConfig() {
            this.mode = RhythmMode.CATCH;
        }
    }

    public static final class TierProfile {
        public boolean enabled = true;
        public double bpm = 104.0;
        public int durationSec = 10;
        public double noteDensity = 0.72;
        public double syncopationRatio = 0.10;
        public boolean tempoChanges = false;
        public double tempoChangeMultiplier = 1.0;
        public double trapPauseChance = 0.06;
        public int activeLanes = 4;

        public TierProfile() {}

        public TierProfile(boolean enabled, double bpm, int durationSec, double noteDensity,
                           double syncopationRatio, boolean tempoChanges, double tempoChangeMultiplier,
                           double trapPauseChance, int activeLanes) {
            this.enabled = enabled;
            this.bpm = bpm;
            this.durationSec = durationSec;
            this.noteDensity = noteDensity;
            this.syncopationRatio = syncopationRatio;
            this.tempoChanges = tempoChanges;
            this.tempoChangeMultiplier = tempoChangeMultiplier;
            this.trapPauseChance = trapPauseChance;
            this.activeLanes = activeLanes;
        }
    }

    public static final class OsuSettings {
        public int approachMs = 1000;
        public int circleRadiusPx = 22;
        public String keyPrimary = "key.keyboard.z";
        public String keySecondary = "key.keyboard.x";
        public boolean allowPianoKeys = true;
    }

    public static final class DuelSettings {
        public int approachMs = 900;
        public double edgeBandWidthPct = 12.0;
        public int minGapMs = 120;
        public int visualOffsetMs = 0;
        public boolean colorblindMode = false;
        public boolean showCenterFish = true;
        public boolean legacyRings = true;
        public Map<String, Double> feintRatio = defaultFeints();
        public List<String> keys = new ArrayList<>(List.of(
                "key.keyboard.left", "key.keyboard.up", "key.keyboard.down", "key.keyboard.right"
        ));

        public double feintRatioFor(FishingTier tier) {
            if (feintRatio == null || tier == null) return 0.05;
            return Math.clamp(feintRatio.getOrDefault(tier.configKey(), 0.05), 0.0, 0.65);
        }

        public String keyName(int dir) {
            String[] fallback = {"key.keyboard.left", "key.keyboard.up", "key.keyboard.down", "key.keyboard.right"};
            if (keys != null && dir >= 0 && dir < keys.size() && keys.get(dir) != null && !keys.get(dir).isBlank()) {
                String raw = keys.get(dir).trim().toLowerCase();
                return (raw.startsWith("key.keyboard.") || raw.startsWith("key.mouse.")) ? raw : "key.keyboard." + raw;
            }
            return fallback[Math.clamp(dir, 0, fallback.length - 1)];
        }

        private static Map<String, Double> defaultFeints() {
            Map<String, Double> map = new LinkedHashMap<>();
            map.put("junk", 0.00);
            map.put("common_fish", 0.05);
            map.put("treasure", 0.18);
            map.put("rare", 0.28);
            return map;
        }
    }
}
