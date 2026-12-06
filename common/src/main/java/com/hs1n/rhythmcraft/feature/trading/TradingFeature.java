package com.hs1n.rhythmcraft.feature.trading;

import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.MerchantMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TradingFeature {
    public static final long FAIL_MARKUP_DURATION_MS = 150_000L;      // 2.5 minutes
    public static final long FULL_FAIL_MARKUP_DURATION_MS = 180_000L; // 3.0 minutes
    public static final long TRADE_DISCOUNT_DURATION_MS = 180_000L;   // 3.0 minutes
    private static final String TAG_CURE_MAX_PREFIX = "rc_cure_max:";

    public enum PricingMode {
        NONE,
        MARKUP_FAIL,
        MARKUP_FULL_FAIL,
        DISCOUNT_PERFECT,
        DISCOUNT_FULL_PERFECT,
        CURE_MAX_DISCOUNT
    }

    private record PriceModifier(PricingMode mode, long expiresAtMs) {
        boolean isExpired(long now) {
            return expiresAtMs > 0L && now >= expiresAtMs;
        }
    }

    private record PendingCureGrade(HitRating.Outcome outcome, long createdAtMs) {}

    // Key: villagerUuid + ":" + playerUuid
    private static final Map<String, PriceModifier> ACTIVE_MODIFIERS = new ConcurrentHashMap<>();
    // Key: playerUuid -> latest cure minigame outcome awaiting ZombieVillager -> Villager conversion
    private static final Map<UUID, PendingCureGrade> PENDING_CURE_GRADES = new ConcurrentHashMap<>();

    private TradingFeature() {}

    private static String modKey(UUID villagerId, UUID playerId) {
        return villagerId + ":" + playerId;
    }

    public static void clearRuntimeState() {
        ACTIVE_MODIFIERS.clear();
        PENDING_CURE_GRADES.clear();
    }

    public static boolean tryStart(ServerPlayer player, MerchantMenu menu) {
        RhythmCraftConfig.TradingConfig cfg = RhythmCraftConfig.get().trading;
        if (!cfg.enabled || RhythmSessionHub.hasAnySession(player.getUUID())) return false;

        MerchantMenuAccessor acc = (MerchantMenuAccessor) menu;
        Merchant trader = acc.rhythmcraft$trader();
        MerchantContainer tradeContainer = acc.rhythmcraft$tradeContainer();
        if (trader == null || tradeContainer == null) return false;

        MerchantOffer offer = tradeContainer.getActiveOffer();
        if (offer == null || offer.isOutOfStock() || tradeContainer.getItem(2).isEmpty()) return false;

        ItemStack before0 = tradeContainer.getItem(0).copy();
        ItemStack before1 = tradeContainer.getItem(1).copy();
        ItemStack rem0 = before0.copy();
        ItemStack rem1 = before1.copy();

        boolean normalOrder = offer.take(rem0, rem1);
        boolean swappedOrder = false;
        if (!normalOrder) {
            rem0 = before0.copy();
            rem1 = before1.copy();
            swappedOrder = offer.take(rem1, rem0);
        }
        if (!normalOrder && !swappedOrder) return false;

        ItemStack spent0 = diffStack(before0, rem0);
        ItemStack spent1 = diffStack(before1, rem1);
        ItemStack primarySpent = swappedOrder ? spent1 : spent0;
        ServerLevel level = player.level() instanceof ServerLevel sl ? sl : null;
        BlockPos tradePos = player.blockPosition().immutable();

        ItemStack finalRem0 = rem0;
        ItemStack finalRem1 = rem1;

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.TRADING, cfg,
                RhythmFeatureType.TRADING.translationKey(), cfg.timbre,
                cfg.baseBpm, cfg.baseDurationSec, 0.74, 0.14, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        if (offer.isOutOfStock()) {
                            returnPayments(sp, level, tradePos, spent0, spent1);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.trading.result.refunded").getString(), false, 0, 0);
                        }

                        ItemStack traded = offer.assemble();
                        trader.notifyTrade(offer);
                        sp.awardStat(Stats.TRADED_WITH_VILLAGER);
                        trader.overrideXp(trader.getVillagerXp() + offer.getXp());
                        giveOrDrop(sp, traded);

                        HitRating.Outcome outcome = eval.outcome();
                        String tradedName = traded.getHoverName().getString();

                        // FAIL / FULL_FAIL: temporary villager markup for 2.5 - 3 minutes
                        if (outcome.isFailure()) {
                            boolean fullFail = outcome.isFullFail();
                            PricingMode mode = fullFail ? PricingMode.MARKUP_FULL_FAIL : PricingMode.MARKUP_FAIL;
                            long durationMs = fullFail ? FULL_FAIL_MARKUP_DURATION_MS : FAIL_MARKUP_DURATION_MS;
                            if (trader instanceof Entity villager && RhythmCompat.isVillager(villager)) {
                                recordVillagerModifier(villager, sp, mode, durationMs);
                                RhythmCompat.addVillagerNegativeGossip(villager, sp.getUUID(), fullFail ? 15 : 8);
                                applyCustomPricing(villager, sp);
                                if (sp.level() instanceof ServerLevel sl) {
                                    sl.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                                            villager.getX(), villager.getY() + 1.4, villager.getZ(),
                                            fullFail ? 10 : 5, 0.35, 0.3, 0.35, 0.05);
                                }
                            }
                            int secs = (int) (durationMs / 1000L);
                            String key = fullFail ? "rhythmcraft.trading.result.full_fail_markup" : "rhythmcraft.trading.result.fail_markup";
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable(key, tradedName, secs).getString(),
                                    false, 0, 0);
                        }

                        boolean fullPerfect = outcome.isFullPerfect();
                        boolean perfect = outcome.isPerfectOrBetter();
                        int refundedCount = 0;
                        int bonusEmeralds = 0;
                        int bonusXp = 0;

                        if (perfect) {
                            double discount = Math.clamp(fullPerfect ? cfg.fullPerfectDiscountRefund : cfg.perfectDiscountRefund, 0.0, 0.9);
                            if (!primarySpent.isEmpty() && primarySpent.getCount() > 1 && discount > 0.0) {
                                refundedCount = Math.min(primarySpent.getCount() - 1, Math.max(1, (int) Math.round(primarySpent.getCount() * discount)));
                                giveOrDrop(sp, primarySpent.copyWithCount(refundedCount));
                            }

                            bonusEmeralds = Math.clamp(fullPerfect ? cfg.fullPerfectBonusEmeralds : cfg.perfectBonusEmeralds, 0, 16);
                            if (bonusEmeralds > 0) {
                                giveOrDrop(sp, new ItemStack(Items.EMERALD, bonusEmeralds));
                            }

                            bonusXp = Math.clamp(fullPerfect ? cfg.fullPerfectBonusXp : cfg.perfectBonusXp, 0, 200);
                            if (bonusXp > 0 && sp.level() instanceof ServerLevel sl) {
                                sl.addFreshEntity(new ExperienceOrb(sl, sp.getX(), sp.getY() + 0.5, sp.getZ() + 0.5, bonusXp));
                                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                        sp.getX(), sp.getY() + 1.0, sp.getZ(),
                                        fullPerfect ? 16 : 8, 0.4, 0.4, 0.4, 0.05);
                            }

                            // Also grant temporary emerald-purchase discount on this villager
                            if (trader instanceof Entity villager && RhythmCompat.isVillager(villager)) {
                                PricingMode mode = fullPerfect ? PricingMode.DISCOUNT_FULL_PERFECT : PricingMode.DISCOUNT_PERFECT;
                                recordVillagerModifier(villager, sp, mode, TRADE_DISCOUNT_DURATION_MS);
                                applyCustomPricing(villager, sp);
                            }
                        }

                        if (refundedCount > 0 || bonusEmeralds > 0 || bonusXp > 0) {
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.trading.result.bonus",
                                            tradedName, refundedCount, bonusEmeralds, bonusXp).getString(),
                                    true, bonusXp, 0);
                        }
                        return new RhythmSessionHub.OutcomeDetail(
                                Component.translatable("rhythmcraft.trading.result.vanilla", tradedName).getString(),
                                false, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        returnPayments(sp, level, tradePos, spent0, spent1);
                    }
                }
        );

        if (started) {
            tradeContainer.setItem(0, finalRem0);
            tradeContainer.setItem(1, finalRem1);
            tradeContainer.updateSellItem();
            menu.broadcastChanges();
        }
        return started;
    }

    /**
     * Triggers the trading rhythm minigame when curing a weakened ZombieVillager with a Golden Apple.
     * On PERFECT / FULL_PERFECT, grants maximum emerald discount (down to 1 emerald) on the cured villager
     * while preserving profitable resource-to-emerald buyback trades.
     */
    public static boolean tryStartZombieCure(ServerPlayer player, LivingEntity zombieVillager, InteractionHand hand) {
        RhythmCraftConfig.TradingConfig cfg = RhythmCraftConfig.get().trading;
        if (!cfg.enabled || player == null || zombieVillager == null || !RhythmCompat.isZombieVillager(zombieVillager)) return false;
        if (RhythmSessionHub.hasAnySession(player.getUUID())) return false;
        if (RhythmCompat.isZombieVillagerConverting(zombieVillager) || !zombieVillager.hasEffect(MobEffects.WEAKNESS)) return false;

        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.GOLDEN_APPLE)) return false;

        ItemStack spentApple = player.hasInfiniteMaterials() ? ItemStack.EMPTY : held.copyWithCount(1);
        ServerLevel level = player.level() instanceof ServerLevel sl ? sl : null;
        BlockPos pos = zombieVillager.blockPosition().immutable();

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.TRADING, cfg,
                "rhythmcraft.trading.cure.subtitle", cfg.timbre,
                cfg.baseBpm + 6.0, cfg.baseDurationSec, 0.76, 0.16, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public boolean validateTick(ServerPlayer sp) {
                        return zombieVillager.isAlive()
                                && !zombieVillager.isRemoved()
                                && !RhythmCompat.isZombieVillagerConverting(zombieVillager)
                                && sp.level() == zombieVillager.level()
                                && sp.distanceToSqr(zombieVillager) <= 256.0;
                    }

                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        if (!zombieVillager.isAlive() || zombieVillager.isRemoved() || RhythmCompat.isZombieVillagerConverting(zombieVillager)) {
                            returnPayments(sp, level, pos, spentApple, ItemStack.EMPTY);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.trading.result.refunded").getString(), false, 0, 0);
                        }

                        HitRating.Outcome outcome = eval.outcome();
                        int conversionTicks;
                        String msgKey;
                        boolean bonus = false;

                        if (outcome.isFullPerfect()) {
                            conversionTicks = 200; // 10s accelerated cure
                            PENDING_CURE_GRADES.put(sp.getUUID(), new PendingCureGrade(outcome, System.currentTimeMillis()));
                            msgKey = "rhythmcraft.trading.cure.result.max_discount";
                            bonus = true;
                        } else if (outcome.isPerfectOrBetter()) {
                            conversionTicks = 600; // 30s accelerated cure
                            PENDING_CURE_GRADES.put(sp.getUUID(), new PendingCureGrade(outcome, System.currentTimeMillis()));
                            msgKey = "rhythmcraft.trading.cure.result.max_discount";
                            bonus = true;
                        } else if (outcome.isSuccess()) {
                            conversionTicks = 3600 + zombieVillager.getRandom().nextInt(2401);
                            msgKey = "rhythmcraft.trading.cure.result.success";
                        } else {
                            conversionTicks = 4800;
                            PENDING_CURE_GRADES.put(sp.getUUID(), new PendingCureGrade(outcome, System.currentTimeMillis()));
                            msgKey = outcome.isFullFail()
                                    ? "rhythmcraft.trading.cure.result.full_fail"
                                    : "rhythmcraft.trading.cure.result.fail";
                        }

                        RhythmCompat.startZombieVillagerConverting(zombieVillager, sp.getUUID(), conversionTicks);
                        if (level != null) {
                            level.playSound(null, zombieVillager.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE,
                                    SoundSource.NEUTRAL, 1.0f, bonus ? 1.15f : 0.9f);
                            level.sendParticles(bonus ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SMOKE,
                                    zombieVillager.getX(), zombieVillager.getY() + 1.2, zombieVillager.getZ(),
                                    bonus ? 20 : 10, 0.4, 0.4, 0.4, 0.05);
                        }
                        return new RhythmSessionHub.OutcomeDetail(
                                Component.translatable(msgKey).getString(), bonus, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        returnPayments(sp, level, pos, spentApple, ItemStack.EMPTY);
                    }
                }
        );

        if (started && !player.hasInfiniteMaterials()) {
            held.shrink(1);
            player.inventoryMenu.broadcastChanges();
        }
        return started;
    }

    /**
     * Called from {@code VillagerMixin} right when a ZombieVillager finishes converting into a Villager.
     */
    public static void onVillagerCured(Entity villager, ServerPlayer curer) {
        if (villager == null || curer == null || !RhythmCompat.isVillager(villager)) return;
        PendingCureGrade pending = PENDING_CURE_GRADES.remove(curer.getUUID());
        if (pending == null) return;
        // Ignore stale entries older than 15 minutes
        if (System.currentTimeMillis() - pending.createdAtMs() > 900_000L) return;

        HitRating.Outcome outcome = pending.outcome();
        if (outcome.isPerfectOrBetter()) {
            villager.addTag(TAG_CURE_MAX_PREFIX + curer.getUUID());
            recordVillagerModifier(villager, curer, PricingMode.CURE_MAX_DISCOUNT, 0L);
            applyCustomPricing(villager, curer);
            curer.sendSystemMessage(Component.translatable("rhythmcraft.trading.cure.applied_max"));
        } else if (outcome.isFailure()) {
            PricingMode mode = outcome.isFullFail() ? PricingMode.MARKUP_FULL_FAIL : PricingMode.MARKUP_FAIL;
            long dur = outcome.isFullFail() ? FULL_FAIL_MARKUP_DURATION_MS : FAIL_MARKUP_DURATION_MS;
            recordVillagerModifier(villager, curer, mode, dur);
            applyCustomPricing(villager, curer);
        }
    }

    public static void recordVillagerModifier(Entity villager, Player player, PricingMode mode, long durationMs) {
        if (villager == null || player == null || mode == null || mode == PricingMode.NONE) return;
        long expires = durationMs > 0L ? (System.currentTimeMillis() + durationMs) : 0L;
        ACTIVE_MODIFIERS.put(modKey(villager.getUUID(), player.getUUID()), new PriceModifier(mode, expires));
    }

    public static PricingMode resolvePricingMode(Entity villager, Player player) {
        if (villager == null || player == null) return PricingMode.NONE;
        String key = modKey(villager.getUUID(), player.getUUID());
        PriceModifier mod = ACTIVE_MODIFIERS.get(key);
        long now = System.currentTimeMillis();
        if (mod != null) {
            if (mod.isExpired(now)) {
                ACTIVE_MODIFIERS.remove(key, mod);
            } else {
                return mod.mode();
            }
        }
        if (RhythmCompat.hasEntityTag(villager, TAG_CURE_MAX_PREFIX + player.getUUID())) {
            return PricingMode.CURE_MAX_DISCOUNT;
        }
        return PricingMode.NONE;
    }

    /**
     * Applies RhythmCraft temporary markups, trade discounts, or permanent zombie-cure 1-emerald discounts
     * onto all active offers of {@code villager} for {@code player}.
     */
    public static void applyCustomPricing(Entity villager, Player player) {
        PricingMode mode = resolvePricingMode(villager, player);
        if (mode == PricingMode.NONE) return;
        MerchantOffers offers = RhythmCompat.getVillagerOffers(villager);
        if (offers == null) return;
        for (MerchantOffer offer : offers) {
            applyOfferPricing(offer, mode);
        }
    }

    /**
     * Pure deterministic pricing transform for a single {@link MerchantOffer} (directly unit-testable).
     */
    public static void applyOfferPricing(MerchantOffer offer, PricingMode mode) {
        if (offer == null || mode == null || mode == PricingMode.NONE) return;
        ItemStack baseCostA = offer.getBaseCostA();
        if (baseCostA.isEmpty()) return;
        int baseCount = baseCostA.getCount();
        boolean buysWithEmeralds = baseCostA.is(Items.EMERALD);
        boolean sellsResourcesForEmeralds = !buysWithEmeralds && offer.getResult().is(Items.EMERALD);

        switch (mode) {
            case MARKUP_FAIL -> {
                int extra = Math.max(4, (int) Math.ceil(baseCount * 0.50));
                offer.addToSpecialPriceDiff(extra);
            }
            case MARKUP_FULL_FAIL -> {
                int extra = Math.max(8, baseCount);
                offer.addToSpecialPriceDiff(extra);
            }
            case DISCOUNT_PERFECT -> {
                if (buysWithEmeralds && baseCount > 1) {
                    int cut = Math.max(1, (int) Math.round(baseCount * 0.30));
                    offer.addToSpecialPriceDiff(-Math.min(baseCount - 1, cut));
                }
            }
            case DISCOUNT_FULL_PERFECT -> {
                if (buysWithEmeralds && baseCount > 1) {
                    int cut = Math.max(1, (int) Math.round(baseCount * 0.50));
                    offer.addToSpecialPriceDiff(-Math.min(baseCount - 1, cut));
                }
            }
            case CURE_MAX_DISCOUNT -> {
                if (buysWithEmeralds) {
                    // Maximum discount: reduce emerald price all the way down to 1 emerald!
                    offer.setSpecialPriceDiff(-(baseCount - 1));
                } else if (sellsResourcesForEmeralds && baseCount > 1) {
                    // Keep resource buyback profitable (gentle reduction, never penalized)
                    int friendlyCut = Math.min(baseCount - 1, Math.max(1, baseCount / 4));
                    offer.setSpecialPriceDiff(-friendlyCut);
                }
            }
            case NONE -> {}
        }
    }

    private static ItemStack diffStack(ItemStack before, ItemStack after) {
        if (before.isEmpty()) return ItemStack.EMPTY;
        int spent = before.getCount() - (after.isEmpty() ? 0 : after.getCount());
        return spent > 0 ? before.copyWithCount(spent) : ItemStack.EMPTY;
    }

    private static void returnPayments(ServerPlayer sp, ServerLevel level, BlockPos pos, ItemStack p0, ItemStack p1) {
        if (sp != null && sp.isAlive()) {
            giveOrDrop(sp, p0.copy());
            giveOrDrop(sp, p1.copy());
        } else if (level != null) {
            if (!p0.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, p0.copy()));
            if (!p1.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, p1.copy()));
        }
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            RhythmCompat.dropItem(player, stack);
        }
    }
}
