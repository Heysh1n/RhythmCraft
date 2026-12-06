package com.hs1n.rhythmcraft.core.piano;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmKeyBindings;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmScreenBase;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class PianoScreen extends RhythmScreenBase {
    private static final int[] LANE_MAIN = {0xFF4ADE4A, 0xFF55E2E9, 0xFFFFD700, 0xFFFF6EC7, 0xFFFF9248, 0xFF9F7AEA};
    private static final int[] LANE_HIGHLIGHT = {0xFFC8FFA0, 0xFFD5FFFF, 0xFFFFF59D, 0xFFFFD1EE, 0xFFFFD6B8, 0xFFE2D4FF};
    private static final int[] LANE_SHADOW = {0xFF158015, 0xFF15767A, 0xFFB8860B, 0xFFA62676, 0xFFA84C10, 0xFF553C9A};
    private static final int[] LANE_OUTLINE = {0xFF0A2B0A, 0xFF0B2D30, 0xFF382500, 0xFF380D28, 0xFF3A1A05, 0xFF21133D};

    private static final int LANE_W = 36;
    private static final int BOARD_H = 206;
    private static final int HIT_LINE_OFFSET = 32;
    private static final int HEADER_H = 24;

    private final RhythmPattern.PianoChart chart;
    private final int laneCount;
    private final long startNano;

    private final List<HitRating.NoteInput> recordedInputs = new ArrayList<>();
    private final boolean[] noteResolved;
    private final long[] laneFlashUntilMs;
    private final boolean[] laneKeyDown;

    private int lastCountdownSec = -1;
    private boolean goCued;
    private long goBannerUntilMs;
    private int nextBeatIdx;
    private boolean tempoShiftCued;
    private long tempoBannerUntilMs;

    private int combo, maxCombo, perfects, goods, misses, perfectStreak;
    private String judgeKey = "";
    private int judgeColor = 0xFFFFFFFF;
    private long judgeUntilMs;

    public PianoScreen(RhythmPayloads.StartSessionPayload payload) {
        super(Component.translatable("rhythmcraft.fishing.screen.title"), payload);
        this.chart = RhythmPattern.generatePiano(payload.seed(), payload.patternParams());
        this.laneCount = Math.clamp(payload.patternParams().laneCount(), 2, 6);
        this.noteResolved = new boolean[chart.notes().size()];
        this.laneFlashUntilMs = new long[laneCount];
        this.laneKeyDown = new boolean[laneCount];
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
            goBannerUntilMs = System.currentTimeMillis() + 550L;
            RhythmSoundPlayer.playCountdownTick(true);
        }

        List<RhythmPattern.BeatMarker> beats = chart.beats();
        while (nextBeatIdx < beats.size() && beats.get(nextBeatIdx).timeMs() <= elapsedMs) {
            RhythmSoundPlayer.playMetronome(beats.get(nextBeatIdx++).downbeat());
        }

        if (!tempoShiftCued && chart.tempoShiftTimeMs() > 0 && elapsedMs >= chart.tempoShiftTimeMs()) {
            tempoShiftCued = true;
            tempoBannerUntilMs = System.currentTimeMillis() + 1800L;
            RhythmSoundPlayer.playTempoShiftCue();
        }

        double goodWin = startPayload.goodWindowMs();
        List<RhythmPattern.PianoNote> notes = chart.notes();
        for (int i = 0; i < notes.size(); i++) {
            if (noteResolved[i]) continue;
            RhythmPattern.PianoNote note = notes.get(i);
            if (elapsedMs - note.timeMs() > goodWin) {
                noteResolved[i] = true;
                misses++;
                combo = 0;
                perfectStreak = 0;
                showJudge(HitRating.MISS);
                RhythmSoundPlayer.playMiss();
            } else if (note.timeMs() > elapsedMs + goodWin) {
                break;
            }
        }

        if (elapsedMs >= chart.totalDurationMs()) {
            finishSession(elapsedMs, recordedInputs);
        }
    }

    private void handleLanePress(int lane) {
        if (phase != Phase.PLAYING || lane < 0 || lane >= laneCount) return;
        int elapsedMs = totalElapsedMs() - countdownMs;
        if (elapsedMs < 0) return;

        recordedInputs.add(new HitRating.NoteInput(lane, elapsedMs));
        laneFlashUntilMs[lane] = System.currentTimeMillis() + 130L;

        double perfectWin = startPayload.perfectWindowMs();
        double goodWin = startPayload.goodWindowMs();
        List<RhythmPattern.PianoNote> notes = chart.notes();
        int bestIdx = -1;
        double bestDelta = Double.MAX_VALUE;

        for (int i = 0; i < notes.size(); i++) {
            if (noteResolved[i]) continue;
            RhythmPattern.PianoNote note = notes.get(i);
            if (note.lane() != lane) continue;
            double delta = Math.abs(elapsedMs - note.timeMs());
            if (delta <= goodWin && delta < bestDelta) {
                bestDelta = delta;
                bestIdx = i;
            }
            if (note.timeMs() - elapsedMs > goodWin) break;
        }

        if (bestIdx >= 0) {
            noteResolved[bestIdx] = true;
            boolean isPerfect = bestDelta <= perfectWin;
            if (isPerfect) {
                perfects++;
                perfectStreak++;
                showJudge(HitRating.PERFECT);
                if (perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
                    int boardW = laneCount * LANE_W + 12;
                    int boardX = (this.width - boardW) / 2;
                    int boardY = Math.max(16, (this.height - BOARD_H) / 2);
                    int laneCx = boardX + 6 + lane * LANE_W + LANE_W / 2;
                    int hitLineY = boardY + BOARD_H - HIT_LINE_OFFSET;
                    spawnPerfectMultiNoteBurst(laneCx, hitLineY, perfectStreak);
                }
            } else {
                goods++;
                perfectStreak = 0;
                showJudge(HitRating.GOOD);
            }
            if (++combo > maxCombo) maxCombo = combo;
            RhythmSoundPlayer.playNoteHit(startPayload.timbreName(), notes.get(bestIdx).pitchStep(), isPerfect, perfectStreak);
        } else {
            misses++;
            combo = 0;
            perfectStreak = 0;
            showJudge(HitRating.MISS);
            RhythmSoundPlayer.playMiss();
        }
    }

    private void showJudge(HitRating rating) {
        judgeKey = rating.translationKey();
        judgeColor = rating.color();
        judgeUntilMs = System.currentTimeMillis() + 550L;
    }

    @Override
    protected void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int totalMs = totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        boolean inCountdown = phase == Phase.PLAYING && elapsedMs < 0;
        long nowWall = System.currentTimeMillis();

        int boardW = laneCount * LANE_W + 12;
        int boardX = (this.width - boardW) / 2;
        int boardY = Math.max(16, (this.height - BOARD_H) / 2);
        int lanesX = boardX + 6;
        int playTopY = boardY + HEADER_H;
        int hitLineY = boardY + BOARD_H - HIT_LINE_OFFSET;

        HudDrawHelper.drawPanel(g, boardX, boardY, boardW, BOARD_H, 0xCC0D0E13, accentColor);

        float progress = inCountdown ? 0.0f : (float) elapsedMs / Math.max(1, chart.totalDurationMs());
        HudDrawHelper.drawProgressBar(g, boardX + 2, boardY + 2, boardW - 4, 3, progress, 0xFF1F2330, accentColor);

        for (int lane = 0; lane < laneCount; lane++) {
            int lx = lanesX + lane * LANE_W;
            if (lane % 2 == 1) {
                g.fill(lx, playTopY, lx + LANE_W, boardY + BOARD_H - 4, 0x331B1E28);
            }
            if (!inCountdown && nowWall < laneFlashUntilMs[lane]) {
                g.fill(lx + 1, playTopY, lx + LANE_W - 1, hitLineY + 10, (LANE_MAIN[lane % LANE_MAIN.length] & 0x00FFFFFF) | 0x44000000);
            }
            if (lane > 0) {
                g.fill(lx, playTopY, lx + 1, boardY + BOARD_H - 4, 0x6640485C);
            }
        }

        g.fill(lanesX, hitLineY - 7, lanesX + laneCount * LANE_W, hitLineY + 7, 0x3355E2E9);
        g.fill(lanesX, hitLineY - 1, lanesX + laneCount * LANE_W, hitLineY + 1, 0xFFE8F4FF);

        for (int lane = 0; lane < laneCount; lane++) {
            int cx = lanesX + lane * LANE_W + LANE_W / 2;
            boolean pressed = !inCountdown && nowWall < laneFlashUntilMs[lane];
            g.outline(cx - 8, hitLineY - 8, 16, 16, pressed ? LANE_HIGHLIGHT[lane % LANE_HIGHLIGHT.length] : 0xAA8892A8);
        }

        if (!inCountdown) {
            int scrollMs = Math.max(500, startPayload.noteScrollTimeMs());
            int travelPx = hitLineY - (playTopY + 8);
            List<RhythmPattern.PianoNote> notes = chart.notes();
            for (int i = 0; i < notes.size(); i++) {
                if (noteResolved[i]) continue;
                RhythmPattern.PianoNote note = notes.get(i);
                int timeUntil = note.timeMs() - elapsedMs;
                if (timeUntil > scrollMs) break;
                if (timeUntil < -(int) startPayload.goodWindowMs() - 80) continue;

                int ny = (playTopY + 8) + Math.round((1.0f - (float) timeUntil / scrollMs) * travelPx);
                if (ny < playTopY || ny > boardY + BOARD_H - 12) continue;
                int nx = lanesX + note.lane() * LANE_W + LANE_W / 2;
                drawNoteBubble(g, nx, ny, note.lane(), note.syncopated());
            }
        } else {
            int secLeft = Math.max(1, (int) Math.ceil((countdownMs - totalMs) / 1000.0));
            int boxX = boardX + (boardW - 78) / 2;
            int boxY = playTopY + (hitLineY - playTopY - 68) / 2 - 4;
            HudDrawHelper.drawPanel(g, boxX, boxY, 78, 68, 0xDD10131C, accentColor);
            drawBigNumber(g, secLeft, boardX + boardW / 2, boxY + 11, accentColor);
        }

        int sideW = 92;
        int sideH = 104;
        int sideX = boardX + boardW + 8;
        int sideY = boardY + 18;
        boolean drawSide = sideX + sideW < this.width - 4;
        if (drawSide) {
            HudDrawHelper.drawPanel(g, sideX, sideY, sideW, sideH, 0xCC0D0E13, 0xFF3E4454);
        }

        // Left free area for popups (MISS / GOOD / PERFECT / CHORD xN) so falling notes are never obscured
        boolean hasLeftZone = boardX >= 92;
        int leftZoneW = hasLeftZone ? Math.min(92, boardX - 10) : 0;
        int leftZoneX = hasLeftZone ? (boardX - 8 - leftZoneW) : 4;
        int leftZoneCenterX = hasLeftZone ? (leftZoneX + leftZoneW / 2) : Math.max(46, boardX / 2);
        int leftJudgeY = hasLeftZone ? (hitLineY - 2) : Math.min(this.height - 14, boardY + BOARD_H + 6);
        int leftChordY = hasLeftZone ? (hitLineY + 14) : Math.min(this.height - 20, boardY + BOARD_H + 18);
        int leftBannerY = hasLeftZone ? (hitLineY - 24) : Math.min(this.height - 26, boardY + BOARD_H + 6);

        if (hasLeftZone && !inCountdown
                && (nowWall < judgeUntilMs || nowWall < tempoBannerUntilMs || nowWall < goBannerUntilMs
                || perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK)) {
            HudDrawHelper.drawPanel(g, leftZoneX, hitLineY - 32, leftZoneW, 66, 0xAA0D0E13, 0xFF3E4454);
        }

        g.nextStratum();

        g.centeredText(this.font, Component.translatable(subtitleKey).withStyle(ChatFormatting.BOLD),
                boardX + boardW / 2, boardY + 10, accentColor);

        if (inCountdown) {
            int boxY = playTopY + (hitLineY - playTopY - 68) / 2 - 4;
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.ready").withStyle(ChatFormatting.GRAY),
                    boardX + boardW / 2, boxY + 55, 0xFFCFD6E6);
        } else if (nowWall < goBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.go").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    leftZoneCenterX, leftBannerY, 0xFF4ADE4A);
        }

        for (int lane = 0; lane < laneCount; lane++) {
            int cx = lanesX + lane * LANE_W + LANE_W / 2;
            boolean pressed = !inCountdown && nowWall < laneFlashUntilMs[lane];
            g.centeredText(this.font, RhythmKeyBindings.laneLabel(lane), cx, hitLineY + 14,
                    pressed ? LANE_HIGHLIGHT[lane % LANE_HIGHLIGHT.length] : 0xFFCFD6E6);
        }

        if (!inCountdown && nowWall < judgeUntilMs && !judgeKey.isEmpty()) {
            g.centeredText(this.font, Component.translatable(judgeKey).withStyle(ChatFormatting.BOLD),
                    leftZoneCenterX, leftJudgeY, judgeColor);
        }
        if (!inCountdown && nowWall < tempoBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.tempo_shift").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    leftZoneCenterX, leftBannerY, 0xFFFFD700);
        }
        if (phase == Phase.AWAITING_RESULT) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.awaiting_result").withStyle(ChatFormatting.AQUA),
                    boardX + boardW / 2, boardY + BOARD_H / 2 - 4, 0xFF55E2E9);
        }

        if (drawSide) {
            double mult = Math.min(startPayload.maxRewardMultiplier(), 1.0 + maxCombo * startPayload.comboMultiplierStep());
            int estLoss = misses * startPayload.xpLossPerMiss();
            int estGain = (int) Math.round(startPayload.baseCatchXp() * mult);
            g.text(this.font, Component.translatable("rhythmcraft.hud.combo", combo), sideX + 7, sideY + 8, 0xFFFFD700, true);
            g.text(this.font, Component.translatable("rhythmcraft.hud.mult", String.format("%.2f", mult)), sideX + 7, sideY + 22, 0xFF55E2E9, true);
            g.text(this.font, Component.translatable("rhythmcraft.hud.hits", perfects + goods, chart.notes().size()), sideX + 7, sideY + 38, 0xFF4ADE4A, true);
            if (startPayload.baseCatchXp() > 0 || startPayload.xpLossPerMiss() > 0) {
                g.text(this.font, Component.translatable("rhythmcraft.hud.xp_gain", estGain), sideX + 7, sideY + 56, 0xFF80FF80, true);
                g.text(this.font, Component.translatable("rhythmcraft.hud.xp_loss", estLoss), sideX + 7, sideY + 70, estLoss > 0 ? 0xFFFF6666 : 0xFF999999, true);
            }
        }

        renderPerfectMultiNoteParticles(g);
        if (!inCountdown && perfectStreak >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
            renderPerfectChordBadge(g, leftZoneCenterX, leftChordY, perfectStreak);
        }
        if (drawSide) {
            renderFishingCatchPreview(g, sideX, sideY + sideH + 6);
        } else {
            renderFishingCatchPreviewCentered(g, this.width / 2, 4);
        }
    }

    private static void drawNoteBubble(GuiGraphicsExtractor g, int cx, int cy, int lane, boolean syncopated) {
        int idx = lane % LANE_MAIN.length;
        int outline = syncopated ? 0xFFFFD700 : LANE_OUTLINE[idx];
        int main = LANE_MAIN[idx];
        int x = cx - 6;
        int y = cy - 6;

        g.fill(x + 3, y, x + 9, y + 1, outline);
        g.fill(x + 3, y + 11, x + 9, y + 12, outline);
        g.fill(x + 1, y + 1, x + 3, y + 3, outline);
        g.fill(x + 9, y + 1, x + 11, y + 3, outline);
        g.fill(x + 1, y + 9, x + 3, y + 11, outline);
        g.fill(x + 9, y + 9, x + 11, y + 11, outline);
        g.fill(x, y + 3, x + 1, y + 9, outline);
        g.fill(x + 11, y + 3, x + 12, y + 9, outline);

        g.fill(x + 3, y + 1, x + 9, y + 2, main);
        g.fill(x + 2, y + 2, x + 10, y + 8, main);
        g.fill(x + 1, y + 3, x + 11, y + 8, main);
        g.fill(x + 1, y + 8, x + 11, y + 9, LANE_SHADOW[idx]);
        g.fill(x + 2, y + 9, x + 10, y + 10, LANE_SHADOW[idx]);
        g.fill(x + 3, y + 10, x + 9, y + 11, LANE_SHADOW[idx]);
        g.fill(x + 3, y + 3, x + 6, y + 5, LANE_HIGHLIGHT[idx]);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (phase == Phase.PLAYING) {
            int lane = RhythmKeyBindings.resolveLane(event, laneCount);
            if (lane >= 0) {
                if (!laneKeyDown[lane]) {
                    laneKeyDown[lane] = true;
                    handleLanePress(lane);
                }
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int lane = RhythmKeyBindings.resolveLane(event, laneCount);
        if (lane >= 0 && lane < laneKeyDown.length) {
            laneKeyDown[lane] = false;
            return true;
        }
        return super.keyReleased(event);
    }
}
