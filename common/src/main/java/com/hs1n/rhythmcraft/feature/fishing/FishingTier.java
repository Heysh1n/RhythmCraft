package com.hs1n.rhythmcraft.feature.fishing;

public enum FishingTier {
    JUNK("junk", 0xFF9E9E9E),
    COMMON_FISH("common_fish", 0xFF4ADE4A),
    TREASURE("treasure", 0xFF55E2E9),
    RARE("rare", 0xFFFFD700);

    private final String configKey;
    private final int accentColor;

    FishingTier(String configKey, int accentColor) {
        this.configKey = configKey;
        this.accentColor = accentColor;
    }

    public String configKey() {
        return configKey;
    }

    public int accentColor() {
        return accentColor;
    }

    public String translationKey() {
        return "rhythmcraft.fishing.tier." + configKey;
    }

    public static FishingTier fromOrdinal(int ordinal) {
        FishingTier[] vals = values();
        return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : COMMON_FISH;
    }
}
