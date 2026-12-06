package com.hs1n.rhythmcraft.core;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.compat.RhythmClientCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;

public final class RhythmKeyBindings {
    private static final String[] DUEL_DIR_IDS = {"left", "up", "down", "right"};
    private static final String[] DUEL_ARROWS = {"←", "↑", "↓", "→"};

    private static KeyMapping[] laneKeys;
    private static KeyMapping[] duelKeys;
    private static KeyMapping openConfigKey;
    private static boolean registered;

    private RhythmKeyBindings() {}

    public static void register() {
        if (registered) return;
        registered = true;

        int[] pianoDefaults = {InputConstants.KEY_D, InputConstants.KEY_F, InputConstants.KEY_J, InputConstants.KEY_K};
        laneKeys = new KeyMapping[pianoDefaults.length];
        for (int i = 0; i < pianoDefaults.length; i++) {
            laneKeys[i] = RhythmClientCompat.createKeyMapping("key." + Rhythmcraft.MOD_ID + ".lane_" + (i + 1), pianoDefaults[i]);
            KeyMappingRegistry.register(laneKeys[i]);
        }

        int[] duelDefaults = {InputConstants.KEY_LEFT, InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_RIGHT};
        duelKeys = new KeyMapping[duelDefaults.length];
        for (int i = 0; i < duelDefaults.length; i++) {
            duelKeys[i] = RhythmClientCompat.createKeyMapping("key." + Rhythmcraft.MOD_ID + ".duel_" + DUEL_DIR_IDS[i], duelDefaults[i]);
            KeyMappingRegistry.register(duelKeys[i]);
        }

        openConfigKey = RhythmClientCompat.createKeyMapping("key." + Rhythmcraft.MOD_ID + ".open_config", InputConstants.KEY_O);
        KeyMappingRegistry.register(openConfigKey);
    }

    public static boolean consumeOpenConfig() {
        return openConfigKey != null && openConfigKey.consumeClick();
    }

    public static InputConstants.Key parseKey(String name, String fallback) {
        for (String candidate : new String[]{name, fallback}) {
            if (candidate == null || candidate.isBlank()) continue;
            String norm = candidate.trim().toLowerCase();
            if (!norm.startsWith("key.keyboard.") && !norm.startsWith("key.mouse.")) {
                norm = "key.keyboard." + norm;
            }
            try {
                InputConstants.Key key = InputConstants.getKey(norm);
                if (key != InputConstants.UNKNOWN) return key;
            } catch (IllegalArgumentException ignored) {
            }
        }
        return InputConstants.UNKNOWN;
    }

    public static int resolveLane(int keyCode, int scanCode, int modifiers, int laneCount) {
        if (laneKeys != null) {
            int check = Math.min(laneCount, laneKeys.length);
            for (int i = 0; i < check; i++) {
                if (laneKeys[i] != null && RhythmClientCompat.keyMatches(laneKeys[i], keyCode, scanCode, modifiers)) return i;
            }
        }
        RhythmCraftConfig.FishingConfig cfg = RhythmCraftConfig.get().fishing;
        int start = laneKeys != null ? laneKeys.length : 0;
        for (int i = start; i < laneCount; i++) {
            if (cfg.laneKeyCode(i) == keyCode) return i;
        }
        return -1;
    }

    public static int resolveDuelDirection(int keyCode, int scanCode, int modifiers) {
        if (duelKeys != null) {
            for (int i = 0; i < RhythmPattern.DUEL_DIRS; i++) {
                if (duelKeys[i] != null && !duelKeys[i].isUnbound()
                        && RhythmClientCompat.keyMatches(duelKeys[i], keyCode, scanCode, modifiers)) {
                    return i;
                }
            }
        }
        InputConstants.Key pressed = RhythmClientCompat.getInputKey(keyCode, scanCode, modifiers);
        RhythmCraftConfig.DuelSettings duel = RhythmCraftConfig.get().fishing.duel;
        for (int i = 0; i < RhythmPattern.DUEL_DIRS; i++) {
            if (duelKeys != null && duelKeys[i] != null && !duelKeys[i].isUnbound() && !duelKeys[i].isDefault()) {
                continue;
            }
            InputConstants.Key cfgKey = parseKey(duel.keyName(i), null);
            if (cfgKey != InputConstants.UNKNOWN && cfgKey.equals(pressed)) return i;
        }
        return -1;
    }

    public static String laneLabel(int lane) {
        if (laneKeys != null && lane >= 0 && lane < laneKeys.length && laneKeys[lane] != null && !laneKeys[lane].isUnbound()) {
            return laneKeys[lane].getTranslatedKeyMessage().getString().toUpperCase();
        }
        int code = RhythmCraftConfig.get().fishing.laneKeyCode(lane);
        return RhythmClientCompat.keyDisplayName(code);
    }

    public static String duelBadge(int dir) {
        if (dir < 0 || dir >= RhythmPattern.DUEL_DIRS) return "?";
        String arrow = DUEL_ARROWS[dir];
        String label = duelKeyLabel(dir);
        return arrow.equals(label) ? arrow : arrow + " " + label;
    }

    private static String duelKeyLabel(int dir) {
        RhythmCraftConfig.DuelSettings duel = RhythmCraftConfig.get().fishing.duel;
        if (duelKeys != null && duelKeys[dir] != null && !duelKeys[dir].isUnbound()) {
            if (duelKeys[dir].isDefault()) {
                String cfgName = duel.keyName(dir);
                if (("key.keyboard." + DUEL_DIR_IDS[dir]).equalsIgnoreCase(cfgName)) {
                    return DUEL_ARROWS[dir];
                }
                InputConstants.Key cfgKey = parseKey(cfgName, null);
                return cfgKey != InputConstants.UNKNOWN ? compact(cfgKey.getDisplayName().getString()) : DUEL_ARROWS[dir];
            }
            return compact(duelKeys[dir].getTranslatedKeyMessage().getString());
        }
        InputConstants.Key cfgKey = parseKey(duel.keyName(dir), null);
        return cfgKey != InputConstants.UNKNOWN ? compact(cfgKey.getDisplayName().getString()) : DUEL_ARROWS[dir];
    }

    private static String compact(String s) {
        if (s == null || s.isEmpty()) return "?";
        String upper = s.trim().toUpperCase();
        return upper.length() > 5 ? upper.substring(0, 5) : upper;
    }
}
