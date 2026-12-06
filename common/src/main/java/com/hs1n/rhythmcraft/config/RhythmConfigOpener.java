package com.hs1n.rhythmcraft.config;

import com.hs1n.heynightlib.util.ModCompat;
import com.hs1n.rhythmcraft.compat.RhythmClientCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RhythmConfigOpener {
    public static final String YACL_MOD_ID = "yet_another_config_lib_v3";

    private RhythmConfigOpener() {}

    public static boolean isYaclLoaded() {
        return ModCompat.isModLoaded(YACL_MOD_ID);
    }

    public static Screen createOrNotify(Screen parent) {
        if (isYaclLoaded()) {
            return YaclConfigScreen.create(parent);
        }
        Minecraft mc = Minecraft.getInstance();
        Component msg = missingYaclMessage();
        if (mc != null && mc.player != null) {
            RhythmClientCompat.sendChatMessage(mc, msg);
            return parent;
        }
        return new AlertScreen(
                () -> RhythmClientCompat.setScreen(mc, parent),
                Component.translatable("rhythmcraft.config.title"),
                msg
        );
    }

    public static void openFromKeybind(Minecraft mc) {
        if (mc == null) return;
        if (isYaclLoaded()) {
            RhythmClientCompat.setScreen(mc, YaclConfigScreen.create(null));
            return;
        }
        if (mc.player != null) {
            RhythmClientCompat.sendChatMessage(mc, missingYaclMessage());
        }
    }

    private static Component missingYaclMessage() {
        return Component.translatable("rhythmcraft.config.yacl_missing").withStyle(ChatFormatting.YELLOW);
    }
}
