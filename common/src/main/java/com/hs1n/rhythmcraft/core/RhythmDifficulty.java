package com.hs1n.rhythmcraft.core;

public enum RhythmDifficulty {
    EASY("easy", 0.85, 1.25, 0.85),
    NORMAL("normal", 1.0, 1.0, 1.0),
    HARD("hard", 1.18, 0.82, 1.15);

    private final String id;
    private final double bpmScale;
    private final double windowScale;
    private final double densityScale;

    RhythmDifficulty(String id, double bpmScale, double windowScale, double densityScale) {
        this.id = id;
        this.bpmScale = bpmScale;
        this.windowScale = windowScale;
        this.densityScale = densityScale;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "rhythmcraft.difficulty." + id;
    }

    public double scaleBpm(double bpm) {
        return Math.clamp(bpm * bpmScale, 40.0, 240.0);
    }

    public double scaleWindow(double windowMs) {
        return Math.clamp(windowMs * windowScale, 15.0, 400.0);
    }

    public double scaleDensity(double density) {
        return Math.clamp(density * densityScale, 0.2, 1.5);
    }

    public RhythmDifficulty next() {
        RhythmDifficulty[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }
}
