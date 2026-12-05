package com.hs1n.rhythmcraft.core;

public enum RhythmFeatureType {
    FISHING("fishing", 0xFF55E2E9),
    FORGING("forging", 0xFFFF9248),
    ENCHANTING("enchanting", 0xFFB86BFF),
    BREWING("brewing", 0xFF34D399),
    ARCHAEOLOGY("archaeology", 0xFFE6B84C),
    SMELTING("smelting", 0xFFFF6B35),
    TRADING("trading", 0xFF22C55E);

    private final String id;
    private final int accentColor;

    RhythmFeatureType(String id, int accentColor) {
        this.id = id;
        this.accentColor = accentColor;
    }

    public String id() {
        return id;
    }

    public int accentColor() {
        return accentColor;
    }

    public String translationKey() {
        return "rhythmcraft.feature." + id;
    }

    public static RhythmFeatureType fromOrdinal(int ordinal) {
        RhythmFeatureType[] vals = values();
        return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : FISHING;
    }
}
