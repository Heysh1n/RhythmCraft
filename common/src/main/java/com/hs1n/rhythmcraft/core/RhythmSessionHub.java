package com.hs1n.rhythmcraft.core;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import dev.architectury.networking.NetworkManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class RhythmSessionHub {
    public record OutcomeDetail(String summaryText, boolean bonusTriggered, int xpGained, int xpLost) {}

    public interface SessionHandler {
        OutcomeDetail onComplete(ServerPlayer player, HitRating.EvalResult result);
        void onAbort(ServerPlayer player, boolean disconnected);

        default boolean validateTick(ServerPlayer player) { return true; }
        default String tickAbortReason(ServerPlayer player) {
            return validateTick(player) ? null : "rhythmcraft.session.aborted";
        }
        default boolean abortOnDamage() { return false; }
        default String damageAbortReason() { return "rhythmcraft.session.aborted"; }
        default String timeoutAbortReason() { return "rhythmcraft.session.aborted"; }
        default String deathAbortReason() { return "rhythmcraft.session.aborted"; }
        default String dimensionAbortReason() { return "rhythmcraft.session.aborted"; }
        default String invalidFinishAbortReason() { return "rhythmcraft.session.aborted"; }
    }

    private static final class ActiveEntry {
        final long sessionId;
        final RhythmFeatureType feature;
        final UUID playerId;
        final long seed;
        final RhythmMode mode;
        final double extraParam;
        final RhythmPattern.Params params;
        final HitRating.EvalConfig evalConfig;
        final int countdownMs;
        final int timeoutMs;
        final int maxLatencyMs;
        final long startedAtMs;
        final int totalDurationMs;
        final int lastEventTimeMs;
        final SessionHandler handler;
        volatile boolean finished;

        ActiveEntry(long sessionId, RhythmFeatureType feature, UUID playerId, long seed, RhythmMode mode,
                    double extraParam, RhythmPattern.Params params, HitRating.EvalConfig evalConfig,
                    int countdownMs, int timeoutMs, int maxLatencyMs, long startedAtMs,
                    int totalDurationMs, int lastEventTimeMs, SessionHandler handler) {
            this.sessionId = sessionId;
            this.feature = feature;
            this.playerId = playerId;
            this.seed = seed;
            this.mode = mode;
            this.extraParam = extraParam;
            this.params = params;
            this.evalConfig = evalConfig;
            this.countdownMs = countdownMs;
            this.timeoutMs = timeoutMs;
            this.maxLatencyMs = maxLatencyMs;
            this.startedAtMs = startedAtMs;
            this.totalDurationMs = totalDurationMs;
            this.lastEventTimeMs = lastEventTimeMs;
            this.handler = handler;
        }
    }

    private static final AtomicLong IDS = new AtomicLong(100_000L);
    private static final SecureRandom RNG = new SecureRandom();
    private static final Map<UUID, ActiveEntry> ACTIVE = new ConcurrentHashMap<>();

    private RhythmSessionHub() {}

    public static boolean hasAnySession(UUID playerId) {
        ActiveEntry e = ACTIVE.get(playerId);
        return e != null && !e.finished;
    }

    public static boolean hasSessionOf(UUID playerId, RhythmFeatureType feature) {
        ActiveEntry e = ACTIVE.get(playerId);
        return e != null && !e.finished && e.feature == feature;
    }

    public static boolean start(
            ServerPlayer player,
            RhythmFeatureType feature,
            RhythmCraftConfig.ModuleSection section,
            String subtitleKey,
            String timbre,
            double baseBpm,
            int durationSec,
            double noteDensity,
            double syncopationRatio,
            double extraParam,
            SessionHandler handler
    ) {
        if (player == null || section == null) return false;

        RhythmDifficulty diff = section.resolvedDifficulty();
        int laneCount = Math.clamp(RhythmCraftConfig.get().fishing.laneCount, 2, 6);
        RhythmPattern.Params params = new RhythmPattern.Params(
                diff.scaleBpm(baseBpm),
                Math.clamp(durationSec, 8, 30),
                diff.scaleDensity(noteDensity),
                Math.clamp(syncopationRatio, 0.0, 0.8),
                diff == RhythmDifficulty.HARD,
                diff == RhythmDifficulty.HARD ? 1.12 : 1.0,
                diff == RhythmDifficulty.HARD ? 0.12 : 0.04,
                laneCount,
                Math.min(4, laneCount)
        );

        RhythmMode mode = section.resolvedMode();
        double modeExtra = extraParam;
        double perfectWin = diff.scaleWindow(section.perfectWindowMs);
        double goodWin = Math.max(perfectWin + 20.0, diff.scaleWindow(section.goodWindowMs));
        HitRating.EvalConfig evalCfg = new HitRating.EvalConfig(
                perfectWin, goodWin, section.comboMultiplierStep, section.maxRewardMultiplier,
                section.successAccuracyThreshold, section.perfectAccuracyThreshold, section.perfectComboRatioThreshold,
                0, 0, 0, section.minPressIntervalMs
        );

        int countdownMs = Math.clamp(section.startCountdownSec, 0, 5) * 1000;
        return startDetailed(
                player, feature, mode, modeExtra, subtitleKey, feature.accentColor(), timbre,
                params, evalCfg, section.noteScrollTimeMs, countdownMs,
                section.sessionTimeoutMs + countdownMs, section.maxLatencyToleranceMs, handler
        );
    }

    public static boolean startDetailed(
            ServerPlayer player,
            RhythmFeatureType feature,
            RhythmMode mode,
            double modeExtraParam,
            String subtitleKey,
            int accentColor,
            String timbre,
            RhythmPattern.Params params,
            HitRating.EvalConfig evalCfg,
            int noteScrollTimeMs,
            int countdownMs,
            int baseTimeoutMs,
            int maxLatencyMs,
            SessionHandler handler
    ) {
        return startDetailed(
                player, feature, mode, modeExtraParam, subtitleKey, accentColor, timbre,
                params, evalCfg, noteScrollTimeMs, countdownMs, baseTimeoutMs, maxLatencyMs,
                "", handler
        );
    }

    public static boolean startDetailed(
            ServerPlayer player,
            RhythmFeatureType feature,
            RhythmMode mode,
            double modeExtraParam,
            String subtitleKey,
            int accentColor,
            String timbre,
            RhythmPattern.Params params,
            HitRating.EvalConfig evalCfg,
            int noteScrollTimeMs,
            int countdownMs,
            int baseTimeoutMs,
            int maxLatencyMs,
            String catchPreviewId,
            SessionHandler handler
    ) {
        if (player == null || feature == null || handler == null || hasAnySession(player.getUUID())) return false;
        if (!NetworkManager.canPlayerReceive(player, RhythmPayloads.StartSessionPayload.TYPE)) {
            Rhythmcraft.LOGGER.debug("Skipping {} session for {}: client lacks rhythmcraft payload channel.",
                    feature.id(), player.getScoreboardName());
            return false;
        }

        long sessionId = IDS.getAndIncrement();
        long seed = RNG.nextLong();
        RhythmMode resolvedMode = (mode != null ? mode : RhythmMode.PIANO).resolvePlayable(RNG);
        double extra = resolvedMode == RhythmMode.DUEL ? modeExtraParam : 0.0;
        RhythmPattern.Summary summary = RhythmPattern.summarize(resolvedMode, seed, params, extra);

        long now = System.currentTimeMillis();
        int clampedCountdown = Math.max(0, countdownMs);
        int timeoutMs = Math.max(baseTimeoutMs, clampedCountdown + summary.totalDurationMs() + maxLatencyMs + 5000);

        ActiveEntry entry = new ActiveEntry(
                sessionId, feature, player.getUUID(), seed, resolvedMode, extra, params, evalCfg,
                clampedCountdown, timeoutMs, maxLatencyMs, now,
                summary.totalDurationMs(), summary.lastTimeMs(), handler
        );
        ACTIVE.put(player.getUUID(), entry);

        NetworkManager.sendToPlayer(player, new RhythmPayloads.StartSessionPayload(
                sessionId, feature.ordinal(), seed, resolvedMode.id(), extra,
                subtitleKey, accentColor, timbre, params,
                evalCfg.perfectWindowMs(), evalCfg.goodWindowMs(),
                evalCfg.comboMultiplierStep(), evalCfg.maxRewardMultiplier(),
                evalCfg.xpLossPerMiss(), evalCfg.baseCatchXp(), evalCfg.perfectBonusXp(),
                noteScrollTimeMs, clampedCountdown, now,
                catchPreviewId != null ? catchPreviewId : ""
        ));
        return true;
    }

    public static boolean abortActive(ServerPlayer player, String reasonKey, boolean notifyClient) {
        if (player == null) return false;
        ActiveEntry entry = ACTIVE.get(player.getUUID());
        if (entry == null || entry.finished) return false;
        if (notifyClient) {
            abortServer(player, entry, reasonKey);
        } else {
            entry.finished = true;
            ACTIVE.remove(entry.playerId, entry);
            entry.handler.onAbort(player, false);
        }
        return true;
    }

    public static void handleFinish(ServerPlayer player, RhythmPayloads.FinishSessionPayload payload) {
        if (player == null || payload == null) return;
        ActiveEntry entry = ACTIVE.get(player.getUUID());
        if (entry == null || entry.finished
                || entry.sessionId != payload.sessionId()
                || entry.feature.ordinal() != payload.featureOrdinal()) {
            return;
        }
        entry.finished = true;
        ACTIVE.remove(player.getUUID(), entry);

        long elapsed = System.currentTimeMillis() - (entry.startedAtMs + entry.countdownMs);
        long minAllowed = Math.max(800L, entry.lastEventTimeMs - entry.maxLatencyMs);
        long maxAllowed = (long) entry.totalDurationMs + entry.maxLatencyMs + 3000L;

        HitRating.EvalResult eval;
        if (elapsed < minAllowed || elapsed > maxAllowed) {
            Rhythmcraft.LOGGER.warn("Suspicious {} timing for {}: elapsed={}ms (allowed {}..{}ms)",
                    entry.feature.id(), player.getScoreboardName(), elapsed, minAllowed, maxAllowed);
            int count = RhythmPattern.summarize(entry.mode, entry.seed, entry.params, entry.extraParam).targetCount();
            eval = new HitRating.EvalResult(HitRating.Outcome.FAIL, count, 0, 0, count, 0, 0, 0.0, 1.0, 0, 0);
        } else {
            eval = RhythmPattern.evaluate(entry.mode, entry.seed, entry.params, entry.extraParam, payload.inputs(), entry.evalConfig);
        }

        OutcomeDetail detail = entry.handler.onComplete(player, eval);
        if (detail == null) {
            String reason = entry.handler.invalidFinishAbortReason();
            sendServerAbort(player, entry.sessionId, entry.feature, reason);
            if (reason != null && !reason.isEmpty()) {
                RhythmCompat.sendOverlay(player, Component.translatable(reason).withStyle(ChatFormatting.RED));
            }
            return;
        }
        if (NetworkManager.canPlayerReceive(player, RhythmPayloads.SessionResultPayload.TYPE)) {
            NetworkManager.sendToPlayer(player, new RhythmPayloads.SessionResultPayload(
                    entry.sessionId, entry.feature.ordinal(), eval.outcome().ordinal(),
                    eval.totalTargets(), eval.perfectCount(), eval.goodCount(), eval.missCount(),
                    eval.maxCombo(), eval.accuracy(), eval.rewardMultiplier(),
                    detail.xpGained(), detail.xpLost(), detail.summaryText(), detail.bonusTriggered()
            ));
        }
        sendSessionMiniReport(player, entry.feature, eval, detail);
    }

    private static void sendSessionMiniReport(
            ServerPlayer player,
            RhythmFeatureType feature,
            HitRating.EvalResult eval,
            OutcomeDetail detail
    ) {
        if (player == null || eval == null) return;
        SessionGrade grade = SessionGrade.fromOutcome(eval.outcome());
        int pct = (int) Math.round(eval.accuracy() * 100.0);
        ChatFormatting gradeColor = switch (grade) {
            case FULL_PERFECT -> ChatFormatting.LIGHT_PURPLE;
            case PERFECT -> ChatFormatting.GOLD;
            case SUCCESS -> ChatFormatting.GREEN;
            case FAIL -> ChatFormatting.RED;
            case FULL_FAIL -> ChatFormatting.DARK_RED;
        };
        Component header = Component.literal("[RhythmCraft] ").withStyle(ChatFormatting.AQUA)
                .append(Component.translatable(feature.translationKey()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                .append(Component.literal(" • ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(grade.labelKey()).withStyle(gradeColor, ChatFormatting.BOLD))
                .append(Component.literal(" (" + pct + "%) ").withStyle(ChatFormatting.GRAY))
                .append(Component.translatable("rhythmcraft.report.counts",
                        eval.perfectCount(), eval.goodCount(), eval.missCount()).withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(header);
        if (detail != null && detail.summaryText() != null && !detail.summaryText().isBlank()) {
            player.sendSystemMessage(Component.literal("  ↳ ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(detail.summaryText()).withStyle(
                            grade == SessionGrade.FULL_FAIL || grade == SessionGrade.FAIL
                                    ? ChatFormatting.RED
                                    : (detail.bonusTriggered() ? ChatFormatting.YELLOW : ChatFormatting.GRAY)
                    )));
        }
    }

    public static void handleAbort(ServerPlayer player, RhythmPayloads.ClientAbortPayload payload) {
        if (player == null || payload == null) return;
        ActiveEntry entry = ACTIVE.get(player.getUUID());
        if (entry == null || entry.finished || entry.sessionId != payload.sessionId()) return;
        entry.finished = true;
        ACTIVE.remove(player.getUUID(), entry);
        entry.handler.onAbort(player, false);
    }

    public static void tickServer(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, ActiveEntry> pair : new ArrayList<>(ACTIVE.entrySet())) {
            ActiveEntry entry = pair.getValue();
            if (entry.finished) {
                ACTIVE.remove(pair.getKey(), entry);
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(pair.getKey());
            if (player == null || player.hasDisconnected()) {
                entry.finished = true;
                ACTIVE.remove(pair.getKey(), entry);
                entry.handler.onAbort(player, true);
                continue;
            }
            if (!player.isAlive()) {
                abortServer(player, entry, entry.handler.deathAbortReason());
                continue;
            }
            if (now - entry.startedAtMs > entry.timeoutMs) {
                abortServer(player, entry, entry.handler.timeoutAbortReason());
                continue;
            }
            String tickReason = entry.handler.tickAbortReason(player);
            if (tickReason != null) {
                abortServer(player, entry, tickReason);
            }
        }
    }

    public static void onPlayerQuit(ServerPlayer player) {
        if (player == null) return;
        ActiveEntry entry = ACTIVE.remove(player.getUUID());
        if (entry != null && !entry.finished) {
            entry.finished = true;
            entry.handler.onAbort(player, true);
        }
    }

    public static void onPlayerDeath(ServerPlayer player) {
        if (player == null) return;
        ActiveEntry entry = ACTIVE.remove(player.getUUID());
        if (entry != null && !entry.finished) {
            abortServer(player, entry, entry.handler.deathAbortReason());
        }
    }

    public static void onPlayerChangeDimension(ServerPlayer player) {
        if (player == null) return;
        ActiveEntry entry = ACTIVE.remove(player.getUUID());
        if (entry != null && !entry.finished) {
            abortServer(player, entry, entry.handler.dimensionAbortReason());
        }
    }

    public static void onPlayerDamaged(ServerPlayer player) {
        if (player == null) return;
        ActiveEntry entry = ACTIVE.get(player.getUUID());
        if (entry != null && !entry.finished && entry.handler.abortOnDamage()) {
            abortServer(player, entry, entry.handler.damageAbortReason());
        }
    }

    public static void clearAll() {
        for (ActiveEntry entry : ACTIVE.values()) {
            entry.finished = true;
            entry.handler.onAbort(null, true);
        }
        ACTIVE.clear();
    }

    private static void abortServer(ServerPlayer player, ActiveEntry entry, String reasonKey) {
        entry.finished = true;
        ACTIVE.remove(entry.playerId, entry);
        entry.handler.onAbort(player, false);
        if (player != null) {
            sendServerAbort(player, entry.sessionId, entry.feature, reasonKey);
            if (reasonKey != null && !reasonKey.isEmpty()) {
                RhythmCompat.sendOverlay(player, Component.translatable(reasonKey).withStyle(ChatFormatting.RED));
            }
        }
    }

    private static void sendServerAbort(ServerPlayer player, long sessionId, RhythmFeatureType feature, String reasonKey) {
        if (player != null && NetworkManager.canPlayerReceive(player, RhythmPayloads.ServerAbortPayload.TYPE)) {
            NetworkManager.sendToPlayer(player, new RhythmPayloads.ServerAbortPayload(
                    sessionId, feature.ordinal(), reasonKey != null ? reasonKey : ""));
        }
    }
}
