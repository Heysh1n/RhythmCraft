package com.hs1n.rhythmcraft.core;

public enum HitRating {
    PERFECT("rhythmcraft.judge.perfect", 0xFFFFD700),
    GOOD("rhythmcraft.judge.good", 0xFF55E2E9),
    MISS("rhythmcraft.judge.miss", 0xFFFF5555);

    private final String translationKey;
    private final int color;

    HitRating(String translationKey, int color) {
        this.translationKey = translationKey;
        this.color = color;
    }

    public String translationKey() {
        return translationKey;
    }

    public int color() {
        return color;
    }

    public enum Outcome {
        FULL_FAIL("rhythmcraft.fishing.result.full_fail", 0xFFB71C1C),
        FAIL("rhythmcraft.fishing.result.fail", 0xFFFF5555),
        SUCCESS("rhythmcraft.fishing.result.success", 0xFF4ADE4A),
        PERFECT("rhythmcraft.fishing.result.perfect", 0xFFFFD700),
        FULL_PERFECT("rhythmcraft.fishing.result.full_perfect", 0xFFFF6EC7);

        private final String titleKey;
        private final int accentColor;

        Outcome(String titleKey, int accentColor) {
            this.titleKey = titleKey;
            this.accentColor = accentColor;
        }

        public String titleKey() {
            return titleKey;
        }

        public int accentColor() {
            return accentColor;
        }

        public boolean isFullFail() {
            return this == FULL_FAIL;
        }

        public boolean isFailure() {
            return this == FAIL || this == FULL_FAIL;
        }

        public boolean isSuccess() {
            return this != FAIL && this != FULL_FAIL;
        }

        public boolean isPerfectOrBetter() {
            return this == PERFECT || this == FULL_PERFECT;
        }

        public boolean isFullPerfect() {
            return this == FULL_PERFECT;
        }

        public SessionGrade grade() {
            return SessionGrade.fromOutcome(this);
        }

        public static Outcome fromOrdinal(int ordinal) {
            Outcome[] vals = values();
            return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : FAIL;
        }
    }

    public record NoteInput(int target, int timeMs) {}

    public record EvalConfig(
            double perfectWindowMs,
            double goodWindowMs,
            double comboMultiplierStep,
            double maxRewardMultiplier,
            double successAccuracyThreshold,
            double perfectAccuracyThreshold,
            double perfectComboRatioThreshold,
            int xpLossPerMiss,
            int baseCatchXp,
            int perfectBonusXp,
            int minPressIntervalMs
    ) {}

    public record EvalResult(
            Outcome outcome,
            int totalTargets,
            int perfectCount,
            int goodCount,
            int missCount,
            int extraMissCount,
            int maxCombo,
            double accuracy,
            double rewardMultiplier,
            int xpGained,
            int xpLost
    ) {}
}
