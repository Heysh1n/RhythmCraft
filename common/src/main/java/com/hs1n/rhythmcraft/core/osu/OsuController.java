package com.hs1n.rhythmcraft.core.osu;

import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;

import java.util.ArrayList;
import java.util.List;

public final class OsuController {
    static final int POPUP_MS = 560;
    static final int BURST_MS = 260;

    public record HitPopup(int x, int y, String judgeKey, int color, int createdMs) {}
    public record RingBurst(int x, int y, int color, int createdMs) {}
    public record PerfectBurstEvent(int x, int y, int perfectStreak) {}

    private final RhythmPayloads.StartSessionPayload payload;
    private final RhythmPattern.OsuChart chart;
    private final int countdownMs;
    private final int approachMs;
    private final int circleRadius;
    private final long startNano;

    private final List<HitRating.NoteInput> inputs = new ArrayList<>();
    private final boolean[] resolved;
    private final List<HitPopup> popups = new ArrayList<>();
    private final List<RingBurst> bursts = new ArrayList<>();
    private final List<PerfectBurstEvent> pendingPerfectBursts = new ArrayList<>();

    private int lastCountdownSec = -1;
    private boolean goCued;
    private int goBannerUntilMs = -1;
    private int nextBeatIdx;
    private boolean tempoShiftCued;
    private int tempoBannerUntilMs = -1;
    private int lastTriggerMs = Integer.MIN_VALUE / 2;

    int combo, maxCombo, perfects, goods, misses, strayMisses, perfectStreak;
    boolean finished;

    public OsuController(RhythmPayloads.StartSessionPayload payload, RhythmPattern.OsuChart chart,
                         int countdownMs, int approachMs, int circleRadius) {
        this.payload = payload;
        this.chart = chart;
        this.countdownMs = countdownMs;
        this.approachMs = Math.clamp(approachMs, 400, 2500);
        this.circleRadius = Math.clamp(circleRadius, 12, 42);
        this.resolved = new boolean[chart.circles().size()];
        this.startNano = System.nanoTime();
        this.goCued = countdownMs <= 0;
    }

    public int totalElapsedMs() {
        return (int) ((System.nanoTime() - startNano) / 1_000_000L);
    }

    public List<HitRating.NoteInput> recordedInputs() { return inputs; }
    public boolean[] resolved() { return resolved; }
    public List<HitPopup> popups() { return popups; }
    public List<RingBurst> bursts() { return bursts; }
    public int approachMs() { return approachMs; }
    public int circleRadius() { return circleRadius; }
    public int goBannerUntilMs() { return goBannerUntilMs; }
    public int tempoBannerUntilMs() { return tempoBannerUntilMs; }
    public int totalMisses() { return misses + strayMisses; }
    public int perfectStreak() { return perfectStreak; }

    public List<PerfectBurstEvent> drainPerfectBursts() {
        if (pendingPerfectBursts.isEmpty()) return List.of();
        List<PerfectBurstEvent> out = new ArrayList<>(pendingPerfectBursts);
        pendingPerfectBursts.clear();
        return out;
    }

    public double liveAccuracyPct() {
        int count = perfects + goods + misses;
        if (count <= 0) return 100.0;
        return Math.clamp(((perfects + goods * 0.80 - strayMisses * 0.25) / count) * 100.0, 0.0, 100.0);
    }

    public static int toScreenX(double normX, int screenW, int radius) {
        int margin = radius + 10;
        return Math.clamp((int) Math.round(normX * screenW), margin, screenW - margin);
    }

    public static int toScreenY(double normY, int screenH, int radius) {
        int hudSafeTop = Math.clamp(screenH / 6, 24, 44);
        int minY = hudSafeTop + radius + 6;
        int maxY = Math.max(minY, screenH - 18 - radius);
        double t = Math.clamp((normY - RhythmPattern.OSU_MIN_COORD) / (RhythmPattern.OSU_MAX_COORD - RhythmPattern.OSU_MIN_COORD), 0.0, 1.0);
        return minY + (int) Math.round(t * (maxY - minY));
    }

    public boolean update(int screenW, int screenH) {
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        popups.removeIf(p -> totalMs - p.createdMs() > POPUP_MS);
        bursts.removeIf(b -> totalMs - b.createdMs() > BURST_MS);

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
        List<RhythmPattern.OsuCircle> circles = chart.circles();
        for (int i = 0; i < circles.size(); i++) {
            if (resolved[i]) continue;
            RhythmPattern.OsuCircle c = circles.get(i);
            if (elapsedMs - c.hitTimeMs() > goodWin) {
                resolved[i] = true;
                misses++;
                combo = 0;
                perfectStreak = 0;
                popups.add(new HitPopup(toScreenX(c.normX(), screenW, circleRadius), toScreenY(c.normY(), screenH, circleRadius),
                        HitRating.MISS.translationKey(), HitRating.MISS.color(), totalMs));
                RhythmSoundPlayer.playMiss();
            } else if (c.hitTimeMs() > elapsedMs + goodWin) {
                break;
            }
        }

        if (elapsedMs >= chart.totalDurationMs()) {
            finished = true;
            return true;
        }
        return false;
    }

    public void triggerAt(double mouseX, double mouseY, int screenW, int screenH) {
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        if (elapsedMs < 0 || elapsedMs - lastTriggerMs < 25) return;

        double radiusSq = (double) circleRadius * circleRadius;
        double goodWin = payload.goodWindowMs();
        double perfectWin = payload.perfectWindowMs();

        RhythmPattern.OsuCircle target = null;
        int tx = 0, ty = 0;
        List<RhythmPattern.OsuCircle> circles = chart.circles();
        for (int i = 0; i < circles.size(); i++) {
            if (resolved[i]) continue;
            RhythmPattern.OsuCircle c = circles.get(i);
            int dt = c.hitTimeMs() - elapsedMs;
            if (dt > approachMs) break;
            if (dt < -(int) Math.ceil(goodWin)) continue;

            int cx = toScreenX(c.normX(), screenW, circleRadius);
            int cy = toScreenY(c.normY(), screenH, circleRadius);
            double dx = mouseX - cx;
            double dy = mouseY - cy;
            if (dx * dx + dy * dy <= radiusSq) {
                target = c;
                tx = cx;
                ty = cy;
                break;
            }
        }
        if (target == null) return;

        lastTriggerMs = elapsedMs;
        inputs.add(new HitRating.NoteInput(target.index(), elapsedMs));

        double delta = Math.abs(elapsedMs - target.hitTimeMs());
        if (delta <= goodWin) {
            resolved[target.index()] = true;
            boolean isPerfect = delta <= perfectWin;
            HitRating rating = isPerfect ? HitRating.PERFECT : HitRating.GOOD;
            if (isPerfect) {
                perfects++;
                perfectStreak++;
                if (perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
                    pendingPerfectBursts.add(new PerfectBurstEvent(tx, ty, perfectStreak));
                }
            } else {
                goods++;
                perfectStreak = 0;
            }
            if (++combo > maxCombo) maxCombo = combo;
            popups.add(new HitPopup(tx, ty, rating.translationKey(), rating.color(), totalMs));
            bursts.add(new RingBurst(tx, ty, rating.color(), totalMs));
            RhythmSoundPlayer.playNoteHit(payload.timbreName(), target.pitchStep(), isPerfect, perfectStreak);
        } else {
            strayMisses++;
            combo = 0;
            perfectStreak = 0;
            popups.add(new HitPopup(tx, ty, HitRating.MISS.translationKey(), HitRating.MISS.color(), totalMs));
            RhythmSoundPlayer.playMiss();
        }
    }
}
