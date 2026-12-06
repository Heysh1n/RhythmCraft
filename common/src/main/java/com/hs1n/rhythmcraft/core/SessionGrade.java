package com.hs1n.rhythmcraft.core;

/**
 * Unified 5-tier session grade shared across every RhythmCraft mechanic and minigame mode.
 * Mirrors {@link HitRating.Outcome} 1:1 and uses the same accuracy percentage shown on the HUD.
 */
public enum SessionGrade {
    FULL_FAIL(HitRating.Outcome.FULL_FAIL, "rhythmcraft.grade.full_fail", 0xFFB71C1C),
    FAIL(HitRating.Outcome.FAIL, "rhythmcraft.grade.fail", 0xFFFF5555),
    SUCCESS(HitRating.Outcome.SUCCESS, "rhythmcraft.grade.success", 0xFF4ADE4A),
    PERFECT(HitRating.Outcome.PERFECT, "rhythmcraft.grade.perfect", 0xFFFFD700),
    FULL_PERFECT(HitRating.Outcome.FULL_PERFECT, "rhythmcraft.grade.full_perfect", 0xFFFF6EC7);

    public static final double FULL_FAIL_MISS_RATIO = 3.0;
    public static final double FULL_PERFECT_ACCURACY_THRESHOLD = 0.95;

    private final HitRating.Outcome outcome;
    private final String labelKey;
    private final int color;

    SessionGrade(HitRating.Outcome outcome, String labelKey, int color) {
        this.outcome = outcome;
        this.labelKey = labelKey;
        this.color = color;
    }

    public HitRating.Outcome toOutcome() {
        return outcome;
    }

    public String labelKey() {
        return labelKey;
    }

    public int color() {
        return color;
    }

    public static SessionGrade fromOutcome(HitRating.Outcome outcome) {
        if (outcome == null) return FAIL;
        return switch (outcome) {
            case FULL_FAIL -> FULL_FAIL;
            case FAIL -> FAIL;
            case SUCCESS -> SUCCESS;
            case PERFECT -> PERFECT;
            case FULL_PERFECT -> FULL_PERFECT;
        };
    }

    /**
     * Evaluates the unified {@link SessionGrade} directly from the HUD accuracy percentage
     * and hit/miss counters:
     * <ul>
     *   <li>{@code FULL_FAIL}: {@code totalMisses > totalHits * 3.0} (e.g. 76+ misses on 25 hits, or 0 hits with misses).</li>
     *   <li>{@code FULL_PERFECT}: {@code accuracy >= 95%} with up to 1-2 forgiven misses (1 for &lt;20 targets, 2 for 20+),
     *       or 0 misses with {@code accuracy >= 92%}.</li>
     *   <li>{@code PERFECT}: {@code accuracy >= cfg.perfectAccuracyThreshold()} (percentage-driven).</li>
     *   <li>{@code SUCCESS}: {@code accuracy >= cfg.successAccuracyThreshold()}.</li>
     *   <li>{@code FAIL}: below success threshold without triggering {@code FULL_FAIL}.</li>
     * </ul>
     */
    public static SessionGrade evaluate(
            int totalTargets,
            int perfectCount,
            int goodCount,
            int totalMisses,
            double accuracy,
            HitRating.EvalConfig cfg
    ) {
        int totalHits = Math.max(0, perfectCount) + Math.max(0, goodCount);
        int misses = Math.max(0, totalMisses);

        if (totalTargets > 0 && misses > totalHits * FULL_FAIL_MISS_RATIO) {
            return FULL_FAIL;
        }

        int allowedFullPerfectMisses = totalTargets >= 20 ? 2 : 1;
        double clampedAcc = Math.clamp(accuracy, 0.0, 1.0);
        if (totalTargets > 0) {
            if (clampedAcc >= FULL_PERFECT_ACCURACY_THRESHOLD && misses <= allowedFullPerfectMisses) {
                return FULL_PERFECT;
            }
            if (misses == 0 && totalHits >= totalTargets && clampedAcc >= 0.92) {
                return FULL_PERFECT;
            }
        }

        double perfectThreshold = cfg != null ? Math.clamp(cfg.perfectAccuracyThreshold(), 0.50, 0.99) : 0.85;
        double successThreshold = cfg != null ? Math.clamp(cfg.successAccuracyThreshold(), 0.25, perfectThreshold) : 0.60;

        if (clampedAcc >= perfectThreshold) {
            return PERFECT;
        }
        if (clampedAcc >= successThreshold) {
            return SUCCESS;
        }
        return FAIL;
    }
}
