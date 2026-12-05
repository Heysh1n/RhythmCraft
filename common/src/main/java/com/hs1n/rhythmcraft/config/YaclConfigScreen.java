package com.hs1n.rhythmcraft.config;

import com.hs1n.rhythmcraft.core.RhythmDifficulty;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmMode;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.Supplier;

public final class YaclConfigScreen {
    private YaclConfigScreen() {}

    public static Screen create(Screen parent) {
        RhythmCraftConfig cfg = RhythmCraftConfig.get();
        if (cfg.fishing == null) cfg.fishing = new RhythmCraftConfig.FishingConfig();
        if (cfg.forging == null) cfg.forging = new RhythmCraftConfig.ForgingConfig();
        if (cfg.enchanting == null) cfg.enchanting = new RhythmCraftConfig.EnchantingConfig();
        if (cfg.brewing == null) cfg.brewing = new RhythmCraftConfig.BrewingConfig();
        if (cfg.archaeology == null) cfg.archaeology = new RhythmCraftConfig.ArchaeologyConfig();
        if (cfg.smelting == null) cfg.smelting = new RhythmCraftConfig.SmeltingConfig();
        if (cfg.trading == null) cfg.trading = new RhythmCraftConfig.TradingConfig();
        RhythmCraftConfig defaults = new RhythmCraftConfig();

        return YetAnotherConfigLib.createBuilder()
                .title(Component.translatable("rhythmcraft.config.title"))
                .category(fishingCategory(cfg.fishing, defaults.fishing))
                .category(forgingCategory(cfg.forging, defaults.forging))
                .category(enchantingCategory(cfg.enchanting, defaults.enchanting))
                .category(brewingCategory(cfg.brewing, defaults.brewing))
                .category(archaeologyCategory(cfg.archaeology, defaults.archaeology))
                .category(smeltingCategory(cfg.smelting, defaults.smelting))
                .category(tradingCategory(cfg.trading, defaults.trading))
                .save(() -> {
                    normalizeWindows(cfg);
                    RhythmCraftConfig.save();
                })
                .build()
                .generateScreen(parent);
    }

    private static ConfigCategory fishingCategory(RhythmCraftConfig.FishingConfig cfg, RhythmCraftConfig.FishingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.FISHING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.fishing.desc"))
                .group(coreGroup(cfg, def,
                        boolOption("rhythmcraft.config.fishing.auto_start", "rhythmcraft.config.fishing.auto_start.desc",
                                def.autoStartOnBite, () -> cfg.autoStartOnBite, v -> cfg.autoStartOnBite = v),
                        boolOption("rhythmcraft.config.fishing.allow_creative", "rhythmcraft.config.fishing.allow_creative.desc",
                                def.allowInCreative, () -> cfg.allowInCreative, v -> cfg.allowInCreative = v),
                        boolOption("rhythmcraft.config.fishing.abort_damage", "rhythmcraft.config.fishing.abort_damage.desc",
                                def.abortOnDamage, () -> cfg.abortOnDamage, v -> cfg.abortOnDamage = v)
                ))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(percentOption("rhythmcraft.config.fishing.bonus_drop", "rhythmcraft.config.fishing.bonus_drop.desc",
                                def.perfectBonusDropChance, 0.0, 1.0, 0.05,
                                () -> cfg.perfectBonusDropChance, v -> cfg.perfectBonusDropChance = v))
                        .option(intOption("rhythmcraft.config.fishing.base_xp", "rhythmcraft.config.fishing.base_xp.desc",
                                def.baseCatchXp, 0, 50, 1, "rhythmcraft.config.unit.xp",
                                () -> cfg.baseCatchXp, v -> cfg.baseCatchXp = v))
                        .option(intOption("rhythmcraft.config.fishing.perfect_xp", "rhythmcraft.config.fishing.perfect_xp.desc",
                                def.perfectBonusXp, 0, 100, 5, "rhythmcraft.config.unit.xp",
                                () -> cfg.perfectBonusXp, v -> cfg.perfectBonusXp = v))
                        .option(intOption("rhythmcraft.config.fishing.miss_xp", "rhythmcraft.config.fishing.miss_xp.desc",
                                def.xpLossPerMiss, 0, 30, 1, "rhythmcraft.config.unit.xp",
                                () -> cfg.xpLossPerMiss, v -> cfg.xpLossPerMiss = v))
                        .build())
                .build();
    }

    private static ConfigCategory forgingCategory(RhythmCraftConfig.ForgingConfig cfg, RhythmCraftConfig.ForgingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.FORGING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.forging.desc"))
                .group(coreGroup(cfg, def,
                        boolOption("rhythmcraft.config.forging.prevent_damage", "rhythmcraft.config.forging.prevent_damage.desc",
                                def.preventAnvilDamageOnSuccess, () -> cfg.preventAnvilDamageOnSuccess, v -> cfg.preventAnvilDamageOnSuccess = v),
                        boolOption("rhythmcraft.config.forging.remove_expensive", "rhythmcraft.config.forging.remove_expensive.desc",
                                def.removeAnvilTooExpensive, () -> cfg.removeAnvilTooExpensive, v -> cfg.removeAnvilTooExpensive = v)
                ))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(percentOption("rhythmcraft.config.forging.good_discount", "rhythmcraft.config.forging.good_discount.desc",
                                def.goodCostDiscount, 0.0, 0.9, 0.05,
                                () -> cfg.goodCostDiscount, v -> cfg.goodCostDiscount = v))
                        .option(percentOption("rhythmcraft.config.forging.perfect_discount", "rhythmcraft.config.forging.perfect_discount.desc",
                                def.perfectCostDiscount, 0.0, 0.9, 0.05,
                                () -> cfg.perfectCostDiscount, v -> cfg.perfectCostDiscount = v))
                        .option(percentOption("rhythmcraft.config.forging.full_perfect_discount", "rhythmcraft.config.forging.full_perfect_discount.desc",
                                def.fullPerfectCostDiscount, 0.0, 0.95, 0.05,
                                () -> cfg.fullPerfectCostDiscount, v -> cfg.fullPerfectCostDiscount = v))
                        .option(percentOption("rhythmcraft.config.forging.perfect_durability", "rhythmcraft.config.forging.perfect_durability.desc",
                                def.perfectDurabilityRestore, 0.0, 1.0, 0.05,
                                () -> cfg.perfectDurabilityRestore, v -> cfg.perfectDurabilityRestore = v))
                        .option(percentOption("rhythmcraft.config.forging.full_perfect_durability", "rhythmcraft.config.forging.full_perfect_durability.desc",
                                def.fullPerfectDurabilityRestore, 0.0, 1.0, 0.05,
                                () -> cfg.fullPerfectDurabilityRestore, v -> cfg.fullPerfectDurabilityRestore = v))
                        .option(percentOption("rhythmcraft.config.forging.unbreaking_chance", "rhythmcraft.config.forging.unbreaking_chance.desc",
                                def.forgingUnbreakingChance, 0.0, 1.0, 0.05,
                                () -> cfg.forgingUnbreakingChance, v -> cfg.forgingUnbreakingChance = v))
                        .option(percentOption("rhythmcraft.config.forging.mending_chance", "rhythmcraft.config.forging.mending_chance.desc",
                                def.forgingMendingChance, 0.0, 1.0, 0.01,
                                () -> cfg.forgingMendingChance, v -> cfg.forgingMendingChance = v))
                        .build())
                .build();
    }

    private static ConfigCategory enchantingCategory(RhythmCraftConfig.EnchantingConfig cfg, RhythmCraftConfig.EnchantingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.ENCHANTING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.enchanting.desc"))
                .group(coreGroup(cfg, def,
                        boolOption("rhythmcraft.config.enchanting.refund_lapis", "rhythmcraft.config.enchanting.refund_lapis.desc",
                                def.refundLapisOnSuccess, () -> cfg.refundLapisOnSuccess, v -> cfg.refundLapisOnSuccess = v),
                        boolOption("rhythmcraft.config.enchanting.boost_level", "rhythmcraft.config.enchanting.boost_level.desc",
                                def.boostEnchantLevelOnPerfect, () -> cfg.boostEnchantLevelOnPerfect, v -> cfg.boostEnchantLevelOnPerfect = v),
                        boolOption("rhythmcraft.config.enchanting.allow_overcap", "rhythmcraft.config.enchanting.allow_overcap.desc",
                                def.allowOvercapEnchantments, () -> cfg.allowOvercapEnchantments, v -> cfg.allowOvercapEnchantments = v)
                ))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(intOption("rhythmcraft.config.enchanting.overcap_max", "rhythmcraft.config.enchanting.overcap_max.desc",
                                def.maxEnchantmentLevelCap, 5, 10, 1, "rhythmcraft.config.unit.levels",
                                () -> cfg.maxEnchantmentLevelCap, v -> cfg.maxEnchantmentLevelCap = v))
                        .option(intOption("rhythmcraft.config.enchanting.level_refund", "rhythmcraft.config.enchanting.level_refund.desc",
                                def.bonusLevelRefundOnGood, 0, 3, 1, "rhythmcraft.config.unit.levels",
                                () -> cfg.bonusLevelRefundOnGood, v -> cfg.bonusLevelRefundOnGood = v))
                        .build())
                .build();
    }

    private static ConfigCategory brewingCategory(RhythmCraftConfig.BrewingConfig cfg, RhythmCraftConfig.BrewingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.BREWING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.brewing.desc"))
                .group(coreGroup(cfg, def))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(percentOption("rhythmcraft.config.brewing.duration_boost", "rhythmcraft.config.brewing.duration_boost.desc",
                                def.perfectDurationBoost, 0.0, 1.0, 0.05,
                                () -> cfg.perfectDurationBoost, v -> cfg.perfectDurationBoost = v))
                        .option(intOption("rhythmcraft.config.brewing.amp_cap", "rhythmcraft.config.brewing.amp_cap.desc",
                                def.maxEffectAmplifierCap, 1, 5, 1, "rhythmcraft.config.unit.levels",
                                () -> cfg.maxEffectAmplifierCap, v -> cfg.maxEffectAmplifierCap = v))
                        .option(percentOption("rhythmcraft.config.brewing.bonus_chance", "rhythmcraft.config.brewing.bonus_chance.desc",
                                def.bonusPotionChance, 0.0, 1.0, 0.05,
                                () -> cfg.bonusPotionChance, v -> cfg.bonusPotionChance = v))
                        .option(percentOption("rhythmcraft.config.brewing.perfect_chance", "rhythmcraft.config.brewing.perfect_chance.desc",
                                def.perfectBonusPotionChance, 0.0, 1.0, 0.05,
                                () -> cfg.perfectBonusPotionChance, v -> cfg.perfectBonusPotionChance = v))
                        .build())
                .build();
    }

    private static ConfigCategory archaeologyCategory(RhythmCraftConfig.ArchaeologyConfig cfg, RhythmCraftConfig.ArchaeologyConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.ARCHAEOLOGY.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.archaeology.desc"))
                .group(coreGroup(cfg, def))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(intOption("rhythmcraft.config.archaeology.extra_rolls", "rhythmcraft.config.archaeology.extra_rolls.desc",
                                def.perfectExtraRareRolls, 0, 5, 1, "rhythmcraft.config.unit.rolls",
                                () -> cfg.perfectExtraRareRolls, v -> cfg.perfectExtraRareRolls = v))
                        .option(percentOption("rhythmcraft.config.archaeology.trophy_perfect", "rhythmcraft.config.archaeology.trophy_perfect.desc",
                                def.perfectBonusTrophyChance, 0.0, 1.0, 0.05,
                                () -> cfg.perfectBonusTrophyChance, v -> cfg.perfectBonusTrophyChance = v))
                        .option(percentOption("rhythmcraft.config.archaeology.trophy_full_perfect", "rhythmcraft.config.archaeology.trophy_full_perfect.desc",
                                def.fullPerfectBonusTrophyChance, 0.0, 1.0, 0.05,
                                () -> cfg.fullPerfectBonusTrophyChance, v -> cfg.fullPerfectBonusTrophyChance = v))
                        .option(percentOption("rhythmcraft.config.archaeology.valuable_perfect", "rhythmcraft.config.archaeology.valuable_perfect.desc",
                                def.perfectValuableTrophyChance, 0.0, 1.0, 0.05,
                                () -> cfg.perfectValuableTrophyChance, v -> cfg.perfectValuableTrophyChance = v))
                        .option(percentOption("rhythmcraft.config.archaeology.valuable_full_perfect", "rhythmcraft.config.archaeology.valuable_full_perfect.desc",
                                def.fullPerfectValuableTrophyChance, 0.0, 1.0, 0.05,
                                () -> cfg.fullPerfectValuableTrophyChance, v -> cfg.fullPerfectValuableTrophyChance = v))
                        .build())
                .build();
    }

    private static ConfigCategory smeltingCategory(RhythmCraftConfig.SmeltingConfig cfg, RhythmCraftConfig.SmeltingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.SMELTING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.smelting.desc"))
                .group(coreGroup(cfg, def))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(intOption("rhythmcraft.config.smelting.bonus_perfect", "rhythmcraft.config.smelting.bonus_perfect.desc",
                                def.perfectBonusItems, 0, 8, 1, "rhythmcraft.config.unit.items",
                                () -> cfg.perfectBonusItems, v -> cfg.perfectBonusItems = v))
                        .option(intOption("rhythmcraft.config.smelting.bonus_full_perfect", "rhythmcraft.config.smelting.bonus_full_perfect.desc",
                                def.fullPerfectBonusItems, 0, 16, 1, "rhythmcraft.config.unit.items",
                                () -> cfg.fullPerfectBonusItems, v -> cfg.fullPerfectBonusItems = v))
                        .option(intOption("rhythmcraft.config.smelting.xp_perfect", "rhythmcraft.config.smelting.xp_perfect.desc",
                                def.perfectBonusXp, 0, 100, 5, "rhythmcraft.config.unit.xp",
                                () -> cfg.perfectBonusXp, v -> cfg.perfectBonusXp = v))
                        .option(intOption("rhythmcraft.config.smelting.xp_full_perfect", "rhythmcraft.config.smelting.xp_full_perfect.desc",
                                def.fullPerfectBonusXp, 0, 150, 5, "rhythmcraft.config.unit.xp",
                                () -> cfg.fullPerfectBonusXp, v -> cfg.fullPerfectBonusXp = v))
                        .build())
                .build();
    }

    private static ConfigCategory tradingCategory(RhythmCraftConfig.TradingConfig cfg, RhythmCraftConfig.TradingConfig def) {
        return ConfigCategory.createBuilder()
                .name(Component.translatable(RhythmFeatureType.TRADING.translationKey()))
                .tooltip(Component.translatable("rhythmcraft.config.category.trading.desc"))
                .group(coreGroup(cfg, def))
                .group(timingGroup(cfg, def))
                .group(OptionGroup.createBuilder()
                        .name(Component.translatable("rhythmcraft.config.group.rewards"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.rewards.desc")))
                        .option(percentOption("rhythmcraft.config.trading.discount_perfect", "rhythmcraft.config.trading.discount_perfect.desc",
                                def.perfectDiscountRefund, 0.0, 0.9, 0.05,
                                () -> cfg.perfectDiscountRefund, v -> cfg.perfectDiscountRefund = v))
                        .option(percentOption("rhythmcraft.config.trading.discount_full_perfect", "rhythmcraft.config.trading.discount_full_perfect.desc",
                                def.fullPerfectDiscountRefund, 0.0, 0.9, 0.05,
                                () -> cfg.fullPerfectDiscountRefund, v -> cfg.fullPerfectDiscountRefund = v))
                        .option(intOption("rhythmcraft.config.trading.emeralds_perfect", "rhythmcraft.config.trading.emeralds_perfect.desc",
                                def.perfectBonusEmeralds, 0, 8, 1, "rhythmcraft.config.unit.items",
                                () -> cfg.perfectBonusEmeralds, v -> cfg.perfectBonusEmeralds = v))
                        .option(intOption("rhythmcraft.config.trading.emeralds_full_perfect", "rhythmcraft.config.trading.emeralds_full_perfect.desc",
                                def.fullPerfectBonusEmeralds, 0, 16, 1, "rhythmcraft.config.unit.items",
                                () -> cfg.fullPerfectBonusEmeralds, v -> cfg.fullPerfectBonusEmeralds = v))
                        .option(intOption("rhythmcraft.config.trading.xp_perfect", "rhythmcraft.config.trading.xp_perfect.desc",
                                def.perfectBonusXp, 0, 100, 4, "rhythmcraft.config.unit.xp",
                                () -> cfg.perfectBonusXp, v -> cfg.perfectBonusXp = v))
                        .option(intOption("rhythmcraft.config.trading.xp_full_perfect", "rhythmcraft.config.trading.xp_full_perfect.desc",
                                def.fullPerfectBonusXp, 0, 150, 5, "rhythmcraft.config.unit.xp",
                                () -> cfg.fullPerfectBonusXp, v -> cfg.fullPerfectBonusXp = v))
                        .build())
                .build();
    }

    private static OptionGroup coreGroup(RhythmCraftConfig.ModuleSection cfg, RhythmCraftConfig.ModuleSection def, Option<?>... extra) {
        OptionGroup.Builder group = OptionGroup.createBuilder()
                .name(Component.translatable("rhythmcraft.config.group.general"))
                .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.general.desc")))
                .option(boolOption("rhythmcraft.config.enabled", "rhythmcraft.config.enabled.desc",
                        def.enabled, () -> cfg.enabled, v -> cfg.enabled = v))
                .option(Option.<RhythmMode>createBuilder()
                        .name(Component.translatable("rhythmcraft.config.mode"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.mode.desc")))
                        .binding(def.resolvedMode(), cfg::resolvedMode, v -> cfg.mode = v)
                        .controller(opt -> EnumControllerBuilder.create(opt)
                                .enumClass(RhythmMode.class)
                                .formatValue(mode -> Component.translatable(mode.translationKey())))
                        .build())
                .option(Option.<RhythmDifficulty>createBuilder()
                        .name(Component.translatable("rhythmcraft.config.difficulty"))
                        .description(OptionDescription.of(Component.translatable("rhythmcraft.config.difficulty.desc")))
                        .binding(def.resolvedDifficulty(), cfg::resolvedDifficulty, v -> cfg.difficulty = v)
                        .controller(opt -> EnumControllerBuilder.create(opt)
                                .enumClass(RhythmDifficulty.class)
                                .formatValue(diff -> Component.translatable(diff.translationKey())))
                        .build());
        for (Option<?> opt : extra) {
            group.option(opt);
        }
        return group.build();
    }

    private static OptionGroup timingGroup(RhythmCraftConfig.ModuleSection cfg, RhythmCraftConfig.ModuleSection def) {
        return OptionGroup.createBuilder()
                .name(Component.translatable("rhythmcraft.config.group.timing"))
                .description(OptionDescription.of(Component.translatable("rhythmcraft.config.group.timing.desc")))
                .option(msOption("rhythmcraft.config.perfect_window", "rhythmcraft.config.perfect_window.desc",
                        def.perfectWindowMs, 20.0, 150.0, 5.0,
                        () -> cfg.perfectWindowMs, v -> cfg.perfectWindowMs = v))
                .option(msOption("rhythmcraft.config.good_window", "rhythmcraft.config.good_window.desc",
                        def.goodWindowMs, 50.0, 280.0, 5.0,
                        () -> cfg.goodWindowMs, v -> cfg.goodWindowMs = v))
                .option(intOption("rhythmcraft.config.countdown", "rhythmcraft.config.countdown.desc",
                        def.startCountdownSec, 0, 5, 1, "rhythmcraft.config.unit.sec",
                        () -> cfg.startCountdownSec, v -> cfg.startCountdownSec = v))
                .build();
    }

    private static Option<Boolean> boolOption(String nameKey, String descKey, boolean defVal,
                                              Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return Option.<Boolean>createBuilder()
                .name(Component.translatable(nameKey))
                .description(OptionDescription.of(Component.translatable(descKey)))
                .binding(defVal, getter, setter)
                .controller(TickBoxControllerBuilder::create)
                .build();
    }

    private static Option<Double> msOption(String nameKey, String descKey, double defVal,
                                           double min, double max, double step,
                                           Supplier<Double> getter, Consumer<Double> setter) {
        return Option.<Double>createBuilder()
                .name(Component.translatable(nameKey))
                .description(OptionDescription.of(Component.translatable(descKey)))
                .binding(Math.clamp(defVal, min, max), () -> Math.clamp(getter.get(), min, max), setter)
                .controller(opt -> DoubleSliderControllerBuilder.create(opt)
                        .range(min, max)
                        .step(step)
                        .formatValue(v -> Component.translatable("rhythmcraft.config.unit.ms", Math.round(v))))
                .build();
    }

    private static Option<Double> percentOption(String nameKey, String descKey, double defVal,
                                                double min, double max, double step,
                                                Supplier<Double> getter, Consumer<Double> setter) {
        return Option.<Double>createBuilder()
                .name(Component.translatable(nameKey))
                .description(OptionDescription.of(Component.translatable(descKey)))
                .binding(Math.clamp(defVal, min, max), () -> Math.clamp(getter.get(), min, max), setter)
                .controller(opt -> DoubleSliderControllerBuilder.create(opt)
                        .range(min, max)
                        .step(step)
                        .formatValue(v -> Component.literal(Math.round(v * 100.0) + "%")))
                .build();
    }

    private static Option<Integer> intOption(String nameKey, String descKey, int defVal,
                                             int min, int max, int step, String unitKey,
                                             Supplier<Integer> getter, Consumer<Integer> setter) {
        return Option.<Integer>createBuilder()
                .name(Component.translatable(nameKey))
                .description(OptionDescription.of(Component.translatable(descKey)))
                .binding(Math.clamp(defVal, min, max), () -> Math.clamp(getter.get(), min, max), setter)
                .controller(opt -> IntegerSliderControllerBuilder.create(opt)
                        .range(min, max)
                        .step(step)
                        .formatValue(v -> Component.translatable(unitKey, v)))
                .build();
    }

    private static void normalizeWindows(RhythmCraftConfig cfg) {
        for (RhythmFeatureType type : RhythmFeatureType.values()) {
            RhythmCraftConfig.ModuleSection sec = cfg.section(type);
            if (sec != null && sec.goodWindowMs < sec.perfectWindowMs + 20.0) {
                sec.goodWindowMs = sec.perfectWindowMs + 20.0;
            }
        }
    }
}
