package com.hs1n.rhythmcraft.feature.fishing;

import com.hs1n.heynightlib.util.ModCompat;
import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmDifficulty;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmMode;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FishingSessionManager {
    private static final Map<Integer, FishingSession> ACTIVE_HOOKS = new ConcurrentHashMap<>();

    private FishingSessionManager() {}

    public static boolean isHookActive(FishingHook hook) {
        if (hook == null || hook.level().isClientSide()) return false;
        FishingSession s = ACTIVE_HOOKS.get(hook.getId());
        return s != null && !s.finished && RhythmSessionHub.hasSessionOf(s.playerId, RhythmFeatureType.FISHING);
    }

    public static Vec3 hookAnchorPos(FishingHook hook) {
        if (hook == null || hook.level().isClientSide()) return null;
        FishingSession s = ACTIVE_HOOKS.get(hook.getId());
        return (s != null && !s.finished) ? s.hookAnchorPos : null;
    }

    public static boolean hasActiveSession(UUID playerId) {
        return RhythmSessionHub.hasSessionOf(playerId, RhythmFeatureType.FISHING);
    }

    public static void abortForHook(FishingHook hook, String reasonKey) {
        if (hook == null || hook.level().isClientSide()) return;
        FishingSession s = ACTIVE_HOOKS.get(hook.getId());
        if (s == null || s.finished) return;
        if (hook.getPlayerOwner() instanceof ServerPlayer player) {
            if (!RhythmSessionHub.abortActive(player, reasonKey, true)) {
                releaseHook(s, true);
            }
        } else {
            releaseHook(s, true);
        }
    }

    public static void tryAutoStartOnBite(FishingHook hook, int nibble, int luck, boolean hasHookedEntity) {
        if (hook == null || hook.level().isClientSide() || !hook.isAlive() || hook.isRemoved()) return;
        if (hasHookedEntity || nibble <= 0) return;
        RhythmCraftConfig.FishingConfig cfg = RhythmCraftConfig.get().fishing;
        if (!cfg.enabled || !cfg.autoStartOnBite) return;
        if (!(hook.getPlayerOwner() instanceof ServerPlayer player) || RhythmSessionHub.hasAnySession(player.getUUID())) return;

        ItemStack rod = player.getMainHandItem();
        if (!(rod.getItem() instanceof FishingRodItem)) {
            rod = player.getOffhandItem();
            if (!(rod.getItem() instanceof FishingRodItem)) return;
        }
        tryStartMinigame(hook, rod, nibble, luck, false);
    }

    public static boolean tryStartMinigame(FishingHook hook, ItemStack rodStack, int nibble, int luck, boolean hasHookedEntity) {
        if (hook == null || hook.level().isClientSide() || !hook.isAlive() || hook.isRemoved()) return false;
        if (!(hook.level() instanceof ServerLevel level)) return false;
        if (!(hook.getPlayerOwner() instanceof ServerPlayer player)) return false;

        if (hasActiveSession(player.getUUID())) {
            RhythmSessionHub.abortActive(player, "rhythmcraft.fishing.abort.recast", true);
            return true;
        }
        if (RhythmSessionHub.hasAnySession(player.getUUID())) return false;
        if (hasHookedEntity || nibble <= 0) return false;
        if (!hasWaterNearHook(level, hook, hook.position())) return false;

        RhythmCraftConfig.FishingConfig cfg = RhythmCraftConfig.get().fishing;
        if (!cfg.enabled) return false;
        if (player.isSpectator() || (!cfg.allowInCreative && player.isCreative())) return false;

        InteractionHand rodHand;
        if (player.getMainHandItem() == rodStack || player.getMainHandItem().getItem() instanceof FishingRodItem) {
            rodHand = InteractionHand.MAIN_HAND;
        } else if (player.getOffhandItem() == rodStack || player.getOffhandItem().getItem() instanceof FishingRodItem) {
            rodHand = InteractionHand.OFF_HAND;
        } else {
            return false;
        }

        float effectiveLuck = luck + player.getLuck();
        List<ItemStack> preRolledLoot = FishingLoot.rollLoot(level, hook, rodStack, effectiveLuck, BuiltInLootTables.FISHING);
        FishingTier tier = FishingLoot.classifyTier(preRolledLoot);
        FishingCatchPreview catchPreview = FishingLoot.detectCatchPreview(preRolledLoot, tier);
        RhythmCraftConfig.TierProfile tp = cfg.tierProfile(tier);

        if (!tp.enabled) {
            FishingLoot.deliverVanillaCatch(player, level, hook, rodStack, rodHand, preRolledLoot);
            return true;
        }

        RhythmDifficulty diff = cfg.resolvedDifficulty();
        String timbre = cfg.timbreFor(FishingLoot.detectEnvironment(level, hook.blockPosition()));
        int laneCount = Math.clamp(cfg.laneCount, 2, 6);
        int activeLanes = Math.clamp(tp.activeLanes, 1, laneCount);
        RhythmPattern.Params params = new RhythmPattern.Params(
                diff.scaleBpm(tp.bpm), tp.durationSec, diff.scaleDensity(tp.noteDensity), tp.syncopationRatio,
                tp.tempoChanges, tp.tempoChangeMultiplier, tp.trapPauseChance,
                laneCount, activeLanes
        );

        RhythmMode mode = cfg.resolvedMode();
        double extraParam = cfg.duel.feintRatioFor(tier);

        double perfectWin = Math.clamp(diff.scaleWindow(cfg.perfectWindowMs), 15.0, 250.0);
        double goodWin = Math.max(perfectWin + 20.0, Math.clamp(diff.scaleWindow(cfg.goodWindowMs), 35.0, 400.0));
        HitRating.EvalConfig evalCfg = new HitRating.EvalConfig(
                perfectWin, goodWin, cfg.comboMultiplierStep, cfg.maxRewardMultiplier,
                cfg.successAccuracyThreshold, cfg.perfectAccuracyThreshold, cfg.perfectComboRatioThreshold,
                cfg.xpLossPerMiss, cfg.baseCatchXp, cfg.perfectBonusXp, cfg.minPressIntervalMs
        );

        int countdownMs = Math.clamp(cfg.startCountdownSec, 0, 10) * 1000;
        FishingSession session = new FishingSession(
                player.getUUID(), hook, level, rodHand, RhythmCompat.getSelectedSlot(player.getInventory()),
                effectiveLuck, mode, tier, timbre, preRolledLoot,
                cfg.perfectBonusDropChance, cfg.allowInCreative, cfg.abortOnDamage, cfg.announceRareCatch,
                cfg.waterLostGraceTicks
        );

        ACTIVE_HOOKS.put(hook.getId(), session);
        boolean started = RhythmSessionHub.startDetailed(
                player, RhythmFeatureType.FISHING, mode, extraParam,
                tier.translationKey(), tier.accentColor(), timbre,
                params, evalCfg, cfg.noteScrollTimeMs, countdownMs,
                cfg.sessionTimeoutMs + countdownMs, cfg.maxLatencyToleranceMs,
                catchPreview.id(),
                createHandler(session)
        );
        if (!started) {
            releaseHook(session, false);
            return false;
        }

        hook.setDeltaMovement(Vec3.ZERO);
        FishingLoot.spawnStartSplash(level, hook);
        return true;
    }

    private static RhythmSessionHub.SessionHandler createHandler(FishingSession session) {
        return new RhythmSessionHub.SessionHandler() {
            @Override
            public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer player, HitRating.EvalResult result) {
                releaseHook(session, false);
                FishingHook hook = session.hookRef.get();
                ServerLevel level = session.levelRef.get();

                if (!player.isAlive() || player.isSpectator() || (!session.allowInCreative && player.isCreative())
                        || level == null || player.level() != level
                        || hook == null || !hook.isAlive() || hook.isRemoved()) {
                    discardHook(hook);
                    session.invalidFinishReason = "rhythmcraft.fishing.abort.hook_lost";
                    return null;
                }

                ItemStack rod = player.getItemInHand(session.rodHand);
                if (rod.isEmpty() || !(rod.getItem() instanceof FishingRodItem)
                        || (session.rodHand == InteractionHand.MAIN_HAND && RhythmCompat.getSelectedSlot(player.getInventory()) != session.initialSlot)) {
                    discardHook(hook);
                    session.invalidFinishReason = "rhythmcraft.fishing.abort.rod_changed";
                    return null;
                }

                return applyReward(player, level, hook, rod, session, result);
            }

            @Override
            public void onAbort(ServerPlayer player, boolean disconnected) {
                FishingHook hook = session.hookRef.get();
                ServerLevel level = session.levelRef.get();
                releaseHook(session, false);
                if (!disconnected && hook != null && level != null && hook.isAlive()) {
                    FishingLoot.spawnOutcomeEffects(level, hook.position(), session.mode, session.timbreName, session.tier, HitRating.Outcome.FAIL);
                }
                discardHook(hook);
            }

            @Override
            public String tickAbortReason(ServerPlayer player) {
                if (player.isSpectator() || (!session.allowInCreative && player.isCreative())) {
                    return "rhythmcraft.fishing.abort.gamemode";
                }
                ServerLevel level = session.levelRef.get();
                FishingHook hook = session.hookRef.get();
                if (level == null || player.level() != level || hook == null || !hook.isAlive() || hook.isRemoved()
                        || player.fishing != hook || hook.distanceToSqr(player) > 1024.0) {
                    return "rhythmcraft.fishing.abort.hook_lost";
                }
                if (hasWaterNearHook(level, hook, session.hookAnchorPos)) {
                    session.outOfWaterStreakTicks = 0;
                } else if (++session.outOfWaterStreakTicks >= session.waterLostGraceTicks) {
                    return "rhythmcraft.fishing.abort.water_lost";
                }
                ItemStack rod = player.getItemInHand(session.rodHand);
                boolean wrongSlot = session.rodHand == InteractionHand.MAIN_HAND
                        && RhythmCompat.getSelectedSlot(player.getInventory()) != session.initialSlot;
                if (rod.isEmpty() || !(rod.getItem() instanceof FishingRodItem) || wrongSlot) {
                    return "rhythmcraft.fishing.abort.rod_changed";
                }
                return null;
            }

            @Override
            public boolean abortOnDamage() {
                return session.abortOnDamage;
            }

            @Override
            public String damageAbortReason() {
                return "rhythmcraft.fishing.abort.damaged";
            }

            @Override
            public String timeoutAbortReason() {
                return "rhythmcraft.fishing.abort.timeout";
            }

            @Override
            public String deathAbortReason() {
                return "rhythmcraft.fishing.abort.died";
            }

            @Override
            public String dimensionAbortReason() {
                return "rhythmcraft.fishing.abort.dimension";
            }

            @Override
            public String invalidFinishAbortReason() {
                return session.invalidFinishReason;
            }
        };
    }

    private static RhythmSessionHub.OutcomeDetail applyReward(
            ServerPlayer player, ServerLevel level, FishingHook hook, ItemStack rod,
            FishingSession session, HitRating.EvalResult result
    ) {
        Vec3 bobberPos = hook.position();
        int actualXpLost = result.xpLost() > 0 ? deductVanillaXp(player, result.xpLost()) : 0;

        List<ItemStack> awarded = new ArrayList<>();
        boolean upgradedDrop = false;

        if (result.outcome().isSuccess()) {
            for (ItemStack s : session.preRolledLoot) {
                if (!s.isEmpty()) awarded.add(s.copy());
            }
            boolean rollBonus = result.outcome().isFullPerfect()
                    || (result.outcome().isPerfectOrBetter()
                    && session.perfectBonusDropChance > 0.0
                    && level.getRandom().nextDouble() < session.perfectBonusDropChance);
            if (rollBonus) {
                List<ItemStack> bonus = FishingLoot.rollLoot(level, hook, rod, session.hookLuck + 1.0f, BuiltInLootTables.FISHING_TREASURE);
                if (bonus.isEmpty()) {
                    bonus = FishingLoot.rollLoot(level, hook, rod, session.hookLuck, BuiltInLootTables.FISHING);
                }
                for (ItemStack b : bonus) {
                    if (!b.isEmpty()) {
                        awarded.add(b.copy());
                        upgradedDrop = true;
                    }
                }
            }

            FishingLoot.spawnAwardedItems(player, level, hook, rod, awarded);

            if (result.xpGained() > 0) {
                level.addFreshEntity(new ExperienceOrb(level, player.getX(), player.getY() + 0.5, player.getZ() + 0.5, result.xpGained()));
                ModCompat.ifLoaded("life_xp_challenge", () ->
                        Rhythmcraft.LOGGER.debug("Awarded {} rhythm fishing XP to {} (life_xp_challenge detected).",
                                result.xpGained(), player.getScoreboardName())
                );
            }
        }

        rod.hurtAndBreak(1, player, session.rodHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        discardHook(hook);
        FishingLoot.spawnOutcomeEffects(level, bobberPos, session.mode, session.timbreName, session.tier, result.outcome());

        String summary = FishingLoot.formatSummary(awarded);
        if (session.announceRareCatch && result.outcome().isSuccess() && !summary.isEmpty()
                && (session.tier == FishingTier.RARE || (result.outcome().isPerfectOrBetter() && session.tier == FishingTier.TREASURE))) {
            Component msg = Component.translatable("rhythmcraft.fishing.announce_rare", player.getDisplayName(), summary)
                    .withStyle(ChatFormatting.GOLD);
            for (ServerPlayer other : level.players()) {
                other.sendSystemMessage(msg);
            }
        }

        return new RhythmSessionHub.OutcomeDetail(summary, upgradedDrop, result.xpGained(), actualXpLost);
    }

    private static int deductVanillaXp(ServerPlayer player, int amount) {
        int total = totalXpOf(player);
        int deducted = Math.min(total, Math.max(0, amount));
        if (deducted > 0) {
            player.giveExperiencePoints(-deducted);
        }
        return deducted;
    }

    private static int totalXpOf(Player player) {
        int lvl = player.experienceLevel;
        int base;
        if (lvl <= 16) {
            base = lvl * lvl + 6 * lvl;
        } else if (lvl <= 31) {
            base = (int) (2.5 * lvl * lvl - 40.5 * lvl + 360);
        } else {
            base = (int) (4.5 * lvl * lvl - 162.5 * lvl + 2220);
        }
        return base + Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
    }

    private static boolean hasWaterNearHook(ServerLevel level, FishingHook hook, Vec3 anchorPos) {
        if (hook.isInWater()) return true;
        BlockPos pos = hook.blockPosition();
        if (level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos.below()).is(FluidTags.WATER)) {
            return true;
        }
        if (level.getFluidState(BlockPos.containing(hook.getX(), hook.getY() - 0.35, hook.getZ())).is(FluidTags.WATER)) {
            return true;
        }
        if (anchorPos != null) {
            BlockPos ab = BlockPos.containing(anchorPos.x, anchorPos.y - 0.15, anchorPos.z);
            return level.getFluidState(ab).is(FluidTags.WATER) || level.getFluidState(ab.below()).is(FluidTags.WATER);
        }
        return false;
    }

    private static void releaseHook(FishingSession session, boolean discard) {
        session.finished = true;
        ACTIVE_HOOKS.remove(session.hookEntityId, session);
        if (discard) {
            discardHook(session.hookRef.get());
        }
    }

    private static void discardHook(FishingHook hook) {
        if (hook != null && !hook.isRemoved()) hook.discard();
    }
}
