package com.hs1n.rhythmcraft.core;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.feature.fishing.FishingCatchPreview;
import com.hs1n.rhythmcraft.network.RhythmNetworking;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public abstract class RhythmScreenBase extends Screen {
    protected enum Phase { PLAYING, AWAITING_RESULT, SHOWING_RESULT }

    protected static final long RESULT_AUTO_CLOSE_MS = 3500L;

    protected static final Identifier TEX_PERFECT_NOTE_GOLD =
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/particle/perfect_note_gold.png");
    protected static final Identifier TEX_PERFECT_NOTE_CHORD =
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/particle/perfect_note_chord.png");
    protected static final Identifier TEX_PERFECT_NOTE_SPARK =
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/particle/perfect_note_spark.png");

    private static final int MAX_PERFECT_PARTICLES = 48;
    private static final long PERFECT_PARTICLE_LIFE_MS = 720L;

    private record PerfectHudParticle(
            float startX, float startY, float vx, float vy,
            Identifier texture, int tintRgb, int size, long bornMs, long lifeMs
    ) {}

    private static final String[][] DIGITS = {
            {"01110", "10001", "10011", "10101", "11001", "10001", "01110"},
            {"00100", "01100", "00100", "00100", "00100", "00100", "01110"},
            {"01110", "10001", "00001", "00110", "01000", "10000", "11111"},
            {"01110", "10001", "00001", "00110", "00001", "10001", "01110"},
            {"00010", "00110", "01010", "10010", "11111", "00010", "00010"},
            {"11111", "10000", "11110", "00001", "00001", "10001", "01110"},
            {"01110", "10000", "11110", "10001", "10001", "10001", "01110"},
            {"11111", "00001", "00010", "00100", "01000", "01000", "01000"},
            {"01110", "10001", "10001", "01110", "10001", "10001", "01110"},
            {"01110", "10001", "10001", "01111", "00001", "00001", "01110"}
    };

    protected final RhythmPayloads.StartSessionPayload startPayload;
    protected final RhythmFeatureType feature;
    protected final String subtitleKey;
    protected final int accentColor;
    protected final int countdownMs;
    protected final FishingCatchPreview catchPreview;

    private final List<PerfectHudParticle> perfectParticles = new ArrayList<>();
    private int particleSeed;

    protected Phase phase = Phase.PLAYING;
    private boolean abortSent;
    private boolean serverAborted;
    private long waitingSinceMs;
    private long resultShownAtMs;
    protected RhythmPayloads.SessionResultPayload serverResult;
    private Button closeButton;

    protected RhythmScreenBase(Component title, RhythmPayloads.StartSessionPayload payload) {
        super(title);
        this.startPayload = payload;
        this.feature = RhythmFeatureType.fromOrdinal(payload.featureOrdinal());
        this.subtitleKey = (payload.subtitleKey() != null && !payload.subtitleKey().isEmpty())
                ? payload.subtitleKey() : this.feature.translationKey();
        this.accentColor = payload.accentColor() != 0 ? payload.accentColor() : this.feature.accentColor();
        this.countdownMs = Math.max(0, payload.countdownMs());
        this.catchPreview = FishingCatchPreview.fromId(payload.catchPreviewId());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return phase == Phase.SHOWING_RESULT;
    }

    @Override
    public void onClose() {
        if (phase != Phase.SHOWING_RESULT && !serverAborted) {
            return;
        }
        super.onClose();
    }

    @Override
    public void removed() {
        RhythmClient.clearActiveScreen(this);
        sendAbortIfNeeded();
        super.removed();
    }

    private void sendAbortIfNeeded() {
        if (phase == Phase.PLAYING && !abortSent && !serverAborted) {
            abortSent = true;
            RhythmNetworking.sendAbort(startPayload.sessionId(), startPayload.featureOrdinal());
        }
    }

    public void handleServerAbort(long sessionId) {
        if (sessionId != startPayload.sessionId()) return;
        serverAborted = true;
        abortSent = true;
        super.onClose();
    }

    public void applyServerResult(RhythmPayloads.SessionResultPayload result) {
        if (result == null || result.sessionId() != startPayload.sessionId()) return;
        this.serverResult = result;
        this.phase = Phase.SHOWING_RESULT;
        this.resultShownAtMs = System.currentTimeMillis();
        RhythmSoundPlayer.playOutcome(HitRating.Outcome.fromOrdinal(result.outcomeOrdinal()), startPayload.timbreName());
        addCloseButton();
    }

    protected void finishSession(int patternElapsedMs, List<HitRating.NoteInput> inputs) {
        this.phase = Phase.AWAITING_RESULT;
        this.waitingSinceMs = System.currentTimeMillis();
        RhythmNetworking.sendFinish(startPayload.sessionId(), startPayload.featureOrdinal(), patternElapsedMs, inputs);
    }

    private void addCloseButton() {
        if (closeButton != null) return;
        int cardW = 268;
        int cardH = 172;
        int cardX = (this.width - cardW) / 2;
        int cardY = (this.height - cardH) / 2;
        closeButton = addRenderableWidget(
                Button.builder(Component.translatable("rhythmcraft.fishing.result.close"), b -> super.onClose())
                        .bounds(cardX + (cardW - 110) / 2, cardY + cardH - 26, 110, 20)
                        .build()
        );
    }

    @Override
    protected void init() {
        super.init();
        if (phase == Phase.SHOWING_RESULT) {
            closeButton = null;
            addCloseButton();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (phase == Phase.PLAYING) {
            stepPlayback();
        } else if (phase == Phase.AWAITING_RESULT && System.currentTimeMillis() - waitingSinceMs > 6000L) {
            serverAborted = true;
            super.onClose();
        } else if (phase == Phase.SHOWING_RESULT && System.currentTimeMillis() - resultShownAtMs > RESULT_AUTO_CLOSE_MS) {
            super.onClose();
        }
    }

    protected abstract void stepPlayback();

    protected abstract void renderGameplay(GuiGraphicsExtractor g, int mouseX, int mouseY);

    protected void renderResultBackdrop(GuiGraphicsExtractor g) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (phase == Phase.PLAYING) {
            stepPlayback();
        }
        if (phase == Phase.SHOWING_RESULT && serverResult != null) {
            renderResultBackdrop(g);
            renderResultCard(g, serverResult);
        } else {
            renderGameplay(g, mouseX, mouseY);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (phase == Phase.SHOWING_RESULT) {
                super.onClose();
            }
            return true;
        }
        if (phase == Phase.SHOWING_RESULT
                && (event.key() == InputConstants.KEY_SPACE || event.key() == InputConstants.KEY_RETURN)) {
            super.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    protected void renderResultCard(GuiGraphicsExtractor g, RhythmPayloads.SessionResultPayload r) {
        int cardW = 268;
        int cardH = 172;
        int cardX = (this.width - cardW) / 2;
        int cardY = (this.height - cardH) / 2;

        HitRating.Outcome outcome = HitRating.Outcome.fromOrdinal(r.outcomeOrdinal());
        int accent = outcome.accentColor();

        HudDrawHelper.drawPanel(g, cardX, cardY, cardW, cardH, 0xE6101218, accent);
        g.fill(cardX + 12, cardY + 28, cardX + cardW - 12, cardY + 29, 0xFF343846);
        g.nextStratum();

        g.centeredText(this.font, Component.translatable(resultTitleKey(outcome)).withStyle(ChatFormatting.BOLD),
                this.width / 2, cardY + 12, accent);

        int pct = (int) Math.round(r.accuracy() * 100.0);
        g.centeredText(this.font,
                Component.translatable("rhythmcraft.fishing.result.counts", r.perfectCount(), r.goodCount(), r.missCount()),
                this.width / 2, cardY + 36, 0xFFDDDDDD);
        g.centeredText(this.font,
                Component.translatable("rhythmcraft.fishing.result.combo_acc", r.maxCombo(), String.format("%.2f", r.rewardMultiplier()), pct),
                this.width / 2, cardY + 52, 0xFF55E2E9);

        if (r.xpGained() > 0 || r.xpLost() > 0) {
            String xpLine = "+" + r.xpGained() + " XP" + (r.xpLost() > 0 ? "  |  -" + r.xpLost() + " XP" : "");
            g.centeredText(this.font, Component.literal(xpLine), this.width / 2, cardY + 70,
                    r.xpGained() >= r.xpLost() ? 0xFF4ADE4A : 0xFFFF6666);
        }

        if (r.summaryText() != null && !r.summaryText().isEmpty()) {
            Component summaryComp;
            if (feature == RhythmFeatureType.FISHING) {
                summaryComp = Component.translatable(
                        r.bonusTriggered() ? "rhythmcraft.fishing.result.caught_upgraded" : "rhythmcraft.fishing.result.caught",
                        r.summaryText());
            } else {
                summaryComp = Component.literal(r.summaryText());
            }
            g.textWithWordWrap(this.font, summaryComp, cardX + 14, cardY + 88, cardW - 28,
                    r.bonusTriggered() ? 0xFFFFE57F : 0xFFCFD6E6);
        } else if (feature == RhythmFeatureType.FISHING) {
            g.centeredText(this.font, Component.translatable("rhythmcraft.fishing.result.escaped"),
                    this.width / 2, cardY + 92, 0xFFFF7777);
        }
    }

    private String resultTitleKey(HitRating.Outcome outcome) {
        if (feature == RhythmFeatureType.FISHING) {
            return outcome.titleKey();
        }
        return switch (outcome) {
            case FULL_PERFECT -> "rhythmcraft.result.full_perfect";
            case PERFECT -> "rhythmcraft.result.perfect";
            case SUCCESS -> "rhythmcraft.result.success";
            case FAIL -> "rhythmcraft.result.fail";
            case FULL_FAIL -> "rhythmcraft.result.full_fail";
        };
    }

    protected void spawnPerfectMultiNoteBurst(int x, int y, int perfectStreak) {
        if (perfectStreak < RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) return;
        long now = System.currentTimeMillis();
        int seq = ++particleSeed;
        float jitter = ((seq % 5) - 2) * 3.0f;

        addPerfectParticle(new PerfectHudParticle(
                x, y - 4, jitter, -44.0f,
                TEX_PERFECT_NOTE_CHORD, 0xFFFFFF, 14, now, PERFECT_PARTICLE_LIFE_MS
        ));
        addPerfectParticle(new PerfectHudParticle(
                x - 6, y, -24.0f + jitter * 0.4f, -34.0f,
                TEX_PERFECT_NOTE_GOLD, 0xFFE870, 12, now, PERFECT_PARTICLE_LIFE_MS - 60L
        ));
        addPerfectParticle(new PerfectHudParticle(
                x + 6, y, 24.0f + jitter * 0.4f, -34.0f,
                TEX_PERFECT_NOTE_GOLD, 0xFFF2A6, 12, now, PERFECT_PARTICLE_LIFE_MS - 60L
        ));

        int sparkCount = perfectStreak >= 6 ? 4 : 2;
        for (int i = 0; i < sparkCount; i++) {
            double angle = -Math.PI * 0.15 - (Math.PI * 0.70) * ((i + 0.5) / sparkCount);
            float speed = 30.0f + (i % 2) * 14.0f;
            int tint = (i % 2 == 0) ? 0xFFF59D : 0x55E2E9;
            addPerfectParticle(new PerfectHudParticle(
                    x, y,
                    (float) (Math.cos(angle) * speed),
                    (float) (Math.sin(angle) * speed),
                    TEX_PERFECT_NOTE_SPARK, tint, 10, now, PERFECT_PARTICLE_LIFE_MS - 140L
            ));
        }
    }

    private void addPerfectParticle(PerfectHudParticle particle) {
        if (perfectParticles.size() >= MAX_PERFECT_PARTICLES) {
            perfectParticles.removeFirst();
        }
        perfectParticles.add(particle);
    }

    protected void renderPerfectMultiNoteParticles(GuiGraphicsExtractor g) {
        if (perfectParticles.isEmpty()) return;
        long now = System.currentTimeMillis();
        perfectParticles.removeIf(p -> now - p.bornMs() >= p.lifeMs());
        for (PerfectHudParticle p : perfectParticles) {
            float t = Math.clamp((float) (now - p.bornMs()) / Math.max(1L, p.lifeMs()), 0.0f, 1.0f);
            float easeOut = 1.0f - (1.0f - t) * (1.0f - t);
            int drawX = Math.round(p.startX() + p.vx() * easeOut) - p.size() / 2;
            int drawY = Math.round(p.startY() + p.vy() * easeOut + 14.0f * t * t) - p.size() / 2;
            float alpha = t < 0.18f ? (t / 0.18f) : (1.0f - (t - 0.18f) / 0.82f);
            int argb = HudDrawHelper.withAlpha(0xFF000000 | (p.tintRgb() & 0x00FFFFFF), Math.clamp(alpha, 0.0f, 1.0f));
            HudDrawHelper.drawTextureTinted(g, p.texture(), drawX, drawY, 0.0f, 0.0f, p.size(), p.size(), p.size(), p.size(), argb);
        }
    }

    protected void renderPerfectChordBadge(GuiGraphicsExtractor g, int centerX, int topY, int perfectStreak) {
        if (perfectStreak < RhythmSoundPlayer.PERFECT_CHORD_MIN_STREAK) return;
        Component label = Component.translatable("rhythmcraft.hud.perfect_chord", perfectStreak).withStyle(ChatFormatting.BOLD);
        int pillW = Math.max(66, 22 + this.font.width(label));
        int pillH = 16;
        int x = Math.clamp(centerX - pillW / 2, 4, Math.max(4, this.width - pillW - 4));
        int y = Math.clamp(topY, 4, Math.max(4, this.height - pillH - 4));
        int border = perfectStreak >= 6 ? 0xFF55E2E9 : 0xFFFFD700;

        HudDrawHelper.drawPanel(g, x, y, pillW, pillH, 0xCC12141E, border);
        HudDrawHelper.drawTexture(g, TEX_PERFECT_NOTE_CHORD, x + 3, y + 2, 12, 12);
        g.nextStratum();
        g.text(this.font, label, x + 18, y + 4, 0xFFFFE57F, true);
    }

    protected int fishingCatchPreviewWidth() {
        if (feature != RhythmFeatureType.FISHING || !catchPreview.hasPreview()) return 0;
        Component label = Component.translatable(catchPreview.translationKey()).withStyle(ChatFormatting.BOLD);
        return Math.max(76, 30 + this.font.width(label));
    }

    protected void renderFishingCatchPreview(GuiGraphicsExtractor g, int leftX, int topY) {
        if (feature != RhythmFeatureType.FISHING || !catchPreview.hasPreview()) return;
        Component label = Component.translatable(catchPreview.translationKey()).withStyle(ChatFormatting.BOLD);
        int pillW = Math.max(76, 30 + this.font.width(label));
        int pillH = 22;
        int x = Math.clamp(leftX, 4, Math.max(4, this.width - pillW - 4));
        int y = Math.clamp(topY, 4, Math.max(4, this.height - pillH - 4));
        int border = (catchPreview.accentColor() & 0x00FFFFFF) | 0xDD000000;

        HudDrawHelper.drawPanel(g, x, y, pillW, pillH, 0xCC0D1018, border);
        HudDrawHelper.drawTexture(g, catchPreview.textureId(), x + 4, y + 3, 16, 16);
        g.nextStratum();
        g.text(this.font, label, x + 24, y + 7, catchPreview.accentColor(), true);
    }

    protected void renderFishingCatchPreviewCentered(GuiGraphicsExtractor g, int centerX, int topY) {
        int pillW = fishingCatchPreviewWidth();
        if (pillW <= 0) return;
        renderFishingCatchPreview(g, centerX - pillW / 2, topY);
    }

    protected static void drawBigNumber(GuiGraphicsExtractor g, int number, int centerX, int topY, int color) {
        String s = String.valueOf(Math.max(0, number));
        int scale = 5;
        int charW = 5 * scale;
        int gap = 4;
        int startX = centerX - (s.length() * charW + (s.length() - 1) * gap) / 2;

        for (int i = 0; i < s.length(); i++) {
            int d = s.charAt(i) - '0';
            if (d < 0 || d > 9) continue;
            int dx = startX + i * (charW + gap);
            String[] rows = DIGITS[d];
            for (int r = 0; r < rows.length; r++) {
                for (int c = 0; c < rows[r].length(); c++) {
                    if (rows[r].charAt(c) == '1') {
                        int px = dx + c * scale;
                        int py = topY + r * scale;
                        g.fill(px + 1, py + 1, px + scale + 1, py + scale + 1, 0xAA000000);
                        g.fill(px, py, px + scale, py + scale, color);
                    }
                }
            }
        }
    }
}
