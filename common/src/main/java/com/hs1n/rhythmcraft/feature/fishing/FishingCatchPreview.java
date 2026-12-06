package com.hs1n.rhythmcraft.feature.fishing;

import com.hs1n.rhythmcraft.Rhythmcraft;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * Catch category preview determined when a fishing rhythm minigame begins
 * and rendered inside the minigame HUD before the player completes the catch.
 */
public enum FishingCatchPreview {
    NONE("", "", "", 0xFFFFFFFF, null),
    FISH_SALMON(
            "fish_salmon",
            "FISH",
            "rhythmcraft.fishing.preview.fish_salmon",
            0xFFFF8A7A,
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/gui/fishing_fish_salmon.png")
    ),
    FISH_TROUT(
            "fish_trout",
            "FISH",
            "rhythmcraft.fishing.preview.fish_trout",
            0xFF55E2E9,
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/gui/fishing_fish_trout.png")
    ),
    TREASURE(
            "treasure",
            "TREASURE",
            "rhythmcraft.fishing.preview.treasure",
            0xFFFFD700,
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/gui/fishing_treasure.png")
    ),
    JUNK(
            "junk",
            "JUNK",
            "rhythmcraft.fishing.preview.junk",
            0xFFB0B8C8,
            Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, "textures/gui/fishing_junk_bone.png")
    );

    private final String id;
    private final String category;
    private final String translationKey;
    private final int accentColor;
    private final Identifier textureId;

    FishingCatchPreview(String id, String category, String translationKey, int accentColor, Identifier textureId) {
        this.id = id;
        this.category = category;
        this.translationKey = translationKey;
        this.accentColor = accentColor;
        this.textureId = textureId;
    }

    public String id() {
        return id;
    }

    public String category() {
        return category;
    }

    public String translationKey() {
        return translationKey;
    }

    public int accentColor() {
        return accentColor;
    }

    public Identifier textureId() {
        return textureId;
    }

    public boolean hasPreview() {
        return this != NONE && textureId != null;
    }

    public static FishingCatchPreview fromId(String id) {
        if (id == null || id.isBlank()) return NONE;
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (FishingCatchPreview value : values()) {
            if (value != NONE && value.id.equals(norm)) {
                return value;
            }
        }
        return switch (norm) {
            case "fish" -> FISH_TROUT;
            case "rare" -> TREASURE;
            default -> NONE;
        };
    }
}
