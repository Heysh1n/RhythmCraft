package com.hs1n.rhythmcraft.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public abstract class RhythmScreenAdapter extends Screen {
    protected RhythmScreenAdapter(Component title) {
        super(title);
    }

    protected abstract void renderRhythm(RhythmCanvas canvas, int mouseX, int mouseY, float partialTick);

    protected boolean onRhythmKeyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    protected boolean onRhythmKeyReleased(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    protected boolean onRhythmMouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        renderRhythm(new RhythmCanvas(g), mouseX, mouseY, partialTick);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        if (onRhythmKeyPressed(event.key(), RhythmClientCompat26Bridge.scanCode(event), event.modifiers())) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public final boolean keyReleased(KeyEvent event) {
        if (onRhythmKeyReleased(event.key(), RhythmClientCompat26Bridge.scanCode(event), event.modifiers())) {
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (onRhythmMouseClicked(event.x(), event.y(), event.button())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
