package com.hs1n.rhythmcraft.core.pulse;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmScreenBase;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class PulseScreen extends RhythmScreenBase {
    private static final int TARGET_RADIUS = 44;
    private static final int START_RADIUS = 122;
    private static final int APPROACH_MS = 1050;

    private record Shockwave(int color, int createdMs) {}

    private final RhythmPattern.PulseChart chart;
    private final long startNano;
    private final boolean[] resolved;
    private final boolean[] heartLubPlayed;
    private final boolean[] heartDubPlayed;
    private final List<HitRating.NoteInput> recordedInputs = new ArrayList<>();
    private final List<Shockwave> waves = new ArrayList<>();
    private int lastHeartPulseMs = -10_000;
    private boolean lastHeartSecondary;

    private boolean spaceDown;
    private int lastCountdownSec = -1;
    private boolean goCued;
    private int goBannerUntilMs = -1;
    private int nextBeatIdx;
    private boolean tempoShiftCued;
    private int tempoBannerUntilMs = -1;

    private int combo, maxCombo, perfects, goods, misses, perfectStreak;
    private String judgeKey = "";
    private int judgeColor = 0xFFFFFFFF;
    private int judgeUntilMs = -1;
    private int coreFlashColor;
    private int coreFlashUntilMs = -1;

    public PulseScreen(RhythmPayloads.StartSessionPayload payload) {
        super(Component.translatable("rhythmcraft.mode.pulse"), payload);
        this.chart = RhythmPattern.generatePulse(payload.seed(), payload.patternParams());
        this.resolved = new boolean[chart.beatsToHit().size()];
        this.heartLubPlayed = new boolean[chart.beatsToHit().size()];
        this.heartDubPlayed = new boolean[chart.beatsToHit().size()];
        this.startNano = System.nanoTime();
        this.goCued = countdownMs <= 0;
    }

    private int totalElapsedMs() {
        return (int) ((System.nanoTime() - startNano) / 1_000_000L);
    }

    @Override
    protected void stepPlayback() {
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        if (elapsedMs < 0) {
            int secLeft = (int) Math.ceil((countdownMs - totalMs) / 1000.0);
            if (secLeft > 0 && secLeft != lastCountdownSec) {
                lastCountdownSec = secLeft;
                RhythmSoundPlayer.playCountdownTick(false);
            }
            return;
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

        double goodWin = startPayload.goodWindowMs();
        double bpmNow = Math.max(40.0, startPayload.patternParams().bpm());
        if (chart.tempoShiftTimeMs() > 0 && elapsedMs >= chart.tempoShiftTimeMs()) {
            bpmNow *= Math.max(0.75, startPayload.patternParams().tempoChangeMultiplier());
        }
        double beatMs = 60000.0 / bpmNow;
        int lubLeadMs = Math.clamp((int) Math.round(beatMs * 0.42), 160, 320);
        int dubLeadMs = Math.clamp((int) Math.round(beatMs * 0.16), 70, 140);

        List<RhythmPattern.PulseBeat> hits = chart.beatsToHit();
        for (int i = 0; i < hits.size(); i++) {
            RhythmPattern.PulseBeat b = hits.get(i);
            int dt = b.timeMs() - elapsedMs;
            // Heart Beat ("lub-dub") low basedrum cues ahead of each target beat
            if (!resolved[i]) {
                if (!heartLubPlayed[i] && dt <= lubLeadMs && dt > dubLeadMs) {
                    heartLubPlayed[i] = true;
                    lastHeartPulseMs = totalMs;
                    lastHeartSecondary = false;
                    RhythmSoundPlayer.playHeartbeat(false);
                } else if (!heartDubPlayed[i] && dt <= dubLeadMs && dt >= -20) {
                    heartDubPlayed[i] = true;
                    lastHeartPulseMs = totalMs;
                    lastHeartSecondary = true;
                    RhythmSoundPlayer.playHeartbeat(true);
                }
            }
            if (resolved[i]) continue;
            if (elapsedMs - b.timeMs() > goodWin) {
                resolved[i] = true;
                misses++;
                combo = 0;
                perfectStreak = 0;
                showJudge(HitRating.MISS, totalMs);
                coreFlash(HitRating.MISS.color(), totalMs);
                RhythmSoundPlayer.playMiss();
            } else if (dt > lubLeadMs + 60) {
                break;
            }
        }

        waves.removeIf(w -> totalMs - w.createdMs() > 380);

        if (elapsedMs >= chart.totalDurationMs()) {
            finishSession(elapsedMs, recordedInputs);
        }
    }

    private void triggerPulse() {
        if (phase != Phase.PLAYING) return;
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        if (elapsedMs < 0) return;

        recordedInputs.add(new HitRating.NoteInput(0, elapsedMs));

        double goodWin = startPayload.goodWindowMs();
        double perfectWin = startPayload.perfectWindowMs();
        List<RhythmPattern.PulseBeat> hits = chart.beatsToHit();
        int bestIdx = -1;
        double bestDelta = Double.MAX_VALUE;
        for (int i = 0; i < hits.size(); i++) {
            if (resolved[i]) continue;
            RhythmPattern.PulseBeat b = hits.get(i);
            double delta = Math.abs(elapsedMs - b.timeMs());
            if (delta <= goodWin && delta < bestDelta) {
                bestDelta = delta;
                bestIdx = i;
            }
            if (b.timeMs() - elapsedMs > goodWin) break;
        }

        if (bestIdx >= 0) {
            resolved[bestIdx] = true;
            RhythmPattern.PulseBeat matched = hits.get(bestIdx);
            boolean perfect = bestDelta <= perfectWin;
            if (perfect) {
                perfects++;
                perfectStreak++;
                showJudge(HitRating.PERFECT, totalMs);
                coreFlash(HitRating.PERFECT.color(), totalMs);
                waves.add(new Shockwave(HitRating.PERFECT.color(), totalMs));
                if (perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
                    spawnPerfectMultiNoteBurst(this.width / 2, this.height / 2 + 6, perfectStreak);
                }
            } else {
                goods++;
                perfectStreak = 0;
                showJudge(HitRating.GOOD, totalMs);
                coreFlash(HitRating.GOOD.color(), totalMs);
                waves.add(new Shockwave(HitRating.GOOD.color(), totalMs));
            }
            if (++combo > maxCombo) maxCombo = combo;
            RhythmSoundPlayer.playNoteHit(startPayload.timbreName(), matched.pitchStep(), perfect, perfectStreak);
        } else {
            misses++;
            combo = 0;
            perfectStreak = 0;
            showJudge(HitRating.MISS, totalMs);
            coreFlash(HitRating.MISS.color(), totalMs);
            waves.add(new Shockwave(HitRating.MISS.color(), totalMs));
            RhythmSoundPlayer.playMiss();
        }
    }

    @Override
    protected void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int centerX = this.width / 2;
        int centerY = this.height / 2 + 6;
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        boolean inCountdown = phase == Phase.PLAYING && elapsedMs < 0;

        int hudW = Math.clamp(this.width - 28, 176, 272);
        int hudX = centerX - hudW / 2;
        int hudY = 8;
        HudDrawHelper.drawPanel(g, hudX, hudY, hudW, 34, 0xB80B0E16, (accentColor & 0x00FFFFFF) | 0xCC000000);
        float progress = inCountdown ? 0.0f : (float) elapsedMs / Math.max(1, chart.totalDurationMs());
        HudDrawHelper.drawProgressBar(g, hudX + 4, hudY + 14, hudW - 8, 3, progress, 0xAA1F2433, accentColor);

        double bpm = Math.max(40.0, startPayload.patternParams().bpm());
        if (!inCountdown && chart.tempoShiftTimeMs() > 0 && elapsedMs >= chart.tempoShiftTimeMs()) {
            bpm *= Math.max(0.75, startPayload.patternParams().tempoChangeMultiplier());
        }
        double beatFrac = (Math.max(0, totalMs) / (60000.0 / bpm)) % 1.0;
        float bpmHeart = heartbeatWave(beatFrac);
        int pulseAge = totalMs - lastHeartPulseMs;
        float cueKick = (pulseAge >= 0 && pulseAge < 150)
                ? (1.0f - (float) pulseAge / 150.0f) * (lastHeartSecondary ? 1.0f : 0.72f)
                : 0.0f;
        float heartStrength = Math.clamp(Math.max(bpmHeart, cueKick), 0.0f, 1.0f);
        int corePulse = Math.round(heartStrength * 8.0f);
        int ringPulse = Math.round(heartStrength * 3.0f);

        HudDrawHelper.fillCircle(g, centerX, centerY, TARGET_RADIUS + 4 + ringPulse, 0x990A0D14);
        int ringCol = totalMs < coreFlashUntilMs ? coreFlashColor : accentColor;
        int heartGlowCol = totalMs < coreFlashUntilMs ? coreFlashColor : 0xFFFF4D6D;
        if (heartStrength > 0.15f) {
            HudDrawHelper.drawCircleOutline(g, centerX, centerY, TARGET_RADIUS + 3 + ringPulse, 2,
                    HudDrawHelper.withAlpha(heartGlowCol, heartStrength * 0.55f));
        }
        HudDrawHelper.drawCircleOutline(g, centerX, centerY, TARGET_RADIUS + ringPulse / 2, 3, ringCol);
        HudDrawHelper.drawCircleOutline(g, centerX, centerY, TARGET_RADIUS - 6, 1, HudDrawHelper.withAlpha(ringCol, 0.35f));
        HudDrawHelper.fillCircle(g, centerX, centerY, 9 + corePulse,
                HudDrawHelper.withAlpha(heartStrength > 0.35f ? heartGlowCol : ringCol, 0.45f + heartStrength * 0.42f));
        HudDrawHelper.fillCircle(g, centerX, centerY, 4 + (heartStrength > 0.55f ? 1 : 0), 0xEEFFFFFF);

        for (Shockwave w : waves) {
            float p = (float) (totalMs - w.createdMs()) / 380.0f;
            int r = TARGET_RADIUS + Math.round(p * 36.0f);
            HudDrawHelper.drawCircleOutline(g, centerX, centerY, r, 2, HudDrawHelper.withAlpha(w.color(), (1.0f - p) * (1.0f - p) * 0.92f));
        }

        if (!inCountdown) {
            double perfectWin = startPayload.perfectWindowMs();
            double goodWin = startPayload.goodWindowMs();
            List<RhythmPattern.PulseBeat> hits = chart.beatsToHit();
            for (int i = 0; i < hits.size(); i++) {
                if (resolved[i]) continue;
                RhythmPattern.PulseBeat b = hits.get(i);
                int dt = b.timeMs() - elapsedMs;
                if (dt > APPROACH_MS) break;
                if (dt < -goodWin) continue;

                float u = Math.clamp(1.0f - (float) dt / APPROACH_MS, 0.0f, 1.0f);
                int r = TARGET_RADIUS + Math.round((1.0f - u) * (START_RADIUS - TARGET_RADIUS));
                int absDt = Math.abs(dt);
                int col;
                int thick;
                if (absDt <= perfectWin) {
                    col = 0xFFFFFFFF;
                    thick = 3;
                } else if (absDt <= goodWin) {
                    col = 0xFFFFD700;
                    thick = 3;
                } else {
                    col = HudDrawHelper.withAlpha(b.syncopated() ? 0xFFFFD700 : accentColor, 0.30f + u * 0.68f);
                    thick = 2;
                }
                HudDrawHelper.drawCircleOutline(g, centerX, centerY, r, thick, col);
            }
        }

        if (inCountdown) {
            int secLeft = Math.max(1, (int) Math.ceil((countdownMs - totalMs) / 1000.0));
            HudDrawHelper.drawPanel(g, centerX - 40, centerY - 34, 80, 68, 0xE00D1018, accentColor);
            drawBigNumber(g, secLeft, centerX, centerY - 24, accentColor);
        }

        g.nextStratum();

        Component header = Component.translatable("rhythmcraft.mode.pulse")
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(subtitleKey).withStyle(ChatFormatting.BOLD));
        g.centeredText(this.font, header, centerX, hudY + 3, accentColor);

        double mult = Math.min(startPayload.maxRewardMultiplier(), 1.0 + maxCombo * startPayload.comboMultiplierStep());
        String stats = "x" + combo + "  " + String.format("%.2fx", mult) + "  " + (perfects + goods) + "/" + chart.beatsToHit().size();
        g.centeredText(this.font, stats, centerX, hudY + 21, 0xFFE6ECF8);

        g.centeredText(this.font, Component.translatable("rhythmcraft.pulse.controls_hint").withStyle(ChatFormatting.AQUA),
                centerX, this.height - 14, 0xFFCFD6E6);

        if (inCountdown) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.ready").withStyle(ChatFormatting.GRAY),
                    centerX, centerY + 22, 0xFFCFD6E6);
        } else if (totalMs < goBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.go").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    centerX, centerY - 24, 0xFF4ADE4A);
        }
        if (!inCountdown && totalMs < judgeUntilMs && !judgeKey.isEmpty()) {
            g.centeredText(this.font, Component.translatable(judgeKey).withStyle(ChatFormatting.BOLD),
                    centerX, centerY + TARGET_RADIUS + 14, judgeColor);
        }
        if (!inCountdown && totalMs < tempoBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.tempo_shift").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    centerX, hudY + 40, 0xFFFFD700);
        }
        if (phase == Phase.AWAITING_RESULT) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.awaiting_result").withStyle(ChatFormatting.AQUA),
                    centerX, centerY - 4, accentColor);
        }

        renderPerfectMultiNoteParticles(g);
        if (!inCountdown && perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
            renderPerfectChordBadge(g, centerX, centerY - TARGET_RADIUS - 22, perfectStreak);
        }
        int previewW = fishingCatchPreviewWidth();
        if (previewW > 0) {
            if (hudX > previewW + 12) {
                renderFishingCatchPreview(g, 8, 8);
            } else {
                renderFishingCatchPreviewCentered(g, centerX, this.height - 40);
            }
        }
    }

    private void showJudge(HitRating rating, int totalMs) {
        this.judgeKey = rating.translationKey();
        this.judgeColor = rating.color();
        this.judgeUntilMs = totalMs + 500;
    }

    private void coreFlash(int color, int totalMs) {
        this.coreFlashColor = color;
        this.coreFlashUntilMs = totalMs + 180;
    }

    private static float heartbeatWave(double phase01) {
        // Two-peak systolic/diastolic cardiac envelope ("lub-dub") synced to BPM
        if (phase01 < 0.14) {
            return (float) Math.sin((phase01 / 0.14) * Math.PI);
        }
        if (phase01 >= 0.20 && phase01 < 0.34) {
            return 0.78f * (float) Math.sin(((phase01 - 0.20) / 0.14) * Math.PI);
        }
        return 0.0f;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (phase == Phase.PLAYING && event.button() == 0) {
            triggerPulse();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (phase == Phase.PLAYING && event.key() == InputConstants.KEY_SPACE) {
            if (!spaceDown) {
                spaceDown = true;
                triggerPulse();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (event.key() == InputConstants.KEY_SPACE) {
            spaceDown = false;
            return true;
        }
        return super.keyReleased(event);
    }
}
