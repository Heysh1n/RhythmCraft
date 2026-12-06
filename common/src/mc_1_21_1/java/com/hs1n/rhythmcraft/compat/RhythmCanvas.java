package com.hs1n.rhythmcraft.compat;

import com.hs1n.heynightlib.client.HudDrawHelper;
import com.hs1n.rhythmcraft.Rhythmcraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RhythmCanvas {
    private static final Map<String, ResourceLocation> TEX_CACHE = new ConcurrentHashMap<>();

    private final GuiGraphics delegate;

    public RhythmCanvas(GuiGraphics delegate) {
        this.delegate = delegate;
    }

    private static ResourceLocation resolveTexture(String path) {
        return TEX_CACHE.computeIfAbsent(path, p -> ResourceLocation.fromNamespaceAndPath(Rhythmcraft.MOD_ID, p));
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        delegate.fill(x1, y1, x2, y2, color);
    }

    public void outline(int x, int y, int width, int height, int color) {
        delegate.renderOutline(x, y, width, height, color);
    }

    public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
        delegate.drawString(font, text, x, y, color, shadow);
    }

    public void text(Font font, String text, int x, int y, int color, boolean shadow) {
        delegate.drawString(font, text, x, y, color, shadow);
    }

    public void centeredText(Font font, Component text, int centerX, int y, int color) {
        delegate.drawCenteredString(font, text, centerX, y, color);
    }

    public void centeredText(Font font, String text, int centerX, int y, int color) {
        delegate.drawCenteredString(font, text, centerX, y, color);
    }

    public void textWithWordWrap(Font font, Component text, int x, int y, int width, int color) {
        delegate.drawWordWrap(font, text, x, y, width, color);
    }

    public void nextStratum() {
        // 1.21.1 renders immediately in draw order; no stratum flush needed.
    }

    public void drawPanel(int x, int y, int width, int height, int backgroundColor, int borderColor) {
        HudDrawHelper.drawPanel(delegate, x, y, width, height, backgroundColor, borderColor);
    }

    public void drawProgressBar(int x, int y, int width, int height, float progress, int backgroundColor, int fillColor) {
        HudDrawHelper.drawProgressBar(delegate, x, y, width, height, progress, backgroundColor, fillColor);
    }

    public void drawProgressBar(int x, int y, int width, int height, float progress, int backgroundColor, int fillColor, int borderColor) {
        HudDrawHelper.drawProgressBar(delegate, x, y, width, height, progress, backgroundColor, fillColor, borderColor);
    }

    public void fillCircle(int cx, int cy, int radius, int color) {
        HudDrawHelper.fillCircle(delegate, cx, cy, radius, color);
    }

    public void drawCircleOutline(int cx, int cy, int radius, int thickness, int color) {
        HudDrawHelper.drawCircleOutline(delegate, cx, cy, radius, thickness, color);
    }

    public void drawTexture(String path, int x, int y, int width, int height) {
        HudDrawHelper.drawTexture(delegate, resolveTexture(path), x, y, width, height);
    }

    public void drawTextureTinted(String path, int x, int y, float u, float v, int width, int height, int texWidth, int texHeight, int argbColor) {
        HudDrawHelper.drawTextureTinted(delegate, resolveTexture(path), x, y, u, v, width, height, texWidth, texHeight, argbColor);
    }
}
