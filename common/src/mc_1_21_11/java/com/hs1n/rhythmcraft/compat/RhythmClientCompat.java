package com.hs1n.rhythmcraft.compat;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class RhythmClientCompat {
    private static KeyMapping.Category rhythmCategory;

    private RhythmClientCompat() {}

    public static <T extends CustomPacketPayload> void registerS2C(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkManager.NetworkReceiver<T> receiver
    ) {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, type, codec, receiver);
    }

    public static Screen getScreen(Minecraft mc) {
        return mc != null ? mc.screen : null;
    }

    public static void setScreen(Minecraft mc, Screen screen) {
        if (mc != null) {
            mc.setScreen(screen);
        }
    }

    public static void sendChatMessage(Minecraft mc, Component message) {
        if (mc != null && mc.player != null && message != null) {
            mc.player.displayClientMessage(message, false);
        }
    }

    public static boolean centerCursor(Minecraft mc) {
        if (mc == null || !mc.isWindowActive() || mc.getWindow() == null) return false;
        long handle = mc.getWindow().handle();
        if (handle == 0L) return false;
        int[] w = new int[1];
        int[] h = new int[1];
        GLFW.glfwGetWindowSize(handle, w, h);
        if (w[0] > 6 && h[0] > 6) {
            GLFW.glfwSetCursorPos(handle, w[0] / 2.0, h[0] / 2.0);
            return true;
        }
        return false;
    }

    public static void clampCursor(Minecraft mc) {
        if (mc == null || !mc.isWindowActive() || mc.isPaused() || mc.getWindow() == null) return;
        long handle = mc.getWindow().handle();
        if (handle == 0L) return;
        int[] w = new int[1];
        int[] h = new int[1];
        GLFW.glfwGetWindowSize(handle, w, h);
        if (w[0] <= 6 || h[0] <= 6) return;
        double[] curX = new double[1];
        double[] curY = new double[1];
        GLFW.glfwGetCursorPos(handle, curX, curY);
        double cx = Math.clamp(curX[0], 2.0, w[0] - 3.0);
        double cy = Math.clamp(curY[0], 2.0, h[0] - 3.0);
        if (cx != curX[0] || cy != curY[0]) {
            GLFW.glfwSetCursorPos(handle, cx, cy);
        }
    }

    public static KeyMapping createKeyMapping(String translationKey, int keyCode) {
        if (rhythmCategory == null) {
            rhythmCategory = KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "rhythm"));
        }
        return new KeyMapping(translationKey, keyCode, rhythmCategory);
    }

    public static boolean keyMatches(KeyMapping mapping, int keyCode, int scanCode, int modifiers) {
        return mapping != null && mapping.matches(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public static InputConstants.Key getInputKey(int keyCode, int scanCode, int modifiers) {
        return InputConstants.getKey(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public static String keyDisplayName(int keyCode) {
        return InputConstants.Type.KEYSYM.getOrCreate(keyCode).getDisplayName().getString().toUpperCase();
    }
}
