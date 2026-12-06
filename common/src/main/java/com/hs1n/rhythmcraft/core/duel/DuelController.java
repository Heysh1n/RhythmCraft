package com.hs1n.rhythmcraft.core.duel;

import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DuelController {
    enum Feedback { NONE, PERFECT, GOOD, MISS, FEINT_BAITED }
    public record PerfectParryBurst(int dir, int perfectStreak) {}

    static final int PERFECT_FLASH_MS = 230;
    static final int PERFECT_SPARK_MS = 340;
    static final int GOOD_FLASH_MS = 180;
    static final int MISS_FLASH_MS = 220;
    static final int BAITED_FLASH_MS = 280;
    static final int FEINT_FADE_MS = 120;

    static final class BandState {
        final int[] eventIdx = new int[RhythmPattern.DUEL_DIRS];
        final float[] intensity = new float[RhythmPattern.DUEL_DIRS];
        final boolean[] isFeint = new boolean[RhythmPattern.DUEL_DIRS];
        final float[] sweepU = new float[RhythmPattern.DUEL_DIRS];
        final boolean[] inHitWindow = new boolean[RhythmPattern.DUEL_DIRS];
        final boolean[] inPerfectWindow = new boolean[RhythmPattern.DUEL_DIRS];
        final int[] streakRem = new int[RhythmPattern.DUEL_DIRS];
        final boolean[] showStreak = new boolean[RhythmPattern.DUEL_DIRS];

        BandState() {
            Arrays.fill(eventIdx, -1);
            Arrays.fill(sweepU, -1.0f);
        }
    }

    private final RhythmPayloads.StartSessionPayload payload;
    private final RhythmPattern.DuelChart chart;
    private final int countdownMs;
    private final int approachMs;
    private final int visualOffsetMs;
    private final long startNano;

    final int[] approachStartMs;
    private final int[] streakRemaining;
    private final boolean[] partOfStreak;

    private final List<HitRating.NoteInput> inputs = new ArrayList<>();
    private final List<PerfectParryBurst> pendingPerfectBursts = new ArrayList<>();
    final boolean[] resolved;
    private final boolean[] baited;
    private final boolean[] feintCuePlayed;
    private final boolean[] peakTickPlayed;

    final Feedback[] edgeFeedback = new Feedback[RhythmPattern.DUEL_DIRS];
    final int[] feedbackStartMs = new int[RhythmPattern.DUEL_DIRS];
    final int[] feedbackDurationMs = new int[RhythmPattern.DUEL_DIRS];
    final int[] sparkStartMs = new int[RhythmPattern.DUEL_DIRS];
    final int[] sparkSeed = new int[RhythmPattern.DUEL_DIRS];

    private int lastCountdownSec = -1;
    private boolean goCued;
    int goBannerUntilMs = -1;
    private int nextBeatIdx;
    private boolean tempoShiftCued;
    int tempoBannerUntilMs = -1;

    int combo, maxCombo, perfects, goods, misses, extraMisses, perfectStreak;
    int lastLungeDir = -1;
    int lastLungeUntilMs = -1;
    String judgeKey = "";
    int judgeColor = 0xFFFFFFFF;
    int judgeUntilMs = -1;

    public DuelController(RhythmPayloads.StartSessionPayload payload, RhythmPattern.DuelChart chart,
                          int countdownMs, int approachMs, int minGapMs, int visualOffsetMs) {
        this.payload = payload;
        this.chart = chart;
        this.countdownMs = countdownMs;
        this.approachMs = Math.clamp(approachMs, 200, 2500);
        this.visualOffsetMs = Math.clamp(visualOffsetMs, -150, 150);
        this.startNano = System.nanoTime();
        this.goCued = countdownMs <= 0;

        int n = chart.events().size();
        this.resolved = new boolean[n];
        this.baited = new boolean[n];
        this.feintCuePlayed = new boolean[n];
        this.peakTickPlayed = new boolean[n];
        this.approachStartMs = new int[n];
        this.streakRemaining = new int[n];
        this.partOfStreak = new boolean[n];

        Arrays.fill(edgeFeedback, Feedback.NONE);
        Arrays.fill(feedbackStartMs, Integer.MIN_VALUE / 4);
        Arrays.fill(sparkStartMs, Integer.MIN_VALUE / 4);
        computeSchedule(Math.clamp(minGapMs, 40, 400));
    }

    private void computeSchedule(int minGapMs) {
        List<RhythmPattern.DuelEvent> events = chart.events();
        int n = events.size();
        int[] prevTime = new int[RhythmPattern.DUEL_DIRS];
        Arrays.fill(prevTime, Integer.MIN_VALUE);

        for (int i = 0; i < n; i++) {
            RhythmPattern.DuelEvent ev = events.get(i);
            int dir = Math.clamp(ev.direction(), 0, RhythmPattern.DUEL_DIRS - 1);
            int tHit = ev.timeMs();
            int baseStart = tHit - approachMs;
            if (prevTime[dir] != Integer.MIN_VALUE) {
                int delta = tHit - prevTime[dir];
                int gap = delta <= 0 ? 30 : (delta < minGapMs + 140 ? Math.max(30, Math.min(minGapMs, delta / 3)) : minGapMs);
                approachStartMs[i] = Math.min(tHit - 40, Math.max(baseStart, prevTime[dir] + gap));
            } else {
                approachStartMs[i] = baseStart;
            }
            prevTime[dir] = tHit;
        }

        int maxGap = approachMs + 400;
        for (int i = n - 1; i >= 0; i--) {
            RhythmPattern.DuelEvent ev = events.get(i);
            if (ev.feint()) continue;
            int nextSame = -1;
            boolean interrupted = false;
            for (int j = i + 1; j < n; j++) {
                RhythmPattern.DuelEvent next = events.get(j);
                if (next.feint()) continue;
                if (next.direction() == ev.direction()) {
                    if (next.timeMs() - ev.timeMs() <= maxGap) nextSame = j;
                    break;
                } else if (next.timeMs() > ev.timeMs()) {
                    interrupted = true;
                    break;
                }
            }
            streakRemaining[i] = (!interrupted && nextSame >= 0) ? streakRemaining[nextSame] + 1 : 1;
        }

        int[] activeRun = new int[RhythmPattern.DUEL_DIRS];
        for (int i = 0; i < n; i++) {
            RhythmPattern.DuelEvent ev = events.get(i);
            if (ev.feint()) continue;
            int dir = Math.clamp(ev.direction(), 0, RhythmPattern.DUEL_DIRS - 1);
            if (streakRemaining[i] >= 2) {
                partOfStreak[i] = true;
                activeRun[dir] = streakRemaining[i] - 1;
            } else if (activeRun[dir] > 0) {
                partOfStreak[i] = true;
                activeRun[dir] = 0;
            }
        }
    }

    public int totalElapsedMs() {
        return (int) ((System.nanoTime() - startNano) / 1_000_000L);
    }

    public int visualOffsetMs() {
        return visualOffsetMs;
    }

    public List<HitRating.NoteInput> recordedInputs() {
        return inputs;
    }

    public int totalMisses() {
        return misses + extraMisses;
    }

    public int perfectStreak() {
        return perfectStreak;
    }

    public List<PerfectParryBurst> drainPerfectBursts() {
        if (pendingPerfectBursts.isEmpty()) return List.of();
        List<PerfectParryBurst> out = new ArrayList<>(pendingPerfectBursts);
        pendingPerfectBursts.clear();
        return out;
    }

    public boolean update() {
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        int visualMs = elapsedMs + visualOffsetMs;

        if (elapsedMs < 0) {
            int secLeft = (int) Math.ceil((countdownMs - totalMs) / 1000.0);
            if (secLeft > 0 && secLeft != lastCountdownSec) {
                lastCountdownSec = secLeft;
                RhythmSoundPlayer.playCountdownTick(false);
            }
            return false;
        }
        if (!goCued) {
            goCued = true;
            goBannerUntilMs = totalMs + 550;
            RhythmSoundPlayer.playCountdownTick(true);
        }

        List<RhythmPattern.BeatMarker> beats = chart.beats();
        while (nextBeatIdx < beats.size() && beats.get(nextBeatIdx).timeMs() <= elapsedMs) {
            RhythmSoundPlayer.playMetronome(beats.get(nextBeatIdx++).downbeat());
        }

        if (!tempoShiftCued && chart.tempoShiftTimeMs() > 0 && elapsedMs >= chart.tempoShiftTimeMs()) {
            tempoShiftCued = true;
            tempoBannerUntilMs = totalMs + 1800;
            RhythmSoundPlayer.playTempoShiftCue();
        }

        double goodWin = payload.goodWindowMs();
        List<RhythmPattern.DuelEvent> events = chart.events();
        for (int i = 0; i < events.size(); i++) {
            RhythmPattern.DuelEvent ev = events.get(i);
            if (!feintCuePlayed[i] && ev.feint() && elapsedMs >= approachStartMs[i] && elapsedMs < ev.timeMs()) {
                feintCuePlayed[i] = true;
                RhythmSoundPlayer.playDuelFeintCue();
            }
            if (!peakTickPlayed[i] && !ev.feint() && elapsedMs >= ev.timeMs()) {
                peakTickPlayed[i] = true;
                if (!resolved[i]) RhythmSoundPlayer.playDuelAttackPeak(ev.direction());
            }
            if (resolved[i]) continue;
            if (elapsedMs - ev.timeMs() > goodWin) {
                resolved[i] = true;
                if (!ev.feint()) {
                    misses++;
                    combo = 0;
                    perfectStreak = 0;
                    triggerFeedback(ev.direction(), Feedback.MISS, MISS_FLASH_MS, visualMs, i);
                    showJudge(HitRating.MISS.translationKey(), HitRating.MISS.color(), totalMs);
                    RhythmSoundPlayer.playMiss();
                }
            } else if (ev.timeMs() > elapsedMs + approachMs + 400) {
                break;
            }
        }
        return elapsedMs >= chart.totalDurationMs();
    }

    public void pressDirection(int dir) {
        if (dir < 0 || dir >= RhythmPattern.DUEL_DIRS) return;
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        if (elapsedMs < 0) return;

        inputs.add(new HitRating.NoteInput(dir, elapsedMs));
        int visualMs = elapsedMs + visualOffsetMs;
        double perfectWin = payload.perfectWindowMs();
        double goodWin = payload.goodWindowMs();

        List<RhythmPattern.DuelEvent> events = chart.events();
        int bestIdx = -1;
        double bestDelta = Double.MAX_VALUE;
        for (int i = 0; i < events.size(); i++) {
            if (resolved[i]) continue;
            RhythmPattern.DuelEvent ev = events.get(i);
            if (ev.direction() != dir) continue;
            double delta = Math.abs(elapsedMs - ev.timeMs());
            if (delta <= goodWin && delta < bestDelta) {
                bestDelta = delta;
                bestIdx = i;
            }
            if (ev.timeMs() - elapsedMs > goodWin) break;
        }

        if (bestIdx >= 0) {
            resolved[bestIdx] = true;
            RhythmPattern.DuelEvent matched = events.get(bestIdx);
            if (matched.feint()) {
                baited[bestIdx] = true;
                extraMisses++;
                combo = 0;
                perfectStreak = 0;
                triggerFeedback(dir, Feedback.FEINT_BAITED, BAITED_FLASH_MS, visualMs, bestIdx);
                showJudge("rhythmcraft.judge.feint_baited", 0xFFFF2A6D, totalMs);
                RhythmSoundPlayer.playDuelFeintBaited();
            } else {
                boolean isPerfect = bestDelta <= perfectWin;
                if (isPerfect) {
                    perfects++;
                    perfectStreak++;
                    if (perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
                        pendingPerfectBursts.add(new PerfectParryBurst(dir, perfectStreak));
                    }
                    triggerFeedback(dir, Feedback.PERFECT, PERFECT_FLASH_MS, visualMs, bestIdx);
                    sparkStartMs[dir] = visualMs;
                    sparkSeed[dir] = (bestIdx + 1) * 7919 + dir * 131 + elapsedMs;
                    showJudge(HitRating.PERFECT.translationKey(), HitRating.PERFECT.color(), totalMs);
                } else {
                    goods++;
                    perfectStreak = 0;
                    triggerFeedback(dir, Feedback.GOOD, GOOD_FLASH_MS, visualMs, bestIdx);
                    showJudge(HitRating.GOOD.translationKey(), HitRating.GOOD.color(), totalMs);
                }
                if (++combo > maxCombo) maxCombo = combo;
                lastLungeDir = dir;
                lastLungeUntilMs = totalMs + 160;
                RhythmSoundPlayer.playDuelParry(payload.timbreName(), matched.pitchStep(), isPerfect, perfectStreak);
            }
        } else {
            extraMisses++;
            combo = 0;
            perfectStreak = 0;
            triggerFeedback(dir, Feedback.MISS, MISS_FLASH_MS, visualMs, -1);
            showJudge(HitRating.MISS.translationKey(), HitRating.MISS.color(), totalMs);
            RhythmSoundPlayer.playMiss();
        }
    }

    private void triggerFeedback(int dir, Feedback type, int baseDurationMs, int visualMs, int afterIdx) {
        int duration = baseDurationMs;
        List<RhythmPattern.DuelEvent> events = chart.events();
        for (int i = Math.max(0, afterIdx + 1); i < events.size(); i++) {
            if (resolved[i] || events.get(i).direction() != dir) continue;
            int gap = approachStartMs[i] - visualMs;
            if (gap > 0 && gap < duration + 25) {
                duration = Math.max(70, gap - 25);
            }
            break;
        }
        edgeFeedback[dir] = type;
        feedbackStartMs[dir] = visualMs;
        feedbackDurationMs[dir] = duration;
    }

    float effectiveBrightness(int dir, float rampIntensity, int visualMs) {
        float b = rampIntensity;
        int age = visualMs - feedbackStartMs[dir];
        if (edgeFeedback[dir] != Feedback.NONE && age >= 0 && age < feedbackDurationMs[dir]) {
            b = Math.max(b, 1.0f - (float) age / Math.max(1, feedbackDurationMs[dir]));
        }
        return Math.clamp(b, 0.0f, 1.0f);
    }

    BandState computeBands(int totalMs, int visualMs, boolean inCountdown) {
        BandState out = new BandState();
        if (inCountdown) {
            float breath = 0.14f + 0.08f * (float) (0.5 + 0.5 * Math.sin(totalMs * 0.006));
            Arrays.fill(out.intensity, breath);
            return out;
        }

        double goodWin = payload.goodWindowMs();
        double perfectWin = payload.perfectWindowMs();
        List<RhythmPattern.DuelEvent> events = chart.events();

        for (int i = 0; i < events.size(); i++) {
            RhythmPattern.DuelEvent ev = events.get(i);
            int dir = ev.direction();
            if (dir < 0 || dir >= RhythmPattern.DUEL_DIRS || out.eventIdx[dir] >= 0) continue;

            int start = approachStartMs[i];
            int tHit = ev.timeMs();
            if (!resolved[i]) {
                int late = ev.feint() ? FEINT_FADE_MS : (int) Math.ceil(goodWin);
                if (visualMs >= start && visualMs <= tHit + late) {
                    out.eventIdx[dir] = i;
                    out.isFeint[dir] = ev.feint();
                    if (visualMs <= tHit) {
                        float u = Math.clamp((float) (visualMs - start) / Math.max(1, tHit - start), 0.0f, 1.0f);
                        out.intensity[dir] = 0.14f * u + 0.86f * u * u * u;
                        out.sweepU[dir] = u;
                    } else if (ev.feint()) {
                        float fade = 1.0f - Math.clamp((float) (visualMs - tHit) / FEINT_FADE_MS, 0.0f, 1.0f);
                        out.intensity[dir] = 0.72f * fade;
                    } else {
                        float lateFrac = Math.clamp((float) (visualMs - tHit) / Math.max(1.0f, (float) goodWin), 0.0f, 1.0f);
                        out.intensity[dir] = 1.0f - 0.45f * lateFrac;
                        out.sweepU[dir] = 1.0f;
                    }
                    if (!ev.feint()) {
                        int absDt = Math.abs(visualMs - tHit);
                        out.inHitWindow[dir] = absDt <= goodWin;
                        out.inPerfectWindow[dir] = absDt <= perfectWin;
                        out.streakRem[dir] = streakRemaining[i];
                        out.showStreak[dir] = partOfStreak[i] && streakRemaining[i] >= 1;
                    }
                }
            } else if (ev.feint() && !baited[i] && visualMs > tHit && visualMs <= tHit + FEINT_FADE_MS) {
                out.eventIdx[dir] = i;
                out.isFeint[dir] = true;
                out.intensity[dir] = 0.72f * (1.0f - Math.clamp((float) (visualMs - tHit) / FEINT_FADE_MS, 0.0f, 1.0f));
            }
        }
        return out;
    }

    private void showJudge(String key, int color, int totalMs) {
        this.judgeKey = key;
        this.judgeColor = color;
        this.judgeUntilMs = totalMs + 550;
    }
}
