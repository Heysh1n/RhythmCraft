package com.hs1n.rhythmcraft.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderRhythm(new RhythmCanvas(g), mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (onRhythmKeyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public final boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (onRhythmKeyReleased(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (onRhythmMouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
