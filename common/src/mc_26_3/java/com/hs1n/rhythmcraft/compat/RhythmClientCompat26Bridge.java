package com.hs1n.rhythmcraft.compat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.lwjgl.sdl.SDLMouse;

final class RhythmClientCompat26Bridge {
    private RhythmClientCompat26Bridge() {}

    static <T extends CustomPacketPayload> void registerS2C(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkManager.NetworkReceiver<T> receiver
    ) {
        NetworkManager.registerS2C(type, codec, receiver);
    }

    static Screen getScreen(Minecraft mc) {
        return mc != null ? mc.gui.screen() : null;
    }

    static void setScreen(Minecraft mc, Screen screen) {
        if (mc != null) {
            mc.gui.setScreen(screen);
        }
    }

    static int scanCode(KeyEvent event) {
        return event.keycode();
    }

    static String keyDisplayName(int keyCode) {
        return InputConstants.Type.KEYBOARD.getOrCreate(keyCode).getDisplayName().getString().toUpperCase();
    }

    static boolean centerCursor(Minecraft mc) {
        if (mc == null || !mc.isWindowActive() || mc.getWindow() == null) return false;
        long handle = mc.getWindow().handle();
        int w = mc.getWindow().getScreenWidth();
        int h = mc.getWindow().getScreenHeight();
        if (handle != 0L && w > 6 && h > 6) {
            SDLMouse.SDL_WarpMouseInWindow(handle, w / 2.0f, h / 2.0f);
            return true;
        }
        return false;
    }

    static void clampCursor(Minecraft mc) {
        if (mc == null || !mc.isWindowActive() || mc.isPaused() || mc.getWindow() == null || mc.mouseHandler == null) return;
        long handle = mc.getWindow().handle();
        int w = mc.getWindow().getScreenWidth();
        int h = mc.getWindow().getScreenHeight();
        if (handle == 0L || w <= 6 || h <= 6) return;
        double curX = mc.mouseHandler.xpos();
        double curY = mc.mouseHandler.ypos();
        double cx = Math.clamp(curX, 2.0, w - 3.0);
        double cy = Math.clamp(curY, 2.0, h - 3.0);
        if (cx != curX || cy != curY) {
            SDLMouse.SDL_WarpMouseInWindow(handle, (float) cx, (float) cy);
        }
    }
}
