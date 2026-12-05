package com.hs1n.rhythmcraft.core;

import java.util.Random;

public enum RhythmMode {
    PIANO("piano"),
    OSU("osu"),
    DUEL("duel"),
    CATCH("catch"),
    PULSE("pulse"),
    RANDOM("random");

    private static final RhythmMode[] PLAYABLE = {PIANO, OSU, DUEL, CATCH, PULSE};

    private final String id;

    RhythmMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "rhythmcraft.mode." + id;
    }

    public RhythmMode next() {
        RhythmMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public RhythmMode resolvePlayable(Random rng) {
        if (this != RANDOM) return this;
        return PLAYABLE[rng.nextInt(PLAYABLE.length)];
    }

    public static RhythmMode fromId(String id) {
        if (id == null || id.isBlank()) {
            return PIANO;
        }
        String norm = id.trim().toLowerCase();
        if (norm.equals("osu_circles")) {
            return OSU;
        }
        for (RhythmMode mode : values()) {
            if (mode.id.equals(norm) || mode.name().equalsIgnoreCase(norm)) {
                return mode;
            }
        }
        return PIANO;
    }
}
