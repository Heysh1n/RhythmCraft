package com.hs1n.rhythmcraft.core.catchgame;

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
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class CatchScreen extends RhythmScreenBase {
    private static final int STAGE_W = 264;
    private static final int STAGE_H = 212;
    private static final int HEADER_H = 34;
    private static final int CATCH_OFFSET_BOTTOM = 28;
    private static final double CATCHER_SPEED = 0.92;
    private static final double PERFECT_RADIUS_NORM = 0.048;
    private static final double GOOD_RADIUS_NORM = 0.105;

    private record CatchBurst(int x, int y, int color, int createdMs) {}

    private final RhythmPattern.CatchChart chart;
    private final long startNano;
    private final int fallTimeMs;
    private final boolean[] resolved;
    private final List<HitRating.NoteInput> recordedInputs = new ArrayList<>();
    private final List<CatchBurst> bursts = new ArrayList<>();

    private double catcherNormX = 0.5;
    private boolean leftDown;
    private boolean rightDown;
    private boolean shiftDown;
    private double lastMouseX = Double.NaN;
    private long lastFrameNano;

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
    private int flashColor;
    private int flashUntilMs = -1;

    public CatchScreen(RhythmPayloads.StartSessionPayload payload) {
        super(Component.translatable("rhythmcraft.mode.catch"), payload);
        this.chart = RhythmPattern.generateCatch(payload.seed(), payload.patternParams());
        this.fallTimeMs = Math.clamp(payload.noteScrollTimeMs(), 750, 2200);
        this.resolved = new boolean[chart.drops().size()];
        this.startNano = System.nanoTime();
        this.lastFrameNano = this.startNano;
        this.goCued = countdownMs <= 0;
    }

    private int totalElapsedMs() {
        return (int) ((System.nanoTime() - startNano) / 1_000_000L);
    }

    private void updateCatcherMotion() {
        long now = System.nanoTime();
        double dt = Math.clamp((now - lastFrameNano) / 1_000_000_000.0, 0.0, 0.05);
        lastFrameNano = now;

        double dir = (rightDown ? 1.0 : 0.0) - (leftDown ? 1.0 : 0.0);
        if (dir != 0.0) {
            double speed = shiftDown ? CATCHER_SPEED * 1.55 : CATCHER_SPEED;
            catcherNormX = Math.clamp(catcherNormX + dir * speed * dt, 0.07, 0.93);
        }
    }

    @Override
    protected void stepPlayback() {
        updateCatcherMotion();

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

        int stageW = Math.min(STAGE_W, Math.max(180, this.width - 28));
        int stageX = (this.width - stageW) / 2;
        int stageY = Math.max(10, (this.height - STAGE_H) / 2);
        int catchY = stageY + STAGE_H - CATCH_OFFSET_BOTTOM;
        int goodOffsetMs = (int) Math.round((startPayload.perfectWindowMs() + startPayload.goodWindowMs()) * 0.5);

        List<RhythmPattern.CatchDrop> drops = chart.drops();
        for (int i = 0; i < drops.size(); i++) {
            if (resolved[i]) continue;
            RhythmPattern.CatchDrop drop = drops.get(i);
            if (elapsedMs < drop.timeMs()) break;

            resolved[i] = true;
            double dist = Math.abs(catcherNormX - drop.normX());
            int dropX = stageX + 12 + (int) Math.round(drop.normX() * (stageW - 24));

            if (dist <= PERFECT_RADIUS_NORM) {
                perfects++;
                perfectStreak++;
                if (++combo > maxCombo) maxCombo = combo;
                recordedInputs.add(new HitRating.NoteInput(drop.index(), drop.timeMs()));
                showJudge(HitRating.PERFECT, totalMs);
                flash(HitRating.PERFECT.color(), totalMs);
                bursts.add(new CatchBurst(dropX, catchY, HitRating.PERFECT.color(), totalMs));
                if (perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
                    spawnPerfectMultiNoteBurst(dropX, catchY, perfectStreak);
                }
                RhythmSoundPlayer.playNoteHit(startPayload.timbreName(), drop.pitchStep(), true, perfectStreak);
            } else if (dist <= GOOD_RADIUS_NORM) {
                goods++;
                perfectStreak = 0;
                if (++combo > maxCombo) maxCombo = combo;
                recordedInputs.add(new HitRating.NoteInput(drop.index(), drop.timeMs() + goodOffsetMs));
                showJudge(HitRating.GOOD, totalMs);
                flash(HitRating.GOOD.color(), totalMs);
                bursts.add(new CatchBurst(dropX, catchY, HitRating.GOOD.color(), totalMs));
                RhythmSoundPlayer.playNoteHit(startPayload.timbreName(), drop.pitchStep(), false, 0);
            } else {
                misses++;
                combo = 0;
                perfectStreak = 0;
                showJudge(HitRating.MISS, totalMs);
                flash(HitRating.MISS.color(), totalMs);
                RhythmSoundPlayer.playMiss();
            }
        }

        bursts.removeIf(b -> totalMs - b.createdMs() > 360);

        if (elapsedMs >= chart.totalDurationMs()) {
            finishSession(elapsedMs, recordedInputs);
        }
    }

    @Override
    protected void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int stageW = Math.min(STAGE_W, Math.max(180, this.width - 28));
        int stageX = (this.width - stageW) / 2;
        int stageY = Math.max(10, (this.height - STAGE_H) / 2);
        int playTopY = stageY + HEADER_H + 4;
        int catchY = stageY + STAGE_H - CATCH_OFFSET_BOTTOM;
        int playSpanW = stageW - 24;

        if (!leftDown && !rightDown && !Double.isNaN(lastMouseX) && Math.abs(mouseX - lastMouseX) > 0.5) {
            catcherNormX = Math.clamp((mouseX - (stageX + 12.0)) / Math.max(1.0, playSpanW), 0.07, 0.93);
        }
        lastMouseX = mouseX;

        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        boolean inCountdown = phase == Phase.PLAYING && elapsedMs < 0;

        HudDrawHelper.drawPanel(g, stageX, stageY, stageW, STAGE_H, 0xD80B0E16, (accentColor & 0x00FFFFFF) | 0xDD000000);
        g.fill(stageX + 6, stageY + HEADER_H, stageX + stageW - 6, stageY + HEADER_H + 1, 0xFF282E3F);

        float progress = inCountdown ? 0.0f : (float) elapsedMs / Math.max(1, chart.totalDurationMs());
        HudDrawHelper.drawProgressBar(g, stageX + 8, stageY + 16, stageW - 16, 3, progress, 0xAA1F2433, accentColor);

        for (int i = 1; i <= 4; i++) {
            int gx = stageX + 12 + (playSpanW * i) / 5;
            g.fill(gx, playTopY, gx + 1, catchY, 0x22FFFFFF);
        }

        g.fill(stageX + 8, catchY, stageX + stageW - 8, catchY + 2, (accentColor & 0x00FFFFFF) | 0x88000000);

        if (!inCountdown) {
            List<RhythmPattern.CatchDrop> drops = chart.drops();
            for (int i = 0; i < drops.size(); i++) {
                if (resolved[i]) continue;
                RhythmPattern.CatchDrop drop = drops.get(i);
                int dt = drop.timeMs() - elapsedMs;
                if (dt > fallTimeMs) break;
                if (dt < -60) continue;

                float frac = 1.0f - (float) dt / fallTimeMs;
                int dx = stageX + 12 + (int) Math.round(drop.normX() * playSpanW);
                int dy = playTopY + Math.round(frac * (catchY - playTopY));
                int orbCol = drop.syncopated() ? 0xFFFFD700 : accentColor;
                HudDrawHelper.fillCircle(g, dx, dy - 7, 3, HudDrawHelper.withAlpha(orbCol, 0.28f));
                HudDrawHelper.fillCircle(g, dx, dy, 7, HudDrawHelper.withAlpha(0xFF0A0D14, 0.85f));
                HudDrawHelper.fillCircle(g, dx, dy, 6, orbCol);
                HudDrawHelper.fillCircle(g, dx - 1, dy - 2, 2, 0xEEFFFFFF);
            }
        }

        for (CatchBurst b : bursts) {
            float p = (float) (totalMs - b.createdMs()) / 360.0f;
            int r = 6 + Math.round(p * 18.0f);
            HudDrawHelper.drawCircleOutline(g, b.x(), b.y(), r, 2, HudDrawHelper.withAlpha(b.color(), (1.0f - p) * 0.9f));
        }

        int catcherCx = stageX + 12 + (int) Math.round(catcherNormX * playSpanW);
        int halfW = Math.max(18, (int) Math.round(GOOD_RADIUS_NORM * playSpanW));
        int sweetHalfW = Math.max(8, (int) Math.round(PERFECT_RADIUS_NORM * playSpanW));
        int barCol = totalMs < flashUntilMs ? flashColor : accentColor;
        HudDrawHelper.drawPanel(g, catcherCx - halfW, catchY - 4, halfW * 2, 10, 0xEE182030, barCol);
        g.fill(catcherCx - sweetHalfW, catchY - 3, catcherCx + sweetHalfW, catchY + 5, (barCol & 0x00FFFFFF) | 0xCC000000);
        g.fill(catcherCx - 2, catchY - 3, catcherCx + 2, catchY + 5, 0xFFFFFFFF);

        if (inCountdown) {
            int secLeft = Math.max(1, (int) Math.ceil((countdownMs - totalMs) / 1000.0));
            int cx = stageX + stageW / 2;
            int cy = playTopY + (catchY - playTopY) / 2;
            HudDrawHelper.drawPanel(g, cx - 40, cy - 34, 80, 68, 0xE00D1018, accentColor);
            drawBigNumber(g, secLeft, cx, cy - 24, accentColor);
        }

        g.nextStratum();

        int centerX = stageX + stageW / 2;
        Component header = Component.translatable("rhythmcraft.mode.catch")
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(subtitleKey).withStyle(ChatFormatting.BOLD));
        g.centeredText(this.font, header, centerX, stageY + 5, accentColor);

        double mult = Math.min(startPayload.maxRewardMultiplier(), 1.0 + maxCombo * startPayload.comboMultiplierStep());
        String stats = "x" + combo + "  " + String.format("%.2fx", mult) + "  " + (perfects + goods) + "/" + chart.drops().size();
        g.centeredText(this.font, stats, centerX, stageY + 23, 0xFFE6ECF8);

        g.centeredText(this.font, Component.translatable("rhythmcraft.catch.controls_hint").withStyle(ChatFormatting.GRAY),
                centerX, stageY + STAGE_H - 12, 0xFFCFD6E6);

        if (inCountdown) {
            int cy = playTopY + (catchY - playTopY) / 2;
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.ready").withStyle(ChatFormatting.GRAY),
                    centerX, cy + 22, 0xFFCFD6E6);
        } else if (totalMs < goBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.go").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    centerX, playTopY + (catchY - playTopY) / 2 - 4, 0xFF4ADE4A);
        }
        if (!inCountdown && totalMs < judgeUntilMs && !judgeKey.isEmpty()) {
            g.centeredText(this.font, Component.translatable(judgeKey).withStyle(ChatFormatting.BOLD),
                    catcherCx, catchY - 20, judgeColor);
        }
        if (!inCountdown && totalMs < tempoBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.tempo_shift").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    centerX, playTopY + 8, 0xFFFFD700);
        }
        if (phase == Phase.AWAITING_RESULT) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.awaiting_result").withStyle(ChatFormatting.AQUA),
                    centerX, stageY + STAGE_H / 2 - 4, accentColor);
        }

        renderPerfectMultiNoteParticles(g);
        if (!inCountdown && perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
            renderPerfectChordBadge(g, centerX, catchY - 38, perfectStreak);
        }
        int previewW = fishingCatchPreviewWidth();
        if (previewW > 0) {
            if (stageX + stageW + 8 + previewW < this.width - 4) {
                renderFishingCatchPreview(g, stageX + stageW + 8, stageY + 8);
            } else if (stageY >= 26) {
                renderFishingCatchPreviewCentered(g, centerX, stageY - 24);
            } else {
                renderFishingCatchPreview(g, stageX + stageW - previewW - 6, playTopY + 4);
            }
        }
    }

    private void showJudge(HitRating rating, int totalMs) {
        this.judgeKey = rating.translationKey();
        this.judgeColor = rating.color();
        this.judgeUntilMs = totalMs + 500;
    }

    private void flash(int color, int totalMs) {
        this.flashColor = color;
        this.flashUntilMs = totalMs + 180;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (phase == Phase.PLAYING) {
            int k = event.key();
            if (k == InputConstants.KEY_A || k == InputConstants.KEY_LEFT) {
                leftDown = true;
                return true;
            }
            if (k == InputConstants.KEY_D || k == InputConstants.KEY_RIGHT) {
                rightDown = true;
                return true;
            }
            if (k == InputConstants.KEY_LSHIFT || k == InputConstants.KEY_RSHIFT) {
                shiftDown = true;
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int k = event.key();
        if (k == InputConstants.KEY_A || k == InputConstants.KEY_LEFT) {
            leftDown = false;
            return true;
        }
        if (k == InputConstants.KEY_D || k == InputConstants.KEY_RIGHT) {
            rightDown = false;
            return true;
        }
        if (k == InputConstants.KEY_LSHIFT || k == InputConstants.KEY_RSHIFT) {
            shiftDown = false;
            return true;
        }
        return super.keyReleased(event);
    }
}
