package com.hs1n.rhythmcraft.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class RhythmSoundPlayer {
    private static final int[] DUEL_PEAK_PITCHES = {10, 17, 7, 14};

    private RhythmSoundPlayer() {}

    public static SoundEvent resolveTimbre(String name) {
        if (name == null) return SoundEvents.NOTE_BLOCK_HARP.value();
        return switch (name.trim().toLowerCase()) {
            case "bell" -> SoundEvents.NOTE_BLOCK_BELL.value();
            case "bass" -> SoundEvents.NOTE_BLOCK_BASS.value();
            case "flute" -> SoundEvents.NOTE_BLOCK_FLUTE.value();
            case "chime" -> SoundEvents.NOTE_BLOCK_CHIME.value();
            case "guitar" -> SoundEvents.NOTE_BLOCK_GUITAR.value();
            case "pling" -> SoundEvents.NOTE_BLOCK_PLING.value();
            case "xylophone" -> SoundEvents.NOTE_BLOCK_XYLOPHONE.value();
            case "iron_xylophone" -> SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value();
            case "cow_bell" -> SoundEvents.NOTE_BLOCK_COW_BELL.value();
            case "didgeridoo" -> SoundEvents.NOTE_BLOCK_DIDGERIDOO.value();
            case "bit" -> SoundEvents.NOTE_BLOCK_BIT.value();
            case "banjo" -> SoundEvents.NOTE_BLOCK_BANJO.value();
            case "hat" -> SoundEvents.NOTE_BLOCK_HAT.value();
            case "basedrum" -> SoundEvents.NOTE_BLOCK_BASEDRUM.value();
            case "snare" -> SoundEvents.NOTE_BLOCK_SNARE.value();
            default -> SoundEvents.NOTE_BLOCK_HARP.value();
        };
    }

    public static SoundEvent missSound() {
        return SoundEvents.NOTE_BLOCK_BASS.value();
    }

    public static SoundEvent outcomeSound(HitRating.Outcome outcome) {
        return switch (outcome) {
            case FULL_PERFECT -> SoundEvents.NOTE_BLOCK_CHIME.value();
            case PERFECT -> SoundEvents.NOTE_BLOCK_BELL.value();
            case SUCCESS -> SoundEvents.NOTE_BLOCK_PLING.value();
            case FAIL, FULL_FAIL -> SoundEvents.NOTE_BLOCK_BASS.value();
        };
    }

    private static void playUi(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    public static void playCountdownTick(boolean go) {
        playUi(go ? SoundEvents.NOTE_BLOCK_PLING.value() : SoundEvents.NOTE_BLOCK_HAT.value(),
                go ? RhythmPattern.notePitch(18) : 1.15f,
                go ? 0.55f : 0.30f);
    }

    public static void playMetronome(boolean downbeat) {
        playUi(downbeat ? SoundEvents.NOTE_BLOCK_BASEDRUM.value() : SoundEvents.NOTE_BLOCK_HAT.value(),
                downbeat ? 0.9f : 1.35f,
                downbeat ? 0.28f : 0.16f);
    }

    public static final int PERFECT_CHORD_MIN_STREAK = 3;

    public static void playNoteHit(String timbre, int pitchStep, boolean perfect) {
        playNoteHit(timbre, pitchStep, perfect, 0);
    }

    public static void playNoteHit(String timbre, int pitchStep, boolean perfect, int perfectStreak) {
        int clamped = Math.clamp(pitchStep, 0, 24);
        playUi(resolveTimbre(timbre), RhythmPattern.notePitch(clamped), perfect ? 0.85f : 0.65f);
        if (perfect && perfectStreak >= PERFECT_CHORD_MIN_STREAK) {
            playPerfectComboChord(timbre, clamped, perfectStreak);
        }
    }

    /**
     * Plays polyphonic harmony voices (major third + perfect fifth, plus octave shimmer at 6+ streak)
     * layered on top of the root note when the player maintains a consecutive PERFECT streak >= 3.
     */
    public static void playPerfectComboChord(String timbre, int rootPitchStep, int perfectStreak) {
        if (perfectStreak < PERFECT_CHORD_MIN_STREAK) return;
        int root = Math.clamp(rootPitchStep, 0, 24);
        int third = Math.min(24, root + 4);
        int fifth = Math.min(24, root + 7);
        float intensity = Math.min(1.0f, 0.50f + (perfectStreak - PERFECT_CHORD_MIN_STREAK) * 0.08f);
        playUi(SoundEvents.NOTE_BLOCK_CHIME.value(), RhythmPattern.notePitch(third), 0.52f * intensity);
        playUi(SoundEvents.NOTE_BLOCK_BELL.value(), RhythmPattern.notePitch(fifth), 0.46f * intensity);
        if (perfectStreak >= 6) {
            int octave = Math.min(24, root + 12);
            playUi(SoundEvents.NOTE_BLOCK_PLING.value(), RhythmPattern.notePitch(octave), 0.44f);
        }
    }

    public static void playDuelAttackPeak(int direction) {
        int semitone = DUEL_PEAK_PITCHES[Math.clamp(direction, 0, DUEL_PEAK_PITCHES.length - 1)];
        playUi(SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), RhythmPattern.notePitch(semitone), 0.38f);
    }

    public static void playDuelParry(String timbre, int pitchStep, boolean perfect) {
        playDuelParry(timbre, pitchStep, perfect, 0);
    }

    public static void playDuelParry(String timbre, int pitchStep, boolean perfect, int perfectStreak) {
        int clamped = Math.clamp(pitchStep, 0, 24);
        playUi(resolveTimbre(timbre), RhythmPattern.notePitch(clamped), perfect ? 0.85f : 0.68f);
        if (perfect) {
            playUi(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), RhythmPattern.notePitch(Math.min(24, clamped + 4)), 0.50f);
            if (perfectStreak >= PERFECT_CHORD_MIN_STREAK) {
                playPerfectComboChord(timbre, clamped, perfectStreak);
            }
        }
    }

    public static void playDuelFeintCue() {
        playUi(SoundEvents.NOTE_BLOCK_COW_BELL.value(), 0.85f, 0.22f);
    }

    public static void playDuelFeintBaited() {
        playUi(SoundEvents.NOTE_BLOCK_SNARE.value(), 0.65f, 0.65f);
        playUi(missSound(), RhythmPattern.notePitch(1), 0.60f);
    }

    public static void playMiss() {
        playUi(missSound(), RhythmPattern.notePitch(2), 0.55f);
    }

    public static void playTempoShiftCue() {
        playUi(SoundEvents.NOTE_BLOCK_CHIME.value(), RhythmPattern.notePitch(20), 0.55f);
    }

    public static void playHeartbeat(boolean secondary) {
        playUi(SoundEvents.NOTE_BLOCK_BASEDRUM.value(),
                secondary ? 0.62f : 0.78f,
                secondary ? 0.42f : 0.56f);
    }

    public static void playOutcome(HitRating.Outcome outcome, String timbre) {
        switch (outcome) {
            case FULL_PERFECT -> {
                playUi(resolveTimbre(timbre), RhythmPattern.notePitch(15), 0.90f);
                playUi(SoundEvents.NOTE_BLOCK_BELL.value(), RhythmPattern.notePitch(19), 0.95f);
                playUi(SoundEvents.NOTE_BLOCK_CHIME.value(), RhythmPattern.notePitch(24), 1.0f);
            }
            case PERFECT -> {
                playUi(resolveTimbre(timbre), RhythmPattern.notePitch(15), 0.85f);
                playUi(outcomeSound(outcome), RhythmPattern.notePitch(22), 0.95f);
            }
            case SUCCESS -> playUi(outcomeSound(outcome), RhythmPattern.notePitch(17), 0.80f);
            case FAIL -> playUi(outcomeSound(outcome), RhythmPattern.notePitch(3), 0.80f);
            case FULL_FAIL -> {
                playUi(SoundEvents.NOTE_BLOCK_BASS.value(), RhythmPattern.notePitch(1), 0.90f);
                playUi(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), RhythmPattern.notePitch(0), 0.75f);
            }
        }
    }
}
