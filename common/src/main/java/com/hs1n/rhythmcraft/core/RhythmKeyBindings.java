package com.hs1n.rhythmcraft.core;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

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

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "rhythm"));

        int[] pianoDefaults = {InputConstants.KEY_D, InputConstants.KEY_F, InputConstants.KEY_J, InputConstants.KEY_K};
        laneKeys = new KeyMapping[pianoDefaults.length];
        for (int i = 0; i < pianoDefaults.length; i++) {
            laneKeys[i] = new KeyMapping("key." + Rhythmcraft.MOD_ID + ".lane_" + (i + 1), pianoDefaults[i], category);
            KeyMappingRegistry.register(laneKeys[i]);
        }

        int[] duelDefaults = {InputConstants.KEY_LEFT, InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_RIGHT};
        duelKeys = new KeyMapping[duelDefaults.length];
        for (int i = 0; i < duelDefaults.length; i++) {
            duelKeys[i] = new KeyMapping("key." + Rhythmcraft.MOD_ID + ".duel_" + DUEL_DIR_IDS[i], duelDefaults[i], category);
            KeyMappingRegistry.register(duelKeys[i]);
        }

        openConfigKey = new KeyMapping("key." + Rhythmcraft.MOD_ID + ".open_config", InputConstants.KEY_O, category);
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

    public static int resolveLane(KeyEvent event, int laneCount) {
        if (laneKeys != null) {
            int check = Math.min(laneCount, laneKeys.length);
            for (int i = 0; i < check; i++) {
                if (laneKeys[i] != null && laneKeys[i].matches(event)) return i;
            }
        }
        int keyCode = event.key();
        RhythmCraftConfig.FishingConfig cfg = RhythmCraftConfig.get().fishing;
        int start = laneKeys != null ? laneKeys.length : 0;
        for (int i = start; i < laneCount; i++) {
            if (cfg.laneKeyCode(i) == keyCode) return i;
        }
        return -1;
    }

    public static int resolveDuelDirection(KeyEvent event) {
        if (duelKeys != null) {
            for (int i = 0; i < RhythmPattern.DUEL_DIRS; i++) {
                if (duelKeys[i] != null && !duelKeys[i].isUnbound() && duelKeys[i].matches(event)) {
                    return i;
                }
            }
        }
        InputConstants.Key pressed = InputConstants.getKey(event);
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
        return InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString().toUpperCase();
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
