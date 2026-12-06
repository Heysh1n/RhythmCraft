package com.hs1n.rhythmcraft.core.duel;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmKeyBindings;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import com.hs1n.rhythmcraft.core.RhythmScreenBase;
import com.hs1n.rhythmcraft.core.RhythmSoundPlayer;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class DuelScreen extends RhythmScreenBase {
    private static final int GRADIENT_STRIPS = 10;
    private static final int[] DIR_DX = {-1, 0, 0, 1};
    private static final int[] DIR_DY = {0, -1, 1, 0};

    private static final int[] STD_MAIN = {0xFF3CE85A, 0xFF2EDBF0, 0xFFFFCA28, 0xFFFF782E};
    private static final int[] STD_HI = {0xFFD8FFE0, 0xFFD2FAFF, 0xFFFFF4C2, 0xFFFFDEC7};
    private static final int[] CB_MAIN = {0xFF56B4E9, 0xFFE69F00, 0xFF009E73, 0xFFF0E442};
    private static final int[] CB_HI = {0xFFDDF2FF, 0xFFFFECB8, 0xFFC2F7E7, 0xFFFFFCC4};

    private static final int FEINT_MAIN = 0xFFFF2A6D;
    private static final int FEINT_ACCENT = 0xFFB83DFF;
    private static final int FEINT_CB_MAIN = 0xFFCC79A7;
    private static final int MISS_RED = 0xFFAA1C28;
    private static final int BAITED_FLASH = 0xFFFF1E4C;

    private static final String[] FISH_SILHOUETTE = {
            "0000111000000", "1001111110000", "1111111111100", "0111111111211",
            "1111111111100", "1001111110000", "0000110000000"
    };

    private static final String[] ANVIL_SILHOUETTE = {
            "2222222222220", "1111111111111", "0111111111100", "0000111100000",
            "0000111100000", "0011111111000", "0111111111100"
    };

    private static final String[] FLASK_SILHOUETTE = {
            "00002220000", "00001010000", "00001010000", "00010001000",
            "00103330100", "01033333010", "01033233010", "00133333100",
            "00011111000"
    };

    private static final String[] BRUSH_SILHOUETTE = {
            "00000000033", "00000000333", "00000003330", "00000022200",
            "00000222000", "00001100000", "00011000000", "00110000000",
            "01100000000", "11000000000"
    };

    private static final String[] FLAME_SILHOUETTE = {
            "000010000", "000110000", "001121000", "011221100",
            "012232100", "112332110", "112332110", "011221100",
            "001111000"
    };

    private static final String[] EMERALD_SILHOUETTE = {
            "000111000", "001222100", "012332210", "123322111",
            "123221111", "122211111", "012111110", "001111100",
            "000111000"
    };

    private record DuelTheme(int primary, int highlight, int panelBg, int sparkAccent) {}

    private final RhythmPattern.DuelChart chart;
    private final DuelController controller;
    private final DuelTheme theme;
    private final double edgeBandWidthPct;
    private final boolean colorblind;
    private final boolean showCenterFish;
    private final boolean legacyRings;
    private final boolean[] dirKeyDown = new boolean[RhythmPattern.DUEL_DIRS];

    public DuelScreen(RhythmPayloads.StartSessionPayload payload) {
        super(Component.translatable("rhythmcraft.mode.duel"), payload);
        this.chart = RhythmPattern.generateDuel(payload.seed(), payload.patternParams(), payload.modeExtraParam());
        this.theme = themeFor(this.feature);
        RhythmCraftConfig.DuelSettings d = RhythmCraftConfig.get().fishing.duel;
        this.edgeBandWidthPct = Math.clamp(d.edgeBandWidthPct, 5.0, 25.0);
        this.colorblind = d.colorblindMode;
        this.showCenterFish = this.feature == RhythmFeatureType.FISHING && d.showCenterFish;
        this.legacyRings = d.legacyRings;
        this.controller = new DuelController(payload, chart, countdownMs, d.approachMs, d.minGapMs, d.visualOffsetMs);
    }

    private static DuelTheme themeFor(RhythmFeatureType feature) {
        return switch (feature) {
            case FISHING -> new DuelTheme(0xFF2EDBF0, 0xFF9AF6FF, 0xAA08161E, 0xFF8EF4FF);
            case FORGING -> new DuelTheme(0xFFFF9248, 0xFFFFDC8C, 0xAA1A100A, 0xFFFFB84D);
            case ENCHANTING -> new DuelTheme(0xFFB86BFF, 0xFFEBD2FF, 0xAA140C1F, 0xFFD99BFF);
            case BREWING -> new DuelTheme(0xFF34D399, 0xFFB6FFE2, 0xAA091812, 0xFF6EF5C0);
            case ARCHAEOLOGY -> new DuelTheme(0xFFE6B84C, 0xFFFFEBB0, 0xAA1A150B, 0xFFFFD878);
            case SMELTING -> new DuelTheme(0xFFFF6B35, 0xFFFFD199, 0xAA1C0C08, 0xFFFF9A5C);
            case TRADING -> new DuelTheme(0xFF22C55E, 0xFFBBF7D0, 0xAA081A10, 0xFF6EE7B7);
        };
    }

    private int dirMain(int dir) { return colorblind ? CB_MAIN[dir] : STD_MAIN[dir]; }
    private int dirHi(int dir) { return colorblind ? CB_HI[dir] : STD_HI[dir]; }

    @Override
    protected void stepPlayback() {
        if (controller.update()) {
            finishSession(controller.totalElapsedMs() - countdownMs, controller.recordedInputs());
        }
    }

    @Override
    protected void renderResultBackdrop(GuiGraphicsExtractor g) {
        int accent = HitRating.Outcome.fromOrdinal(serverResult.outcomeOrdinal()).accentColor();
        int bw = Math.clamp((int) Math.round(this.width * Math.min(8.0, edgeBandWidthPct) / 100.0), 18, 44);
        int bh = Math.clamp((int) Math.round(this.height * Math.min(8.0, edgeBandWidthPct) / 100.0), 16, 40);
        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            drawMiteredGradient(g, dir, bw, bh, accent, 0.24f);
        }
    }

    @Override
    protected void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int totalMs = controller.totalElapsedMs();
        int elapsedMs = totalMs - countdownMs;
        int visualMs = elapsedMs + controller.visualOffsetMs();
        boolean inCountdown = phase == Phase.PLAYING && elapsedMs < 0;

        int bandW = Math.clamp((int) Math.round(this.width * edgeBandWidthPct / 100.0), 26, Math.max(26, this.width / 3));
        int bandH = Math.clamp((int) Math.round(this.height * edgeBandWidthPct / 100.0), 24, Math.max(24, this.height / 3));
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        DuelController.BandState bands = controller.computeBands(totalMs, visualMs, inCountdown);

        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            renderEdgeBand(g, dir, bandW, bandH, totalMs, inCountdown, bands);
            if (!inCountdown) {
                renderFeedbackOverlay(g, dir, bandW, bandH, bands.isFeint[dir], visualMs);
                if (!bands.isFeint[dir] && bands.showStreak[dir] && bands.streakRem[dir] > 0) {
                    int[] bp = badgePos(dir, bandW, bandH);
                    drawStreakPips(g, dir, bp[0], bp[1], bands.streakRem[dir], dirHi(dir));
                }
            }
        }

        if (!inCountdown) {
            renderSparks(g, bandW, bandH, visualMs);
        }

        renderFeatureCenter(g, centerX, centerY, totalMs, inCountdown);

        if (legacyRings) {
            renderLegacyRings(g, centerX, centerY, totalMs, visualMs, inCountdown);
        }

        int hudW = Math.min(256, Math.max(120, this.width - bandW * 2 - 12));
        int hudX = centerX - hudW / 2;
        int hudY = bandH + 6;
        boolean showHud = (this.height - bandH * 2) >= 72;
        if (showHud) {
            HudDrawHelper.drawPanel(g, hudX, hudY, hudW, 34, theme.panelBg, (theme.primary & 0x00FFFFFF) | 0xCC000000);
            float progress = inCountdown ? 0.0f : (float) elapsedMs / Math.max(1, chart.totalDurationMs());
            HudDrawHelper.drawProgressBar(g, hudX + 4, hudY + 14, hudW - 8, 3, progress, 0xAA1F2433, theme.primary);
        }

        if (inCountdown) {
            int secLeft = Math.max(1, (int) Math.ceil((countdownMs - totalMs) / 1000.0));
            HudDrawHelper.drawPanel(g, centerX - 40, centerY - 34, 80, 68, 0xD80D1018, theme.primary);
            drawBigNumber(g, secLeft, centerX, centerY - 24, theme.primary);
        }

        String[] badges = new String[RhythmPattern.DUEL_DIRS];
        int[][] bp = new int[RhythmPattern.DUEL_DIRS][];
        int[] badgeColor = new int[RhythmPattern.DUEL_DIRS];
        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            badges[dir] = RhythmKeyBindings.duelBadge(dir);
            bp[dir] = badgePos(dir, bandW, bandH);
            float bright = controller.effectiveBrightness(dir, bands.intensity[dir], visualMs);
            int pillW = Math.max(22, this.font.width(badges[dir]) + (colorblind ? 18 : 10));
            int px = bp[dir][0] - pillW / 2;
            int py = bp[dir][1] - 7;
            int base = bands.isFeint[dir] ? (colorblind ? FEINT_CB_MAIN : FEINT_MAIN) : dirMain(dir);
            int bgA = Math.clamp((int) (0x60 + bright * 0x55), 0x55, 0xCC);
            int borderA = Math.clamp((int) (0x55 + bright * 0xAA), 0x55, 0xFF);
            HudDrawHelper.drawPanel(g, px, py, pillW, 14, (bgA << 24) | 0x0B0E16, (borderA << 24) | (base & 0x00FFFFFF));
            if (colorblind) {
                drawColorblindIcon(g, dir, px + 6, bp[dir][1], (borderA << 24) | (base & 0x00FFFFFF));
            }
            int txtA = Math.clamp((int) (0x99 + bright * 0x66), 0x99, 0xFF);
            int txtRgb = bands.isFeint[dir]
                    ? (((totalMs / 85) % 2 == 0) ? 0xFFFFFF : 0xFFFF99B8)
                    : (bright > 0.72f ? 0xFFFFFF : (dirHi(dir) & 0x00FFFFFF));
            badgeColor[dir] = (txtA << 24) | txtRgb;
        }

        g.nextStratum();

        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            g.centeredText(this.font, badges[dir], bp[dir][0] + (colorblind ? 4 : 0), bp[dir][1] - 4, badgeColor[dir]);
            if (!inCountdown && bands.showStreak[dir] && bands.streakRem[dir] > 4) {
                int ox = (dir == RhythmPattern.DIR_LEFT || dir == RhythmPattern.DIR_RIGHT) ? bp[dir][0] : bp[dir][0] + 24;
                int oy = (dir == RhythmPattern.DIR_LEFT || dir == RhythmPattern.DIR_RIGHT)
                        ? bp[dir][1] + 47
                        : (dir == RhythmPattern.DIR_UP ? bp[dir][1] + 10 : bp[dir][1] - 17);
                g.centeredText(this.font, "+" + (bands.streakRem[dir] - 4), ox, oy, 0xFFFFE57F);
            }
        }

        if (showHud) {
            Component header = Component.translatable("rhythmcraft.mode.duel")
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(subtitleKey).withStyle(ChatFormatting.BOLD));
            g.centeredText(this.font, header, centerX, hudY + 3, theme.primary);

            double mult = Math.min(startPayload.maxRewardMultiplier(), 1.0 + controller.maxCombo * startPayload.comboMultiplierStep());
            int estLoss = controller.totalMisses() * startPayload.xpLossPerMiss();
            int estGain = (int) Math.round(startPayload.baseCatchXp() * mult);
            StringBuilder stats = new StringBuilder();
            stats.append("x").append(controller.combo)
                    .append("  ").append(String.format("%.2fx", mult))
                    .append("  ").append(controller.perfects + controller.goods).append("/").append(chart.attackCount());
            if (startPayload.baseCatchXp() > 0 || startPayload.xpLossPerMiss() > 0) {
                stats.append("  +").append(estGain).append("XP");
                if (estLoss > 0) stats.append("  -").append(estLoss);
            }
            g.centeredText(this.font, stats.toString(), centerX, hudY + 21,
                    (estLoss > 0 && estLoss > estGain) ? 0xFFFF8080 : 0xFFE6ECF8);
        }

        if ((this.height - bandH * 2) >= 120) {
            Component hint = Component.translatable("rhythmcraft.duel.feint_hint").withStyle(ChatFormatting.LIGHT_PURPLE);
            g.centeredText(this.font, hint, centerX, this.height - bandH - 13, 0xFFCFD6E6);
        }

        if (inCountdown) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.ready").withStyle(ChatFormatting.GRAY),
                    centerX, centerY + 22, 0xFFCFD6E6);
        } else if (totalMs < controller.goBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.countdown.go").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    centerX, centerY - 24, 0xFF4ADE4A);
        }
        if (!inCountdown && totalMs < controller.judgeUntilMs && !controller.judgeKey.isEmpty()) {
            g.centeredText(this.font, Component.translatable(controller.judgeKey).withStyle(ChatFormatting.BOLD),
                    centerX, Math.min(this.height - bandH - 26, centerY + 24), controller.judgeColor);
        }
        if (!inCountdown && totalMs < controller.tempoBannerUntilMs) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.tempo_shift").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    centerX, showHud ? hudY + 39 : bandH + 8, 0xFFFFD700);
        }
        if (phase == Phase.AWAITING_RESULT) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.awaiting_result").withStyle(ChatFormatting.AQUA),
                    centerX, centerY - 4, theme.primary);
        }

        for (DuelController.PerfectParryBurst ev : controller.drainPerfectBursts()) {
            int[] pos = badgePos(ev.dir(), bandW, bandH);
            spawnPerfectMultiNoteBurst(pos[0], pos[1], ev.perfectStreak());
        }
        renderPerfectMultiNoteParticles(g);
        if (!inCountdown && controller.perfectStreak() >= RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) {
            int badgeY = (!inCountdown && totalMs < controller.tempoBannerUntilMs)
                    ? (showHud ? hudY + 52 : bandH + 22)
                    : (showHud ? hudY + 38 : bandH + 8);
            renderPerfectChordBadge(g, centerX, badgeY, controller.perfectStreak());
        }
        renderFishingCatchPreviewCentered(g, centerX, this.height - bandH - 38);
    }

    private void renderFeatureCenter(GuiGraphicsExtractor g, int cx, int cy, int totalMs, boolean inCountdown) {
        if (inCountdown) return;

        double bpm = Math.max(40.0, startPayload.patternParams().bpm());
        double beatCycle = (Math.max(0, totalMs) / (60000.0 / bpm));
        double beatPhase = beatCycle * Math.PI * 2.0;
        float beatFrac = (float) (beatCycle - Math.floor(beatCycle));
        boolean beatPulse = Math.sin(beatPhase) > 0.72;

        float lungeFrac = 0.0f;
        int lx = 0;
        int ly = 0;
        if (totalMs < controller.lastLungeUntilMs && controller.lastLungeDir >= 0) {
            lungeFrac = Math.clamp((controller.lastLungeUntilMs - totalMs) / 160.0f, 0.0f, 1.0f);
            lx = Math.round(DIR_DX[controller.lastLungeDir] * 5.0f * lungeFrac);
            ly = Math.round(DIR_DY[controller.lastLungeDir] * 5.0f * lungeFrac);
        }

        switch (this.feature) {
            case FISHING -> {
                if (showCenterFish) {
                    int rippleR = 12 + Math.round(beatFrac * 14.0f);
                    int rippleA = Math.clamp((int) ((1.0f - beatFrac) * 0x7A), 0, 0x7A);
                    if (rippleA > 8) {
                        g.outline(cx - rippleR, cy - rippleR / 2, rippleR * 2, rippleR,
                                (rippleA << 24) | (theme.primary & 0x00FFFFFF));
                    }
                    int sx = (int) Math.round(Math.sin(beatPhase * 0.5) * 3.0) + lx;
                    int sy = (int) Math.round(Math.sin(beatPhase) * 2.0) + ly;
                    drawFish(g, cx + sx, cy + sy, beatPulse, theme.primary);
                }
            }
            case FORGING -> drawForgingEmblem(g, cx, cy, beatFrac, beatPulse, lungeFrac, lx, ly);
            case ENCHANTING -> drawEnchantingEmblem(g, cx, cy, beatPhase, beatFrac, lungeFrac);
            case BREWING -> drawBrewingEmblem(g, cx, cy, totalMs, beatFrac, beatPulse, lungeFrac);
            case ARCHAEOLOGY -> drawArchaeologyEmblem(g, cx, cy, beatPhase, beatFrac, lungeFrac, lx);
            case SMELTING -> drawSmeltingEmblem(g, cx, cy, totalMs, beatFrac, beatPulse, lungeFrac);
            case TRADING -> drawTradingEmblem(g, cx, cy, beatPhase, beatFrac, beatPulse, lungeFrac);
        }
    }

    private void drawSmeltingEmblem(GuiGraphicsExtractor g, int cx, int cy, int totalMs, float beatFrac,
                                    boolean pulse, float lungeFrac) {
        int outer = (theme.primary & 0x00FFFFFF) | (pulse || lungeFrac > 0.0f ? 0xEE000000 : 0xCC000000);
        int mid = 0xEEFFAE3B;
        int core = (theme.highlight & 0x00FFFFFF) | 0xF0000000;
        drawSprite(g, FLAME_SILHOUETTE, cx, cy + (pulse ? -1 : 0), 2, outer, mid, core);
        g.fill(cx - 12, cy + 12, cx + 12, cy + 14, 0xCC4A2C22);

        for (int i = 0; i < 5; i++) {
            float rise = ((totalMs * 0.0014f) + i * 0.21f) % 1.0f;
            int ex = cx + (i - 2) * 5 + (int) Math.round(Math.sin(rise * 7.0 + i) * 2.0);
            int ey = cy - 6 - Math.round(rise * 16.0f);
            int ea = Math.clamp((int) ((1.0f - rise) * 235.0f), 0, 235);
            if (ea > 12) {
                g.fill(ex, ey, ex + 2, ey + 2, (ea << 24) | ((i % 2 == 0 ? theme.highlight : theme.primary) & 0x00FFFFFF));
            }
        }
    }

    private void drawTradingEmblem(GuiGraphicsExtractor g, int cx, int cy, double beatPhase,
                                   float beatFrac, boolean pulse, float lungeFrac) {
        int bobY = (int) Math.round(Math.sin(beatPhase) * 2.0);
        int edge = 0xDD15803D;
        int body = (theme.primary & 0x00FFFFFF) | (pulse || lungeFrac > 0.0f ? 0xF0000000 : 0xD4000000);
        int glint = theme.highlight;
        drawSprite(g, EMERALD_SILHOUETTE, cx, cy + bobY, 2, edge, body, glint);

        int ringR = 12 + Math.round((lungeFrac > 0.0f ? (1.0f - lungeFrac) : beatFrac) * 12.0f);
        int ringA = Math.clamp((int) ((1.0f - beatFrac) * 0x88), 0, 0xAA);
        if (ringA > 10) {
            drawDiamondOutline(g, cx, cy + bobY, ringR, (ringA << 24) | (theme.highlight & 0x00FFFFFF));
        }
    }

    private void drawForgingEmblem(GuiGraphicsExtractor g, int cx, int cy, float beatFrac, boolean pulse,
                                   float lungeFrac, int lx, int ly) {
        int ringR = 11 + Math.round((lungeFrac > 0.0f ? (1.0f - lungeFrac) : beatFrac) * 16.0f);
        int ringA = Math.clamp((int) ((lungeFrac > 0.0f ? lungeFrac : (1.0f - beatFrac)) * 0xB8), 0, 0xCC);
        if (ringA > 10) {
            g.outline(cx - ringR, cy - ringR, ringR * 2, ringR * 2, (ringA << 24) | (theme.primary & 0x00FFFFFF));
        }
        int strikeY = cy + (lungeFrac > 0.25f ? 2 : 0) + ly / 2;
        int body = (theme.primary & 0x00FFFFFF) | (pulse || lungeFrac > 0.0f ? 0xE2000000 : 0xBA000000);
        int hi = (theme.highlight & 0x00FFFFFF) | 0xEE000000;
        drawSprite(g, ANVIL_SILHOUETTE, cx + lx / 2, strikeY + 2, 2, body, hi, body);

        int sparkCount = lungeFrac > 0.0f ? 6 : 4;
        for (int i = 0; i < sparkCount; i++) {
            float prog = (beatFrac + i * 0.23f) % 1.0f;
            int a = Math.clamp((int) ((1.0f - prog) * 230.0f), 0, 230);
            if (a <= 12) continue;
            int side = (i % 2 == 0) ? -1 : 1;
            int sx = cx + side * Math.round((4 + i * 2) + prog * 14.0f);
            int sy = strikeY - 4 - Math.round(prog * 14.0f - prog * prog * 6.0f);
            int col = (a << 24) | ((i % 2 == 0 ? theme.highlight : theme.primary) & 0x00FFFFFF);
            g.fill(sx, sy, sx + 2, sy + 2, col);
        }
    }

    private void drawEnchantingEmblem(GuiGraphicsExtractor g, int cx, int cy, double beatPhase,
                                      float beatFrac, float lungeFrac) {
        int outerR = 13 + Math.round(lungeFrac * 6.0f + (1.0f - beatFrac) * 3.0f);
        int innerR = 7 + Math.round(lungeFrac * 3.0f);
        int outerCol = ((0x68 + Math.round(lungeFrac * 0x70)) << 24) | (theme.primary & 0x00FFFFFF);
        int innerCol = ((0x90 + Math.round(lungeFrac * 0x65)) << 24) | (theme.highlight & 0x00FFFFFF);
        drawDiamondOutline(g, cx, cy, outerR, outerCol);
        drawDiamondOutline(g, cx, cy, innerR, innerCol);

        int core = 3 + (lungeFrac > 0.2f ? 1 : 0);
        g.fill(cx - core, cy - core, cx + core, cy + core, (0xCC << 24) | (theme.primary & 0x00FFFFFF));
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, theme.highlight);

        for (int i = 0; i < 4; i++) {
            double ang = beatPhase * 0.35 + i * (Math.PI * 0.5);
            int rx = cx + (int) Math.round(Math.cos(ang) * 19.0);
            int ry = cy + (int) Math.round(Math.sin(ang) * 19.0);
            int col = (i % 2 == 0) ? theme.highlight : theme.primary;
            g.fill(rx - 1, ry - 1, rx + 2, ry + 2, col);
        }
    }

    private void drawBrewingEmblem(GuiGraphicsExtractor g, int cx, int cy, int totalMs, float beatFrac,
                                   boolean pulse, float lungeFrac) {
        int glass = (theme.highlight & 0x00FFFFFF) | 0xBB000000;
        int rim = 0xDDE6ECF8;
        int liquid = (theme.primary & 0x00FFFFFF) | (pulse || lungeFrac > 0.0f ? 0xEE000000 : 0xCC000000);
        drawSprite(g, FLASK_SILHOUETTE, cx, cy + 1, 2, glass, rim, liquid);

        int waveR = 12 + Math.round(beatFrac * 10.0f);
        int waveA = Math.clamp((int) ((1.0f - beatFrac) * 0x80), 0, 0x80);
        if (waveA > 10) {
            g.outline(cx - waveR, cy - waveR, waveR * 2, waveR * 2, (waveA << 24) | (theme.primary & 0x00FFFFFF));
        }

        for (int i = 0; i < 4; i++) {
            float rise = ((totalMs * 0.0011f) + i * 0.27f) % 1.0f;
            int bx = cx + (i - 1) * 4 - 2 + (int) Math.round(Math.sin(rise * 6.0 + i) * 2.0);
            int by = cy - 6 - Math.round(rise * 14.0f);
            int ba = Math.clamp((int) ((1.0f - rise) * 220.0f), 0, 220);
            if (ba > 12) {
                g.fill(bx, by, bx + 2, by + 2, (ba << 24) | ((i % 2 == 0 ? theme.highlight : theme.primary) & 0x00FFFFFF));
            }
        }
    }

    private void drawArchaeologyEmblem(GuiGraphicsExtractor g, int cx, int cy, double beatPhase,
                                       float beatFrac, float lungeFrac, int lx) {
        int sweepX = (int) Math.round(Math.sin(beatPhase * 0.5) * 6.0) + lx / 2;
        int sweepY = (int) Math.round(Math.cos(beatPhase) * 2.0);
        int handle = 0xCC9C6B3B;
        int ferrule = 0xDDD97B48;
        int bristle = (lungeFrac > 0.0f ? theme.highlight : theme.primary);
        drawSprite(g, BRUSH_SILHOUETTE, cx + sweepX, cy + sweepY, 2, handle, ferrule, bristle);

        g.fill(cx - 14, cy + 12, cx + 14, cy + 13, (0x88 << 24) | (theme.primary & 0x00FFFFFF));
        for (int i = 0; i < 5; i++) {
            float drift = (beatFrac + i * 0.21f) % 1.0f;
            int dx = cx + sweepX + 4 + Math.round((i - 2) * 3 + drift * 10.0f);
            int dy = cy + 6 - Math.round(drift * 10.0f);
            int da = Math.clamp((int) ((1.0f - drift) * 210.0f), 0, 210);
            if (da > 12) {
                g.fill(dx, dy, dx + 2, dy + 2, (da << 24) | ((i % 2 == 0 ? theme.highlight : theme.primary) & 0x00FFFFFF));
            }
        }
    }

    private static void drawDiamondOutline(GuiGraphicsExtractor g, int cx, int cy, int radius, int col) {
        for (int i = 0; i <= radius; i++) {
            int j = radius - i;
            g.fill(cx + i, cy - j, cx + i + 1, cy - j + 1, col);
            g.fill(cx - i, cy - j, cx - i + 1, cy - j + 1, col);
            g.fill(cx + i, cy + j, cx + i + 1, cy + j + 1, col);
            g.fill(cx - i, cy + j, cx - i + 1, cy + j + 1, col);
        }
    }

    private static void drawSprite(GuiGraphicsExtractor g, String[] sprite, int cx, int cy, int px,
                                   int col1, int col2, int col3) {
        int sx = cx - (sprite[0].length() * px) / 2;
        int sy = cy - (sprite.length * px) / 2;
        for (int r = 0; r < sprite.length; r++) {
            String row = sprite[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                if (ch == '0') continue;
                int x = sx + c * px;
                int y = sy + r * px;
                int col = switch (ch) {
                    case '2' -> col2;
                    case '3' -> col3;
                    default -> col1;
                };
                g.fill(x + 1, y + 1, x + px + 1, y + px + 1, 0x55000000);
                g.fill(x, y, x + px, y + px, col);
            }
        }
    }

    private void renderEdgeBand(GuiGraphicsExtractor g, int dir, int bandW, int bandH, int totalMs,
                                boolean inCountdown, DuelController.BandState bands) {
        boolean feint = bands.isFeint[dir];
        float intensity = bands.intensity[dir];
        int main = inCountdown ? theme.primary : (feint ? (colorblind ? FEINT_CB_MAIN : FEINT_MAIN) : dirMain(dir));
        int hi = inCountdown ? theme.highlight : (feint ? (colorblind ? 0xFFFFFFFF : FEINT_ACCENT) : dirHi(dir));

        drawMiteredGradient(g, dir, bandW, bandH, main, 0.06f + intensity * (feint ? 0.50f : 0.56f));

        if (feint && intensity > 0.05f) {
            int hatchA = Math.clamp((int) (intensity * (colorblind ? 225 : 190)), 24, 235);
            drawFeintHatching(g, dir, bandW, bandH, (hatchA << 24) | ((colorblind ? 0xFFFFFF : FEINT_ACCENT) & 0x00FFFFFF));
            boolean blink = (totalMs / 85) % 2 == 0;
            int crossRgb = blink ? (colorblind ? 0xFFFFFF : FEINT_MAIN & 0x00FFFFFF)
                    : ((colorblind ? FEINT_CB_MAIN : FEINT_ACCENT) & 0x00FFFFFF);
            int crossA = Math.clamp((int) ((blink ? 0.95f : 0.55f) * intensity * 255.0f), 30, 255);
            drawFeintCross(g, dir, bandW, bandH, (crossA << 24) | crossRgb);
            drawDashedTrim(g, dir, (crossA << 24) | crossRgb);
        }

        if (!inCountdown && !feint && bands.sweepU[dir] >= 0.0f) {
            float u = bands.sweepU[dir];
            if (u < 0.99f) {
                int a = Math.clamp((int) ((0.22f + 0.68f * u) * 255.0f), 30, 230);
                int rgb = (u > 0.75f ? hi : main) & 0x00FFFFFF;
                drawSweepLine(g, dir, bandW, bandH, u, (a << 24) | rgb);
            }
            if (bands.inHitWindow[dir]) {
                int thick = bands.inPerfectWindow[dir] ? 4 : 3;
                int col = bands.inPerfectWindow[dir] ? 0xFFFFFFFF : (0xEE000000 | (hi & 0x00FFFFFF));
                drawSolidTrim(g, dir, 0, thick, col);
                if (bands.inPerfectWindow[dir]) {
                    drawSolidTrim(g, dir, 4, 2, 0xCC000000 | (main & 0x00FFFFFF));
                }
            } else if (intensity > 0.25f) {
                drawSolidTrim(g, dir, 0, 2, (Math.clamp((int) (intensity * 190.0f), 25, 200) << 24) | (hi & 0x00FFFFFF));
            }
        }
    }

    private void renderFeedbackOverlay(GuiGraphicsExtractor g, int dir, int bandW, int bandH, boolean isFeint, int visualMs) {
        DuelController.Feedback fb = controller.edgeFeedback[dir];
        int age = visualMs - controller.feedbackStartMs[dir];
        int dur = controller.feedbackDurationMs[dir];
        if (fb == DuelController.Feedback.NONE || age < 0 || age >= dur) return;

        int hi = isFeint ? (colorblind ? 0xFFFFFFFF : FEINT_ACCENT) : dirHi(dir);
        float p = (float) age / Math.max(1, dur);
        float decay = (1.0f - p) * (1.0f - p);
        switch (fb) {
            case PERFECT -> {
                drawMiteredGradient(g, dir, bandW, bandH, 0xFFFFFFFF, 0.62f * decay);
                drawMiteredGradient(g, dir, bandW, bandH, hi, 0.45f * decay);
                drawSolidTrim(g, dir, 0, 5, (Math.clamp((int) (decay * 255.0f), 0, 255) << 24) | 0xFFFFFF);
            }
            case GOOD -> {
                drawMiteredGradient(g, dir, bandW, bandH, hi, 0.44f * decay);
                drawSolidTrim(g, dir, 0, 3, (Math.clamp((int) (decay * 220.0f), 0, 220) << 24) | (hi & 0x00FFFFFF));
            }
            case MISS -> {
                drawMiteredGradient(g, dir, bandW, bandH, MISS_RED, 0.58f * decay);
                drawSolidTrim(g, dir, 0, 3, (Math.clamp((int) (decay * 210.0f), 0, 210) << 24) | (MISS_RED & 0x00FFFFFF));
            }
            case FEINT_BAITED -> {
                drawMiteredGradient(g, dir, bandW, bandH, BAITED_FLASH, 0.72f * decay);
                int a = Math.clamp((int) (decay * 255.0f), 0, 255);
                drawSolidTrim(g, dir, 0, 4, (a << 24) | (BAITED_FLASH & 0x00FFFFFF));
                drawFeintCross(g, dir, bandW, bandH, (a << 24) | 0xFFFFFF);
            }
            default -> {}
        }
    }

    private void renderSparks(GuiGraphicsExtractor g, int bandW, int bandH, int visualMs) {
        int themeSparkRgb = theme.sparkAccent & 0x00FFFFFF;
        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            int age = visualMs - controller.sparkStartMs[dir];
            if (age < 0 || age >= DuelController.PERFECT_SPARK_MS) continue;
            float p = (float) age / DuelController.PERFECT_SPARK_MS;
            int alpha = Math.clamp((int) ((1.0f - p) * (1.0f - p) * 255.0f), 0, 255);
            if (alpha <= 6) continue;
            float ease = 1.0f - (1.0f - p) * (1.0f - p);
            int mainRgb = dirMain(dir) & 0x00FFFFFF;
            int hiRgb = dirHi(dir) & 0x00FFFFFF;

            for (int i = 0; i < 14; i++) {
                int h = mixHash(controller.sparkSeed[dir] + i * 374761393);
                float along = (h & 0xFF) / 255.0f;
                float speed = 0.65f + (((h >>> 8) & 0xFF) / 255.0f) * 0.85f;
                float drift = ((((h >>> 16) & 0xFF) / 255.0f) - 0.5f) * 18.0f * p;
                int size = p < 0.45f ? 3 : (p < 0.78f ? 2 : 1);
                int rgb = i % 3 == 0 ? themeSparkRgb : (i % 2 == 0 ? hiRgb : mainRgb);
                int col = (alpha << 24) | rgb;
                int px, py;
                switch (dir) {
                    case RhythmPattern.DIR_LEFT -> {
                        px = 2 + Math.round(ease * bandW * 1.45f * speed);
                        py = Math.round(bandH * 0.5f + along * Math.max(10, this.height - bandH) + drift);
                    }
                    case RhythmPattern.DIR_RIGHT -> {
                        px = this.width - 2 - size - Math.round(ease * bandW * 1.45f * speed);
                        py = Math.round(bandH * 0.5f + along * Math.max(10, this.height - bandH) + drift);
                    }
                    case RhythmPattern.DIR_UP -> {
                        px = Math.round(bandW * 0.5f + along * Math.max(10, this.width - bandW) + drift);
                        py = 2 + Math.round(ease * bandH * 1.45f * speed);
                    }
                    default -> {
                        px = Math.round(bandW * 0.5f + along * Math.max(10, this.width - bandW) + drift);
                        py = this.height - 2 - size - Math.round(ease * bandH * 1.45f * speed);
                    }
                }
                g.fill(px, py, px + size, py + size, col);
            }
        }
    }

    private void renderLegacyRings(GuiGraphicsExtractor g, int cx, int cy, int totalMs, int visualMs, boolean inCountdown) {
        g.outline(cx - 28, cy - 28, 56, 56, (theme.primary & 0x00FFFFFF) | 0x33000000);
        for (int dir = 0; dir < RhythmPattern.DUEL_DIRS; dir++) {
            int tx = cx + DIR_DX[dir] * 54;
            int ty = cy + DIR_DY[dir] * 54;
            int col = dirMain(dir);
            HudDrawHelper.drawPanel(g, tx - 10, ty - 10, 20, 20, (col & 0x00FFFFFF) | 0x1E000000, (col & 0x00FFFFFF) | 0x88000000);
        }
        if (inCountdown) return;
        double goodWin = startPayload.goodWindowMs();
        List<RhythmPattern.DuelEvent> events = chart.events();
        for (int i = 0; i < events.size(); i++) {
            if (controller.resolved[i]) continue;
            RhythmPattern.DuelEvent ev = events.get(i);
            int start = controller.approachStartMs[i];
            if (visualMs < start || visualMs > ev.timeMs() + goodWin) continue;
            float u = Math.clamp((float) (visualMs - start) / Math.max(1, ev.timeMs() - start), 0.0f, 1.0f);
            int half = 10 + Math.round((1.0f - u) * 18.0f);
            int tx = cx + DIR_DX[ev.direction()] * 54;
            int ty = cy + DIR_DY[ev.direction()] * 54;
            int col = ev.feint() ? (((totalMs / 90) % 2 == 0) ? FEINT_MAIN : FEINT_ACCENT) : dirMain(ev.direction());
            g.outline(tx - half, ty - half, half * 2, half * 2, col);
        }
    }

    private void drawMiteredGradient(GuiGraphicsExtractor g, int dir, int bandW, int bandH, int rgbColor, float maxAlpha) {
        if (maxAlpha <= 0.005f) return;
        int rgb = rgbColor & 0x00FFFFFF;
        for (int s = 0; s < GRADIENT_STRIPS; s++) {
            float frac = (float) s / GRADIENT_STRIPS;
            int alpha = Math.clamp((int) Math.round(maxAlpha * (1.0f - frac) * (1.0f - frac) * 255.0f), 0, 240);
            if (alpha <= 2) continue;
            int col = (alpha << 24) | rgb;
            int xA = (s * bandW) / GRADIENT_STRIPS;
            int xB = ((s + 1) * bandW) / GRADIENT_STRIPS;
            int yA = (s * bandH) / GRADIENT_STRIPS;
            int yB = ((s + 1) * bandH) / GRADIENT_STRIPS;
            switch (dir) {
                case RhythmPattern.DIR_LEFT -> { if (xB > xA && this.height - yA > yA) g.fill(xA, yA, xB, this.height - yA, col); }
                case RhythmPattern.DIR_RIGHT -> { if (this.width - xA > this.width - xB && this.height - yA > yA) g.fill(this.width - xB, yA, this.width - xA, this.height - yA, col); }
                case RhythmPattern.DIR_UP -> { if (this.width - xB > xB && yB > yA) g.fill(xB, yA, this.width - xB, yB, col); }
                case RhythmPattern.DIR_DOWN -> { if (this.width - xB > xB && this.height - yA > this.height - yB) g.fill(xB, this.height - yB, this.width - xB, this.height - yA, col); }
                default -> {}
            }
        }
    }

    private void drawSolidTrim(GuiGraphicsExtractor g, int dir, int offset, int thick, int col) {
        switch (dir) {
            case RhythmPattern.DIR_LEFT -> g.fill(offset, offset, offset + thick, this.height - offset, col);
            case RhythmPattern.DIR_RIGHT -> g.fill(this.width - offset - thick, offset, this.width - offset, this.height - offset, col);
            case RhythmPattern.DIR_UP -> g.fill(offset, offset, this.width - offset, offset + thick, col);
            case RhythmPattern.DIR_DOWN -> g.fill(offset, this.height - offset - thick, this.width - offset, this.height - offset, col);
            default -> {}
        }
    }

    private void drawSweepLine(GuiGraphicsExtractor g, int dir, int bandW, int bandH, float u, int col) {
        float rem = 1.0f - Math.clamp(u, 0.0f, 1.0f);
        switch (dir) {
            case RhythmPattern.DIR_LEFT -> {
                int x = Math.round(rem * (bandW - 2));
                int iy = Math.round(rem * bandH);
                g.fill(x, iy, x + 2, this.height - iy, col);
            }
            case RhythmPattern.DIR_RIGHT -> {
                int x = this.width - 2 - Math.round(rem * (bandW - 2));
                int iy = Math.round(rem * bandH);
                g.fill(x, iy, x + 2, this.height - iy, col);
            }
            case RhythmPattern.DIR_UP -> {
                int y = Math.round(rem * (bandH - 2));
                int ix = Math.round(rem * bandW);
                g.fill(ix, y, this.width - ix, y + 2, col);
            }
            case RhythmPattern.DIR_DOWN -> {
                int y = this.height - 2 - Math.round(rem * (bandH - 2));
                int ix = Math.round(rem * bandW);
                g.fill(ix, y, this.width - ix, y + 2, col);
            }
            default -> {}
        }
    }

    private void drawDashedTrim(GuiGraphicsExtractor g, int dir, int col) {
        switch (dir) {
            case RhythmPattern.DIR_LEFT -> { for (int y = 4; y < this.height - 4; y += 18) g.fill(0, y, 3, Math.min(this.height - 4, y + 10), col); }
            case RhythmPattern.DIR_RIGHT -> { for (int y = 4; y < this.height - 4; y += 18) g.fill(this.width - 3, y, this.width, Math.min(this.height - 4, y + 10), col); }
            case RhythmPattern.DIR_UP -> { for (int x = 4; x < this.width - 4; x += 18) g.fill(x, 0, Math.min(this.width - 4, x + 10), 3, col); }
            case RhythmPattern.DIR_DOWN -> { for (int x = 4; x < this.width - 4; x += 18) g.fill(x, this.height - 3, Math.min(this.width - 4, x + 10), this.height, col); }
            default -> {}
        }
    }

    private void drawFeintHatching(GuiGraphicsExtractor g, int dir, int bandW, int bandH, int col) {
        int spacing = colorblind ? 12 : 16;
        int seg = colorblind ? 3 : 2;
        int depthW = Math.max(10, (bandW * 3) / 4);
        int depthH = Math.max(10, (bandH * 3) / 4);
        switch (dir) {
            case RhythmPattern.DIR_LEFT -> {
                for (int y = bandH / 2; y < this.height - bandH / 2; y += spacing)
                    for (int d = 0; d < depthW; d += 4) { int py = y + d / 2; if (py >= 2 && py < this.height - 2) g.fill(d, py, d + seg, py + seg, col); }
            }
            case RhythmPattern.DIR_RIGHT -> {
                for (int y = bandH / 2; y < this.height - bandH / 2; y += spacing)
                    for (int d = 0; d < depthW; d += 4) { int py = y + d / 2; if (py >= 2 && py < this.height - 2) g.fill(this.width - seg - d, py, this.width - d, py + seg, col); }
            }
            case RhythmPattern.DIR_UP -> {
                for (int x = bandW / 2; x < this.width - bandW / 2; x += spacing)
                    for (int d = 0; d < depthH; d += 4) { int px = x + d / 2; if (px >= 2 && px < this.width - 2) g.fill(px, d, px + seg, d + seg, col); }
            }
            case RhythmPattern.DIR_DOWN -> {
                for (int x = bandW / 2; x < this.width - bandW / 2; x += spacing)
                    for (int d = 0; d < depthH; d += 4) { int px = x + d / 2; if (px >= 2 && px < this.width - 2) g.fill(px, this.height - seg - d, px + seg, this.height - d, col); }
            }
            default -> {}
        }
    }

    private void drawFeintCross(GuiGraphicsExtractor g, int dir, int bandW, int bandH, int col) {
        int[] p = badgePos(dir, bandW, bandH);
        int cx = p[0] + ((dir == RhythmPattern.DIR_UP || dir == RhythmPattern.DIR_DOWN) ? 34 : 0);
        int cy = p[1] - ((dir == RhythmPattern.DIR_LEFT || dir == RhythmPattern.DIR_RIGHT) ? 20 : 0);
        for (int d = -6; d <= 6; d++) {
            g.fill(cx + d - 1, cy + d - 1, cx + d + 1, cy + d + 1, col);
            g.fill(cx + d - 1, cy - d - 1, cx + d + 1, cy - d + 1, col);
        }
    }

    private int[] badgePos(int dir, int bandW, int bandH) {
        return switch (dir) {
            case RhythmPattern.DIR_LEFT -> new int[]{Math.max(15, bandW / 2), this.height / 2};
            case RhythmPattern.DIR_RIGHT -> new int[]{this.width - Math.max(15, bandW / 2), this.height / 2};
            case RhythmPattern.DIR_UP -> new int[]{this.width / 2, Math.max(11, bandH / 2)};
            default -> new int[]{this.width / 2, this.height - Math.max(11, bandH / 2)};
        };
    }

    private static void drawStreakPips(GuiGraphicsExtractor g, int dir, int cx, int cy, int rem, int hiColor) {
        int count = Math.clamp(rem, 1, 4);
        int fill = 0xFF000000 | (hiColor & 0x00FFFFFF);
        if (dir == RhythmPattern.DIR_LEFT || dir == RhythmPattern.DIR_RIGHT) {
            for (int k = 0; k < count; k++) {
                int y = cy + 14 + k * 8;
                g.fill(cx - 3, y - 1, cx + 3, y + 6, 0xCC0A0D14);
                g.fill(cx - 2, y, cx + 3, y + 5, fill);
            }
        } else {
            int startX = cx - (count * 5 + (count - 1) * 3) / 2;
            int y = dir == RhythmPattern.DIR_UP ? cy + 11 : cy - 16;
            for (int k = 0; k < count; k++) {
                int x = startX + k * 8;
                g.fill(x - 1, y - 1, x + 6, y + 6, 0xCC0A0D14);
                g.fill(x, y, x + 5, y + 5, fill);
            }
        }
    }

    private static void drawColorblindIcon(GuiGraphicsExtractor g, int dir, int cx, int cy, int col) {
        switch (dir) {
            case RhythmPattern.DIR_LEFT -> { g.fill(cx, cy - 2, cx + 1, cy + 3, col); g.fill(cx - 1, cy - 1, cx + 2, cy + 2, col); g.fill(cx - 2, cy, cx + 3, cy + 1, col); }
            case RhythmPattern.DIR_UP -> { g.fill(cx, cy - 2, cx + 1, cy - 1, col); g.fill(cx - 1, cy - 1, cx + 2, cy, col); g.fill(cx - 2, cy, cx + 3, cy + 2, col); }
            case RhythmPattern.DIR_DOWN -> { g.fill(cx - 2, cy - 2, cx + 3, cy, col); g.fill(cx - 2, cy + 1, cx + 3, cy + 3, col); }
            case RhythmPattern.DIR_RIGHT -> g.outline(cx - 2, cy - 2, 5, 5, col);
            default -> {}
        }
    }

    private static void drawFish(GuiGraphicsExtractor g, int cx, int cy, boolean pulse, int accent) {
        int sx = cx - FISH_SILHOUETTE[0].length();
        int sy = cy - FISH_SILHOUETTE.length - (pulse ? 1 : 0);
        int body = (accent & 0x00FFFFFF) | (pulse ? 0xD8000000 : 0xB8000000);
        for (int r = 0; r < FISH_SILHOUETTE.length; r++) {
            String row = FISH_SILHOUETTE[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                if (ch == '0') continue;
                int x = sx + c * 2;
                int y = sy + r * 2;
                g.fill(x + 1, y + 1, x + 3, y + 3, 0x55000000);
                g.fill(x, y, x + 2, y + 2, ch == '2' ? 0xDD0A0C12 : body);
            }
        }
    }

    private static int mixHash(int x) {
        x ^= (x >>> 16);
        x *= 0x7FEB352D;
        x ^= (x >>> 15);
        x *= 0x846CA68B;
        return x ^ (x >>> 16);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (phase == Phase.PLAYING) {
            int dir = RhythmKeyBindings.resolveDuelDirection(event);
            if (dir >= 0) {
                if (!dirKeyDown[dir]) {
                    dirKeyDown[dir] = true;
                    controller.pressDirection(dir);
                }
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int dir = RhythmKeyBindings.resolveDuelDirection(event);
        if (dir >= 0 && dir < dirKeyDown.length) {
            dirKeyDown[dir] = false;
            return true;
        }
        return super.keyReleased(event);
    }
}
