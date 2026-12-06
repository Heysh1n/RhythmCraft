package com.hs1n.rhythmcraft.core.osu;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.RhythmKeyBindings;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmScreenBase;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class OsuScreen extends RhythmScreenBase {
    private static final int[] GROUP_MAIN = {0xFF22D3EE, 0xFF34D399, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA};
    private static final int[] GROUP_INNER = {0xFF0E7490, 0xFF065F46, 0xFFB45309, 0xFF9D174D, 0xFF5B21B6};

    private record VisibleCircle(RhythmPattern.OsuCircle circle, int cx, int cy, float alpha, float approachScale, boolean hovered) {}

    private final RhythmPattern.OsuChart chart;
    private final OsuController controller;
    private final InputConstants.Key primaryKey;
    private final InputConstants.Key secondaryKey;
    private final boolean allowPianoKeys;
    private final Set<InputConstants.Key> heldKeys = new HashSet<>();

    private final double[] glfwCurX = new double[1];
    private final double[] glfwCurY = new double[1];
    private final int[] glfwWinW = new int[1];
    private final int[] glfwWinH = new int[1];
    private double cursorX = -1000.0;
    private double cursorY = -1000.0;
    private boolean centeredOnce;

    public OsuScreen(RhythmPayloads.StartSessionPayload payload) {
        super(Component.translatable("rhythmcraft.mode.osu"), payload);
        this.chart = RhythmPattern.generateOsu(payload.seed(), payload.patternParams());
        RhythmCraftConfig.OsuSettings osu = RhythmCraftConfig.get().fishing.osu;
        this.primaryKey = RhythmKeyBindings.parseKey(osu.keyPrimary, "key.keyboard.z");
        this.secondaryKey = RhythmKeyBindings.parseKey(osu.keySecondary, "key.keyboard.x");
        this.allowPianoKeys = osu.allowPianoKeys;
        this.controller = new OsuController(payload, chart, countdownMs, osu.approachMs, osu.circleRadiusPx);
    }

    @Override
    protected void init() {
        super.init();
        if (phase == Phase.PLAYING && !centeredOnce) {
            centeredOnce = true;
            centerCursor();
        }
    }

    private void centerCursor() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || !mc.isWindowActive() || mc.getWindow() == null) return;
            long handle = mc.getWindow().handle();
            if (handle == 0L) return;
            GLFW.glfwGetWindowSize(handle, glfwWinW, glfwWinH);
            if (glfwWinW[0] > 6 && glfwWinH[0] > 6) {
                GLFW.glfwSetCursorPos(handle, glfwWinW[0] / 2.0, glfwWinH[0] / 2.0);
                cursorX = this.width / 2.0;
                cursorY = this.height / 2.0;
            }
        } catch (Throwable ignored) {
        }
    }

    private void clampCursor() {
        if (phase != Phase.PLAYING || controller.finished) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || !mc.isWindowActive() || mc.isPaused() || mc.getWindow() == null) return;
            long handle = mc.getWindow().handle();
            if (handle == 0L) return;
            GLFW.glfwGetWindowSize(handle, glfwWinW, glfwWinH);
            if (glfwWinW[0] <= 6 || glfwWinH[0] <= 6) return;
            GLFW.glfwGetCursorPos(handle, glfwCurX, glfwCurY);
            double cx = Math.clamp(glfwCurX[0], 2.0, glfwWinW[0] - 3.0);
            double cy = Math.clamp(glfwCurY[0], 2.0, glfwWinH[0] - 3.0);
            if (cx != glfwCurX[0] || cy != glfwCurY[0]) {
                GLFW.glfwSetCursorPos(handle, cx, cy);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        cursorX = mouseX;
        cursorY = mouseY;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    protected void stepPlayback() {
        for (OsuController.PerfectBurstEvent ev : controller.drainPerfectBursts()) {
            spawnPerfectMultiNoteBurst(ev.x(), ev.y(), ev.perfectStreak());
        }
        if (controller.update(this.width, this.height)) {
            finishSession(controller.totalElapsedMs() - countdownMs, controller.recordedInputs());
        }
    }

    @Override
    protected void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        cursorX = mouseX;
        cursorY = mouseY;
        clampCursor();

        int totalMs = controller.totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        boolean inCountdown = phase == Phase.PLAYING && elapsedMs < 0;
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int radius = controller.circleRadius();
        int approachMs = controller.approachMs();
        double goodWin = startPayload.goodWindowMs();

        List<VisibleCircle> visible = new ArrayList<>();
        if (!inCountdown) {
            List<RhythmPattern.OsuCircle> circles = chart.circles();
            boolean[] resolved = controller.resolved();
            double rSq = (double) radius * radius;
            for (int i = 0; i < circles.size(); i++) {
                if (resolved[i]) continue;
                RhythmPattern.OsuCircle c = circles.get(i);
                int dt = c.hitTimeMs() - elapsedMs;
                if (dt > approachMs) break;
                if (dt < -(int) Math.ceil(goodWin)) continue;

                int cx = OsuController.toScreenX(c.normX(), this.width, radius);
                int cy = OsuController.toScreenY(c.normY(), this.height, radius);
                float u = Math.clamp(1.0f - (float) dt / Math.max(1.0f, approachMs), 0.0f, 1.0f);
                float alpha = dt >= 0 ? Math.clamp(u / 0.22f, 0.0f, 1.0f) : Math.clamp(1.0f - (float) (-dt) / Math.max(1.0f, (float) goodWin), 0.0f, 1.0f);
                float scale = dt >= 0 ? 1.0f + 1.55f * (1.0f - u) : 1.0f;
                double dx = cursorX - cx;
                double dy = cursorY - cy;
                visible.add(new VisibleCircle(c, cx, cy, alpha, scale, dx * dx + dy * dy <= rSq));
            }
            renderFollowPoints(g, radius, approachMs, elapsedMs);
        }

        for (OsuController.RingBurst burst : controller.bursts()) {
            int age = totalMs - burst.createdMs();
            if (age < 0 || age > OsuController.BURST_MS) continue;
            float p = (float) age / OsuController.BURST_MS;
            HudDrawHelper.drawCircleOutline(g, burst.x(), burst.y(), radius + Math.round(p * 16.0f), 2,
                    HudDrawHelper.withAlpha(burst.color(), (1.0f - p) * (1.0f - p) * 0.85f));
        }

        for (int i = visible.size() - 1; i >= 0; i--) {
            drawCircle(g, visible.get(i), radius);
        }

        int hudW = Math.clamp(this.width - 24, 160, 276);
        int hudX = centerX - hudW / 2;
        int hudY = 6;
        HudDrawHelper.drawPanel(g, hudX, hudY, hudW, 34, 0xA80B0E16, (accentColor & 0x00FFFFFF) | 0xCC000000);
        float progress = inCountdown ? 0.0f : (float) elapsedMs / Math.max(1, chart.totalDurationMs());
        HudDrawHelper.drawProgressBar(g, hudX + 4, hudY + 14, hudW - 8, 3, progress, 0xAA1F2433, accentColor);

        if (inCountdown) {
            int secLeft = Math.max(1, (int) Math.ceil((countdownMs - totalMs) / 1000.0));
            HudDrawHelper.drawPanel(g, centerX - 40, centerY - 34, 80, 68, 0xD80D1018, accentColor);
            drawBigNumber(g, secLeft, centerX, centerY - 24, accentColor);
        }

        g.nextStratum();

        for (int i = visible.size() - 1; i >= 0; i--) {
            VisibleCircle vc = visible.get(i);
            g.centeredText(this.font, String.valueOf(vc.circle().comboNumber()), vc.cx(), vc.cy() - 4,
                    HudDrawHelper.withAlpha(0xFFFFFFFF, Math.max(0.25f, vc.alpha())));
        }

        for (OsuController.HitPopup popup : controller.popups()) {
            int age = totalMs - popup.createdMs();
            if (age < 0 || age > OsuController.POPUP_MS) continue;
            float p = (float) age / OsuController.POPUP_MS;
            float alpha = p < 0.65f ? 1.0f : 1.0f - (p - 0.65f) / 0.35f;
            g.centeredText(this.font, Component.translatable(popup.judgeKey()).withStyle(ChatFormatting.BOLD),
                    popup.x(), popup.y() - 6 - Math.round(p * 14.0f), HudDrawHelper.withAlpha(popup.color(), alpha));
        }

        Component header = Component.translatable("rhythmcraft.mode.osu")
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(subtitleKey).withStyle(ChatFormatting.BOLD));
        g.centeredText(this.font, header, centerX, hudY + 3, accentColor);

        double mult = Math.min(startPayload.maxRewardMultiplier(), 1.0 + controller.maxCombo * startPayload.comboMultiplierStep());
        int estLoss = controller.totalMisses() * startPayload.xpLossPerMiss();
        int estGain = (int) Math.round(startPayload.baseCatchXp() * mult);
        StringBuilder stats = new StringBuilder();
        stats.append("x").append(controller.combo)
                .append("  ").append((int) Math.round(controller.liveAccuracyPct())).append("%  ")
                .append(controller.perfects + controller.goods).append("/").append(chart.circles().size());
        if (startPayload.baseCatchXp() > 0 || startPayload.xpLossPerMiss() > 0) {
            stats.append("  +").append(estGain).append("XP");
            if (estLoss > 0) stats.append("  -").append(estLoss);
        }
        g.centeredText(this.font, stats.toString(), centerX, hudY + 21, (estLoss > 0 && estLoss > estGain) ? 0xFFFF8080 : 0xFFE6ECF8);

        Component hint = Component.translatable("rhythmcraft.osu.controls_hint").withStyle(ChatFormatting.AQUA);
        g.centeredText(this.font, hint, centerX, this.height - 12, 0xFFCFD6E6);

        if (inCountdown) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.ready").withStyle(ChatFormatting.GRAY),
                    centerX, centerY + 22, 0xFFCFD6E6);
        } else if (totalMs < controller.goBannerUntilMs()) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.go").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    centerX, centerY - 24, 0xFF4ADE4A);
        }
        if (!inCountdown && totalMs < controller.tempoBannerUntilMs()) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.tempo_shift").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    centerX, hudY + 39, 0xFFFFD700);
        }
        if (phase == Phase.AWAITING_RESULT) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.awaiting_result").withStyle(ChatFormatting.AQUA),
                    centerX, centerY - 4, 0xFF55E2E9);
        }

        for (OsuController.PerfectBurstEvent ev : controller.drainPerfectBursts()) {
            spawnPerfectMultiNoteBurst(ev.x(), ev.y(), ev.perfectStreak());
        }
        renderPerfectMultiNoteParticles(g);
        if (!inCountdown && controller.perfectStreak() >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
            renderPerfectChordBadge(g, centerX, this.height - 32, controller.perfectStreak());
        }
        int previewW = fishingCatchPreviewWidth();
        if (previewW > 0) {
            if (hudX > previewW + 12) {
                renderFishingCatchPreview(g, 8, 8);
            } else {
                renderFishingCatchPreviewCentered(g, centerX, hudY + 38);
            }
        }
    }

    private static void drawCircle(GuiGraphicsExtractor g, VisibleCircle vc, int radius) {
        int groupIdx = Math.floorMod(vc.circle().comboGroup(), GROUP_MAIN.length);
        int main = GROUP_MAIN[groupIdx];
        int inner = GROUP_INNER[groupIdx];
        float a = vc.alpha();

        HudDrawHelper.fillCircle(g, vc.cx(), vc.cy(), radius + 2, HudDrawHelper.withAlpha(0xFF0A0D14, a * 0.55f));
        HudDrawHelper.fillCircle(g, vc.cx(), vc.cy(), radius, HudDrawHelper.withAlpha(main, a * 0.88f));
        HudDrawHelper.fillCircle(g, vc.cx(), vc.cy(), Math.max(4, radius - 5), HudDrawHelper.withAlpha(inner, a * 0.65f));
        HudDrawHelper.drawCircleOutline(g, vc.cx(), vc.cy(), radius, vc.hovered() ? 3 : 2,
                vc.hovered() ? HudDrawHelper.withAlpha(0xFFFFFFFF, Math.min(1.0f, a + 0.15f))
                        : HudDrawHelper.withAlpha(0xFFF5F8FF, a * 0.95f));

        int approachR = Math.max(radius, Math.round(radius * vc.approachScale()));
        if (approachR > radius) {
            HudDrawHelper.drawCircleOutline(g, vc.cx(), vc.cy(), approachR, 2,
                    HudDrawHelper.withAlpha(main, Math.clamp(0.30f + a * 0.65f, 0.0f, 1.0f)));
        }
    }

    private void renderFollowPoints(GuiGraphicsExtractor g, int radius, int approachMs, int elapsedMs) {
        List<RhythmPattern.OsuCircle> circles = chart.circles();
        boolean[] resolved = controller.resolved();
        for (int i = 0; i < circles.size() - 1; i++) {
            RhythmPattern.OsuCircle c1 = circles.get(i);
            RhythmPattern.OsuCircle c2 = circles.get(i + 1);
            if (c1.comboGroup() != c2.comboGroup() || resolved[i + 1]) continue;
            int showStart = c2.hitTimeMs() - approachMs;
            if (elapsedMs < showStart || elapsedMs > c2.hitTimeMs()) continue;

            int x1 = OsuController.toScreenX(c1.normX(), this.width, radius);
            int y1 = OsuController.toScreenY(c1.normY(), this.height, radius);
            int x2 = OsuController.toScreenX(c2.normX(), this.width, radius);
            int y2 = OsuController.toScreenY(c2.normY(), this.height, radius);
            double dx = x2 - x1;
            double dy = y2 - y1;
            double dist = Math.hypot(dx, dy);
            double pad = radius + 6.0;
            if (dist <= pad * 2.0 + 6.0) continue;

            float progress = Math.clamp((float) (elapsedMs - showStart) / Math.max(1.0f, approachMs), 0.0f, 1.0f);
            int dotCount = Math.clamp((int) ((dist - pad * 2.0) / 18.0), 3, 6);
            int rgb = GROUP_MAIN[Math.floorMod(c1.comboGroup(), GROUP_MAIN.length)];
            for (int k = 0; k < dotCount; k++) {
                double frac = (k + 1.0) / (dotCount + 1.0);
                double along = pad + frac * (dist - pad * 2.0);
                int px = (int) Math.round(x1 + (dx / dist) * along);
                int py = (int) Math.round(y1 + (dy / dist) * along);
                float a = Math.clamp(0.22f + 0.55f * (1.0f - Math.abs(progress - (float) frac)), 0.0f, 1.0f);
                g.fill(px - 1, py - 1, px + 2, py + 2, HudDrawHelper.withAlpha(rgb, a));
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        cursorX = event.x();
        cursorY = event.y();
        if (phase == Phase.PLAYING && (event.button() == 0 || event.button() == 1)) {
            controller.triggerAt(event.x(), event.y(), this.width, this.height);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (phase == Phase.PLAYING) {
            InputConstants.Key pressed = InputConstants.getKey(event);
            boolean isTrigger = (pressed != InputConstants.UNKNOWN && (pressed.equals(primaryKey) || pressed.equals(secondaryKey)))
                    || (allowPianoKeys && (RhythmKeyBindings.resolveLane(event, 2) >= 0
                    || event.key() == InputConstants.KEY_D || event.key() == InputConstants.KEY_F));
            if (isTrigger) {
                if (heldKeys.add(pressed)) {
                    controller.triggerAt(cursorX, cursorY, this.width, this.height);
                }
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (heldKeys.remove(InputConstants.getKey(event))) {
            return true;
        }
        return super.keyReleased(event);
    }
}
