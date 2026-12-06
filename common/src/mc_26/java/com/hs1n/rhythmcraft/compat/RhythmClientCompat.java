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

public final class RhythmClientCompat {
    private static KeyMapping.Category rhythmCategory;

    private RhythmClientCompat() {}

    public static <T extends CustomPacketPayload> void registerS2C(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkManager.NetworkReceiver<T> receiver
    ) {
        RhythmClientCompat26Bridge.registerS2C(type, codec, receiver);
    }

    public static Screen getScreen(Minecraft mc) {
        return RhythmClientCompat26Bridge.getScreen(mc);
    }

    public static void setScreen(Minecraft mc, Screen screen) {
        RhythmClientCompat26Bridge.setScreen(mc, screen);
    }

    public static void sendChatMessage(Minecraft mc, Component message) {
        if (mc != null && mc.player != null && message != null) {
            mc.player.sendSystemMessage(message);
        }
    }

    public static boolean centerCursor(Minecraft mc) {
        return RhythmClientCompat26Bridge.centerCursor(mc);
    }

    public static void clampCursor(Minecraft mc) {
        RhythmClientCompat26Bridge.clampCursor(mc);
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
        return RhythmClientCompat26Bridge.keyDisplayName(keyCode);
    }
}
