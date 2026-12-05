package com.hs1n.rhythmcraft.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class RhythmPattern {
    public static final int LEAD_IN_MS = 1000;
    public static final int TAIL_MS = 600;
    public static final int DUEL_DIRS = 4;
    public static final int DIR_LEFT = 0;
    public static final int DIR_UP = 1;
    public static final int DIR_DOWN = 2;
    public static final int DIR_RIGHT = 3;

    public static final double OSU_MIN_COORD = 0.15;
    public static final double OSU_MAX_COORD = 0.85;
    private static final double OSU_MIN_DIST = 0.13;
    private static final double OSU_MAX_DIST_CAP = 0.38;
    private static final int OSU_MIN_SPACING_MS = 185;

    private static final long OSU_SALT = 0x4F53555F_43495243L;
    private static final long DUEL_SALT = 0x4455454C_53454544L;
    private static final long CATCH_SALT = 0x43415443_485F5345L;
    private static final long PULSE_SALT = 0x50554C53_455F5345L;
    private static final int[] PENTATONIC = {6, 8, 10, 13, 15, 18, 20, 22};
    private static final int[] DUEL_SCALE = {8, 13, 10, 15, 18, 20};

    public record Params(
            double bpm,
            int durationSec,
            double noteDensity,
            double syncopationRatio,
            boolean tempoChanges,
            double tempoChangeMultiplier,
            double trapPauseChance,
            int laneCount,
            int activeLanes
    ) {}

    public record BeatMarker(int timeMs, boolean downbeat) {}
    public record PianoNote(int index, int lane, int timeMs, boolean syncopated, int pitchStep) {}
    public record OsuCircle(int index, int hitTimeMs, double normX, double normY, int comboNumber, int comboGroup, int pitchStep) {}
    public record DuelEvent(int index, int direction, int timeMs, boolean feint, boolean syncopated, int pitchStep) {}
    public record CatchDrop(int index, double normX, int timeMs, boolean syncopated, int pitchStep) {}
    public record PulseBeat(int index, int timeMs, boolean syncopated, int pitchStep) {}

    public record PianoChart(long seed, Params params, List<PianoNote> notes, List<BeatMarker> beats, int lastTimeMs, int totalDurationMs, int tempoShiftTimeMs) {}
    public record OsuChart(long seed, Params params, List<OsuCircle> circles, List<BeatMarker> beats, int lastTimeMs, int totalDurationMs, int tempoShiftTimeMs) {}
    public record DuelChart(long seed, Params params, double feintRatio, List<DuelEvent> events, List<BeatMarker> beats, int attackCount, int lastTimeMs, int totalDurationMs, int tempoShiftTimeMs) {}
    public record CatchChart(long seed, Params params, List<CatchDrop> drops, List<BeatMarker> beats, int lastTimeMs, int totalDurationMs, int tempoShiftTimeMs) {}
    public record PulseChart(long seed, Params params, List<PulseBeat> beatsToHit, List<BeatMarker> beats, int lastTimeMs, int totalDurationMs, int tempoShiftTimeMs) {}
    public record Summary(int targetCount, int lastTimeMs, int totalDurationMs) {}

    private record TimelineHit(int timeMs, HitRating rating) {}
    private record RawHit(int timeMs, double beatMs, int beatIndex) {}

    private RhythmPattern() {}

    public static float notePitch(int semitone) {
        int clamped = Math.clamp(semitone, 0, 24);
        return (float) Math.pow(2.0, (clamped - 12.0) / 12.0);
    }

    public static Summary summarize(RhythmMode mode, long seed, Params params, double extraParam) {
        return switch (mode) {
            case PIANO, RANDOM -> {
                PianoChart c = generatePiano(seed, params);
                yield new Summary(c.notes().size(), c.lastTimeMs(), c.totalDurationMs());
            }
            case OSU -> {
                OsuChart c = generateOsu(seed, params);
                yield new Summary(c.circles().size(), c.lastTimeMs(), c.totalDurationMs());
            }
            case DUEL -> {
                DuelChart c = generateDuel(seed, params, extraParam);
                yield new Summary(c.attackCount(), c.lastTimeMs(), c.totalDurationMs());
            }
            case CATCH -> {
                CatchChart c = generateCatch(seed, params);
                yield new Summary(c.drops().size(), c.lastTimeMs(), c.totalDurationMs());
            }
            case PULSE -> {
                PulseChart c = generatePulse(seed, params);
                yield new Summary(c.beatsToHit().size(), c.lastTimeMs(), c.totalDurationMs());
            }
        };
    }

    public static HitRating.EvalResult evaluate(
            RhythmMode mode,
            long seed,
            Params params,
            double extraParam,
            List<HitRating.NoteInput> rawInputs,
            HitRating.EvalConfig cfg
    ) {
        return switch (mode) {
            case PIANO, RANDOM -> evaluatePiano(generatePiano(seed, params), rawInputs, cfg);
            case OSU -> evaluateOsu(generateOsu(seed, params), rawInputs, cfg);
            case DUEL -> evaluateDuel(generateDuel(seed, params, extraParam), rawInputs, cfg);
            case CATCH -> evaluateCatch(generateCatch(seed, params), rawInputs, cfg);
            case PULSE -> evaluatePulse(generatePulse(seed, params), rawInputs, cfg);
        };
    }

    public static PianoChart generatePiano(long seed, Params params) {
        Random rng = new Random(seed);
        int laneCount = Math.clamp(params.laneCount(), 2, 6);
        int activeLanes = Math.clamp(params.activeLanes(), 1, laneCount);
        double baseBpm = Math.clamp(params.bpm(), 40.0, 240.0);
        int targetDurationMs = Math.clamp(params.durationSec(), 8, 60) * 1000;
        double density = Math.clamp(params.noteDensity(), 0.2, 1.5);
        double syncRatio = Math.clamp(params.syncopationRatio(), 0.0, 1.0);
        double trapChance = Math.clamp(params.trapPauseChance(), 0.0, 0.6);
        double tempoMult = Math.clamp(params.tempoChangeMultiplier(), 0.75, 1.5);

        int laneOffset = (laneCount - activeLanes) / 2;
        double endTime = Math.max(LEAD_IN_MS + 3000.0, targetDurationMs - (double) TAIL_MS);
        int tempoShiftTimeMs = params.tempoChanges() ? LEAD_IN_MS + (int) Math.round((endTime - LEAD_IN_MS) * 0.55) : -1;

        List<PianoNote> notes = new ArrayList<>();
        List<BeatMarker> beats = new ArrayList<>();
        addCountdownBeat(beats, baseBpm);

        double currentTime = LEAD_IN_MS;
        int beatIndex = 0;
        int pauseBeats = 0;
        int lastLane = laneOffset + rng.nextInt(activeLanes);
        int direction = rng.nextBoolean() ? 1 : -1;
        int noteIdx = 0;

        while (currentTime < endTime) {
            boolean afterShift = tempoShiftTimeMs > 0 && currentTime >= tempoShiftTimeMs;
            double beatMs = 60000.0 / (afterShift ? baseBpm * tempoMult : baseBpm);
            boolean downbeat = (beatIndex % 4 == 0);
            int beatTime = (int) Math.round(currentTime);
            beats.add(new BeatMarker(beatTime, downbeat));

            if (pauseBeats > 0) {
                pauseBeats--;
            } else if (beatIndex >= 4 && downbeat && trapChance > 0.0 && rng.nextDouble() < trapChance) {
                pauseBeats = 1 + (rng.nextDouble() < 0.35 ? 1 : 0);
            } else {
                double beatProb = downbeat ? Math.min(0.95, density + 0.20) : Math.min(0.95, density);
                boolean placed = false;
                if (rng.nextDouble() < beatProb) {
                    int lane = pickNextLane(rng, lastLane, direction, laneOffset, activeLanes);
                    if (lane == lastLane) direction = -direction;
                    lastLane = lane;
                    notes.add(new PianoNote(noteIdx++, lane, beatTime, false, lanePitch(lane, beatIndex)));
                    placed = true;
                }
                double offBeat = currentTime + beatMs * 0.5;
                if (offBeat < endTime - 150.0) {
                    double syncProb = placed ? syncRatio * Math.min(1.0, density) : syncRatio * 1.25;
                    if (afterShift && params.tempoChanges()) syncProb = Math.min(0.85, syncProb * 1.15);
                    if (rng.nextDouble() < syncProb) {
                        int lane = pickNextLane(rng, lastLane, direction, laneOffset, activeLanes);
                        lastLane = lane;
                        notes.add(new PianoNote(noteIdx++, lane, (int) Math.round(offBeat), true, lanePitch(lane, beatIndex + 1)));
                    }
                }
            }
            currentTime += beatMs;
            beatIndex++;
        }

        if (notes.size() < 4) {
            notes.clear();
            int step = Math.max(400, (int) ((endTime - LEAD_IN_MS) / 6.0));
            for (int i = 0; i < 6; i++) {
                int lane = laneOffset + (i % activeLanes);
                int t = Math.min((int) endTime - 100, LEAD_IN_MS + i * step);
                notes.add(new PianoNote(i, lane, t, false, lanePitch(lane, i)));
            }
        }

        int lastTime = notes.getLast().timeMs();
        return new PianoChart(seed, params, Collections.unmodifiableList(notes), Collections.unmodifiableList(beats),
                lastTime, Math.max(targetDurationMs, lastTime + TAIL_MS), tempoShiftTimeMs);
    }

    public static OsuChart generateOsu(long seed, Params params) {
        Random rng = new Random(seed ^ OSU_SALT);
        double baseBpm = Math.clamp(params.bpm(), 40.0, 240.0);
        int targetDurationMs = Math.clamp(params.durationSec(), 8, 60) * 1000;
        double density = Math.clamp(params.noteDensity(), 0.2, 1.5);
        double syncRatio = Math.clamp(params.syncopationRatio(), 0.0, 1.0);
        double trapChance = Math.clamp(params.trapPauseChance(), 0.0, 0.6);
        double tempoMult = Math.clamp(params.tempoChangeMultiplier(), 0.75, 1.5);

        double endTime = Math.max(LEAD_IN_MS + 3000.0, targetDurationMs - (double) TAIL_MS);
        int tempoShiftTimeMs = params.tempoChanges() ? LEAD_IN_MS + (int) Math.round((endTime - LEAD_IN_MS) * 0.55) : -1;

        List<RawHit> rawHits = new ArrayList<>();
        List<BeatMarker> beats = new ArrayList<>();
        addCountdownBeat(beats, baseBpm);

        double currentTime = LEAD_IN_MS;
        int beatIndex = 0;
        int pauseBeats = 0;
        int lastPlacedMs = -10000;
        double initialBeatMs = 60000.0 / baseBpm;

        while (currentTime < endTime) {
            boolean afterShift = tempoShiftTimeMs > 0 && currentTime >= tempoShiftTimeMs;
            double beatMs = 60000.0 / (afterShift ? baseBpm * tempoMult : baseBpm);
            boolean downbeat = (beatIndex % 4 == 0);
            int beatTime = (int) Math.round(currentTime);
            beats.add(new BeatMarker(beatTime, downbeat));

            if (pauseBeats > 0) {
                pauseBeats--;
            } else if (beatIndex >= 4 && downbeat && trapChance > 0.0 && rng.nextDouble() < trapChance) {
                pauseBeats = 1 + (rng.nextDouble() < 0.35 ? 1 : 0);
            } else {
                double osuDensity = density * 0.90;
                double beatProb = downbeat ? Math.min(0.95, osuDensity + 0.18) : Math.min(0.92, osuDensity);
                boolean placed = false;
                if (rng.nextDouble() < beatProb && (beatTime - lastPlacedMs) >= OSU_MIN_SPACING_MS) {
                    rawHits.add(new RawHit(beatTime, beatMs, beatIndex));
                    lastPlacedMs = beatTime;
                    placed = true;
                }
                double offBeat = currentTime + beatMs * 0.5;
                int offBeatInt = (int) Math.round(offBeat);
                if (offBeat < endTime - 160.0 && (offBeatInt - lastPlacedMs) >= OSU_MIN_SPACING_MS) {
                    double syncProb = placed ? syncRatio * Math.min(0.85, osuDensity * 0.85) : syncRatio * 1.05;
                    if (afterShift && params.tempoChanges()) syncProb = Math.min(0.75, syncProb * 1.10);
                    if (rng.nextDouble() < syncProb) {
                        rawHits.add(new RawHit(offBeatInt, beatMs, beatIndex + 1));
                        lastPlacedMs = offBeatInt;
                    }
                }
            }
            currentTime += beatMs;
            beatIndex++;
        }

        if (rawHits.size() < 4) {
            rawHits.clear();
            int step = Math.max(420, (int) ((endTime - LEAD_IN_MS) / 6.0));
            for (int i = 0; i < 6; i++) {
                rawHits.add(new RawHit(Math.min((int) endTime - 100, LEAD_IN_MS + i * step), initialBeatMs, i));
            }
        }

        List<OsuCircle> circles = new ArrayList<>(rawHits.size());
        double curX = 0.32 + rng.nextDouble() * 0.36;
        double curY = 0.32 + rng.nextDouble() * 0.36;
        double prevX = -10.0;
        double prevY = -10.0;
        double flowAngle = rng.nextDouble() * Math.PI * 2.0;
        int comboGroup = 0;
        int comboNumber = 1;
        int targetGroupLen = 4 + rng.nextInt(3);

        for (int i = 0; i < rawHits.size(); i++) {
            RawHit hit = rawHits.get(i);
            if (i > 0) {
                RawHit prevHit = rawHits.get(i - 1);
                int dtMs = Math.max(1, hit.timeMs() - prevHit.timeMs());
                boolean longPause = dtMs >= Math.max(950, (int) Math.round(prevHit.beatMs() * 1.75));
                if (comboNumber >= targetGroupLen || longPause) {
                    comboGroup++;
                    comboNumber = 1;
                    targetGroupLen = 4 + rng.nextInt(3);
                    flowAngle = rng.nextDouble() * Math.PI * 2.0;
                } else {
                    comboNumber++;
                }
                double maxDist = Math.clamp(0.17 + (dtMs / 1000.0) * 0.34, OSU_MIN_DIST + 0.04, OSU_MAX_DIST_CAP);
                double[] next = pickNextOsuPos(rng, curX, curY, prevX, prevY, flowAngle, maxDist, comboNumber == 1);
                prevX = curX;
                prevY = curY;
                curX = next[0];
                curY = next[1];
                flowAngle = Math.atan2(curY - prevY, curX - prevX);
            }
            int pitchStep = PENTATONIC[(comboNumber - 1 + (comboGroup % 3)) % PENTATONIC.length];
            circles.add(new OsuCircle(i, hit.timeMs(), curX, curY, comboNumber, comboGroup, pitchStep));
        }

        int lastTime = circles.getLast().hitTimeMs();
        return new OsuChart(seed, params, Collections.unmodifiableList(circles), Collections.unmodifiableList(beats),
                lastTime, Math.max(targetDurationMs, lastTime + TAIL_MS), tempoShiftTimeMs);
    }

    public static DuelChart generateDuel(long seed, Params params, double rawFeintRatio) {
        Random rng = new Random(seed ^ DUEL_SALT);
        double baseBpm = Math.clamp(params.bpm(), 40.0, 240.0);
        int targetDurationMs = Math.clamp(params.durationSec(), 8, 60) * 1000;
        double density = Math.clamp(params.noteDensity(), 0.2, 1.5);
        double syncRatio = Math.clamp(params.syncopationRatio(), 0.0, 1.0);
        double trapChance = Math.clamp(params.trapPauseChance(), 0.0, 0.6);
        double tempoMult = Math.clamp(params.tempoChangeMultiplier(), 0.75, 1.5);
        double feintRatio = Math.clamp(rawFeintRatio, 0.0, 0.65);

        double endTime = Math.max(LEAD_IN_MS + 3000.0, targetDurationMs - (double) TAIL_MS);
        int tempoShiftTimeMs = params.tempoChanges() ? LEAD_IN_MS + (int) Math.round((endTime - LEAD_IN_MS) * 0.55) : -1;

        List<DuelEvent> events = new ArrayList<>();
        List<BeatMarker> beats = new ArrayList<>();
        addCountdownBeat(beats, baseBpm);

        double currentTime = LEAD_IN_MS;
        int beatIndex = 0;
        int pauseBeats = 0;
        int lastDir = rng.nextInt(DUEL_DIRS);
        int consecutiveFeints = 0;
        int eventIdx = 0;
        int attackCount = 0;

        while (currentTime < endTime) {
            boolean afterShift = tempoShiftTimeMs > 0 && currentTime >= tempoShiftTimeMs;
            double beatMs = 60000.0 / (afterShift ? baseBpm * tempoMult : baseBpm);
            boolean downbeat = (beatIndex % 4 == 0);
            int beatTime = (int) Math.round(currentTime);
            beats.add(new BeatMarker(beatTime, downbeat));

            if (pauseBeats > 0) {
                pauseBeats--;
            } else if (beatIndex >= 4 && downbeat && trapChance > 0.0 && rng.nextDouble() < trapChance) {
                pauseBeats = 1 + (rng.nextDouble() < 0.35 ? 1 : 0);
            } else {
                double beatProb = downbeat ? Math.min(0.95, density + 0.18) : Math.min(0.90, density * 0.92);
                boolean placed = false;
                if (rng.nextDouble() < beatProb) {
                    int dir = pickNextDuelDir(rng, lastDir);
                    lastDir = dir;
                    boolean feint = eventIdx >= 2 && consecutiveFeints < 2 && feintRatio > 0.0 && rng.nextDouble() < feintRatio;
                    if (feint) consecutiveFeints++; else { consecutiveFeints = 0; attackCount++; }
                    events.add(new DuelEvent(eventIdx++, dir, beatTime, feint, false, duelPitch(dir, beatIndex)));
                    placed = true;
                }
                double offBeat = currentTime + beatMs * 0.5;
                if (offBeat < endTime - 160.0) {
                    double syncProb = placed ? syncRatio * Math.min(1.0, density) * 0.85 : syncRatio * 1.15;
                    if (afterShift && params.tempoChanges()) syncProb = Math.min(0.80, syncProb * 1.15);
                    if (rng.nextDouble() < syncProb) {
                        int dir = pickNextDuelDir(rng, lastDir);
                        lastDir = dir;
                        boolean feint = eventIdx >= 2 && consecutiveFeints < 2 && feintRatio > 0.0 && rng.nextDouble() < feintRatio * 1.15;
                        if (feint) consecutiveFeints++; else { consecutiveFeints = 0; attackCount++; }
                        events.add(new DuelEvent(eventIdx++, dir, (int) Math.round(offBeat), feint, true, duelPitch(dir, beatIndex + 1)));
                    }
                }
            }
            currentTime += beatMs;
            beatIndex++;
        }

        if (attackCount < 4) {
            events.clear();
            attackCount = 6;
            int step = Math.max(450, (int) ((endTime - LEAD_IN_MS) / 6.0));
            for (int i = 0; i < 6; i++) {
                int dir = i % DUEL_DIRS;
                int t = Math.min((int) endTime - 100, LEAD_IN_MS + i * step);
                events.add(new DuelEvent(i, dir, t, false, false, duelPitch(dir, i)));
            }
        }

        int lastTime = events.getLast().timeMs();
        return new DuelChart(seed, params, feintRatio, Collections.unmodifiableList(events), Collections.unmodifiableList(beats),
                attackCount, lastTime, Math.max(targetDurationMs, lastTime + TAIL_MS), tempoShiftTimeMs);
    }

    public static CatchChart generateCatch(long seed, Params params) {
        Random rng = new Random(seed ^ CATCH_SALT);
        double baseBpm = Math.clamp(params.bpm(), 40.0, 240.0);
        int targetDurationMs = Math.clamp(params.durationSec(), 8, 60) * 1000;
        double density = Math.clamp(params.noteDensity(), 0.2, 1.5);
        double syncRatio = Math.clamp(params.syncopationRatio(), 0.0, 1.0);
        double trapChance = Math.clamp(params.trapPauseChance(), 0.0, 0.6);
        double tempoMult = Math.clamp(params.tempoChangeMultiplier(), 0.75, 1.5);

        double endTime = Math.max(LEAD_IN_MS + 3000.0, targetDurationMs - (double) TAIL_MS);
        int tempoShiftTimeMs = params.tempoChanges() ? LEAD_IN_MS + (int) Math.round((endTime - LEAD_IN_MS) * 0.55) : -1;

        List<CatchDrop> drops = new ArrayList<>();
        List<BeatMarker> beats = new ArrayList<>();
        addCountdownBeat(beats, baseBpm);

        double currentTime = LEAD_IN_MS;
        int beatIndex = 0;
        int pauseBeats = 0;
        double curX = 0.5;
        int lastTime = -1000;
        int idx = 0;

        while (currentTime < endTime) {
            boolean afterShift = tempoShiftTimeMs > 0 && currentTime >= tempoShiftTimeMs;
            double beatMs = 60000.0 / (afterShift ? baseBpm * tempoMult : baseBpm);
            boolean downbeat = (beatIndex % 4 == 0);
            int beatTime = (int) Math.round(currentTime);
            beats.add(new BeatMarker(beatTime, downbeat));

            if (pauseBeats > 0) {
                pauseBeats--;
            } else if (beatIndex >= 4 && downbeat && trapChance > 0.0 && rng.nextDouble() < trapChance) {
                pauseBeats = 1;
            } else {
                double beatProb = downbeat ? Math.min(0.95, density + 0.16) : Math.min(0.90, density * 0.90);
                if (rng.nextDouble() < beatProb && (beatTime - lastTime) >= 210) {
                    curX = nextCatchX(rng, curX, lastTime < 0 ? 1000 : beatTime - lastTime);
                    lastTime = beatTime;
                    int pitch = PENTATONIC[(int) Math.clamp(Math.floor(curX * PENTATONIC.length), 0, PENTATONIC.length - 1)];
                    drops.add(new CatchDrop(idx++, curX, beatTime, false, pitch));
                }
                double offBeat = currentTime + beatMs * 0.5;
                int offTime = (int) Math.round(offBeat);
                if (offBeat < endTime - 160.0 && (offTime - lastTime) >= 210) {
                    double syncProb = syncRatio * Math.min(0.85, density * 0.80);
                    if (rng.nextDouble() < syncProb) {
                        curX = nextCatchX(rng, curX, offTime - lastTime);
                        lastTime = offTime;
                        int pitch = PENTATONIC[(int) Math.clamp(Math.floor(curX * PENTATONIC.length), 0, PENTATONIC.length - 1)];
                        drops.add(new CatchDrop(idx++, curX, offTime, true, pitch));
                    }
                }
            }
            currentTime += beatMs;
            beatIndex++;
        }

        if (drops.size() < 4) {
            drops.clear();
            int step = Math.max(450, (int) ((endTime - LEAD_IN_MS) / 6.0));
            for (int i = 0; i < 6; i++) {
                double x = 0.20 + (i % 5) * 0.15;
                int t = Math.min((int) endTime - 100, LEAD_IN_MS + i * step);
                drops.add(new CatchDrop(i, x, t, false, PENTATONIC[i % PENTATONIC.length]));
            }
        }

        int finalTime = drops.getLast().timeMs();
        return new CatchChart(seed, params, Collections.unmodifiableList(drops), Collections.unmodifiableList(beats),
                finalTime, Math.max(targetDurationMs, finalTime + TAIL_MS), tempoShiftTimeMs);
    }

    public static PulseChart generatePulse(long seed, Params params) {
        Random rng = new Random(seed ^ PULSE_SALT);
        double baseBpm = Math.clamp(params.bpm(), 40.0, 240.0);
        int targetDurationMs = Math.clamp(params.durationSec(), 8, 60) * 1000;
        double density = Math.clamp(params.noteDensity(), 0.2, 1.5);
        double syncRatio = Math.clamp(params.syncopationRatio(), 0.0, 1.0);
        double trapChance = Math.clamp(params.trapPauseChance(), 0.0, 0.6);
        double tempoMult = Math.clamp(params.tempoChangeMultiplier(), 0.75, 1.5);

        double endTime = Math.max(LEAD_IN_MS + 3000.0, targetDurationMs - (double) TAIL_MS);
        int tempoShiftTimeMs = params.tempoChanges() ? LEAD_IN_MS + (int) Math.round((endTime - LEAD_IN_MS) * 0.55) : -1;

        List<PulseBeat> hits = new ArrayList<>();
        List<BeatMarker> beats = new ArrayList<>();
        addCountdownBeat(beats, baseBpm);

        double currentTime = LEAD_IN_MS;
        int beatIndex = 0;
        int pauseBeats = 0;
        int lastTime = -1000;
        int idx = 0;

        while (currentTime < endTime) {
            boolean afterShift = tempoShiftTimeMs > 0 && currentTime >= tempoShiftTimeMs;
            double beatMs = 60000.0 / (afterShift ? baseBpm * tempoMult : baseBpm);
            boolean downbeat = (beatIndex % 4 == 0);
            int beatTime = (int) Math.round(currentTime);
            beats.add(new BeatMarker(beatTime, downbeat));

            if (pauseBeats > 0) {
                pauseBeats--;
            } else if (beatIndex >= 4 && downbeat && trapChance > 0.0 && rng.nextDouble() < trapChance) {
                pauseBeats = 1;
            } else {
                double beatProb = downbeat ? Math.min(0.95, density + 0.18) : Math.min(0.88, density * 0.85);
                if (rng.nextDouble() < beatProb && (beatTime - lastTime) >= 240) {
                    lastTime = beatTime;
                    hits.add(new PulseBeat(idx++, beatTime, false, PENTATONIC[beatIndex % PENTATONIC.length]));
                }
                double offBeat = currentTime + beatMs * 0.5;
                int offTime = (int) Math.round(offBeat);
                if (offBeat < endTime - 180.0 && (offTime - lastTime) >= 240) {
                    double syncProb = syncRatio * Math.min(0.75, density * 0.75);
                    if (rng.nextDouble() < syncProb) {
                        lastTime = offTime;
                        hits.add(new PulseBeat(idx++, offTime, true, PENTATONIC[(beatIndex + 2) % PENTATONIC.length]));
                    }
                }
            }
            currentTime += beatMs;
            beatIndex++;
        }

        if (hits.size() < 4) {
            hits.clear();
            int step = Math.max(450, (int) ((endTime - LEAD_IN_MS) / 6.0));
            for (int i = 0; i < 6; i++) {
                int t = Math.min((int) endTime - 100, LEAD_IN_MS + i * step);
                hits.add(new PulseBeat(i, t, false, PENTATONIC[i % PENTATONIC.length]));
            }
        }

        int finalTime = hits.getLast().timeMs();
        return new PulseChart(seed, params, Collections.unmodifiableList(hits), Collections.unmodifiableList(beats),
                finalTime, Math.max(targetDurationMs, finalTime + TAIL_MS), tempoShiftTimeMs);
    }

    private static double nextCatchX(Random rng, double curX, int dtMs) {
        double maxReach = Math.clamp((dtMs / 1000.0) * 0.65, 0.14, 0.44);
        double delta = (rng.nextDouble() * 2.0 - 1.0) * maxReach;
        if (Math.abs(delta) < 0.08) {
            delta = (curX > 0.5 ? -1.0 : 1.0) * (0.10 + rng.nextDouble() * 0.12);
        }
        return Math.clamp(curX + delta, 0.10, 0.90);
    }

    public static HitRating.EvalResult evaluatePiano(PianoChart chart, List<HitRating.NoteInput> rawInputs, HitRating.EvalConfig cfg) {
        List<PianoNote> notes = chart.notes();
        int laneCount = chart.params().laneCount();
        int maxTime = chart.totalDurationMs() + (int) Math.ceil(cfg.goodWindowMs()) + 250;
        List<HitRating.NoteInput> inputs = sanitizeInputs(rawInputs, 0, laneCount - 1, maxTime, Math.max(notes.size() * 3, 256));

        int[] lastPress = new int[laneCount];
        Arrays.fill(lastPress, Integer.MIN_VALUE / 2);
        boolean[] consumed = new boolean[notes.size()];
        List<TimelineHit> timeline = new ArrayList<>(notes.size() + inputs.size());
        int perfect = 0, good = 0, stray = 0;

        for (HitRating.NoteInput in : inputs) {
            int lane = in.target();
            int t = in.timeMs();
            if (t - lastPress[lane] < cfg.minPressIntervalMs()) continue;
            lastPress[lane] = t;

            int bestIdx = -1;
            double bestDelta = Double.MAX_VALUE;
            for (int i = 0; i < notes.size(); i++) {
                if (consumed[i]) continue;
                PianoNote note = notes.get(i);
                if (note.lane() != lane) continue;
                double delta = Math.abs(t - note.timeMs());
                if (delta <= cfg.goodWindowMs() && delta < bestDelta) {
                    bestDelta = delta;
                    bestIdx = i;
                }
                if (note.timeMs() - t > cfg.goodWindowMs()) break;
            }

            if (bestIdx >= 0) {
                consumed[bestIdx] = true;
                HitRating rating = bestDelta <= cfg.perfectWindowMs() ? HitRating.PERFECT : HitRating.GOOD;
                if (rating == HitRating.PERFECT) perfect++; else good++;
                timeline.add(new TimelineHit(notes.get(bestIdx).timeMs(), rating));
            } else {
                stray++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
            }
        }

        int unhit = 0;
        for (int i = 0; i < notes.size(); i++) {
            if (!consumed[i]) {
                unhit++;
                timeline.add(new TimelineHit(notes.get(i).timeMs(), HitRating.MISS));
            }
        }
        return finalizeResult(notes.size(), perfect, good, unhit, stray, timeline, cfg);
    }

    public static HitRating.EvalResult evaluateOsu(OsuChart chart, List<HitRating.NoteInput> rawInputs, HitRating.EvalConfig cfg) {
        List<OsuCircle> circles = chart.circles();
        int maxTime = chart.totalDurationMs() + (int) Math.ceil(cfg.goodWindowMs()) + 250;
        List<HitRating.NoteInput> inputs = sanitizeInputs(rawInputs, -1, circles.size() - 1, maxTime, Math.max(circles.size() * 3, 256));

        int lastPress = Integer.MIN_VALUE / 2;
        boolean[] consumed = new boolean[circles.size()];
        List<TimelineHit> timeline = new ArrayList<>(circles.size() + inputs.size());
        int perfect = 0, good = 0, stray = 0;

        for (HitRating.NoteInput in : inputs) {
            int idx = in.target();
            int t = in.timeMs();
            if (t - lastPress < cfg.minPressIntervalMs()) continue;
            lastPress = t;

            if (idx < 0 || idx >= circles.size() || consumed[idx]) {
                stray++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
                continue;
            }
            OsuCircle target = circles.get(idx);
            double delta = Math.abs(t - target.hitTimeMs());
            if (delta <= cfg.goodWindowMs()) {
                consumed[idx] = true;
                HitRating rating = delta <= cfg.perfectWindowMs() ? HitRating.PERFECT : HitRating.GOOD;
                if (rating == HitRating.PERFECT) perfect++; else good++;
                timeline.add(new TimelineHit(target.hitTimeMs(), rating));
            } else {
                stray++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
            }
        }

        int unhit = 0;
        for (int i = 0; i < circles.size(); i++) {
            if (!consumed[i]) {
                unhit++;
                timeline.add(new TimelineHit(circles.get(i).hitTimeMs(), HitRating.MISS));
            }
        }
        return finalizeResult(circles.size(), perfect, good, unhit, stray, timeline, cfg);
    }

    public static HitRating.EvalResult evaluateDuel(DuelChart chart, List<HitRating.NoteInput> rawInputs, HitRating.EvalConfig cfg) {
        List<DuelEvent> events = chart.events();
        int maxTime = chart.totalDurationMs() + (int) Math.ceil(cfg.goodWindowMs()) + 250;
        List<HitRating.NoteInput> inputs = sanitizeInputs(rawInputs, 0, DUEL_DIRS - 1, maxTime, Math.max(events.size() * 3, 256));

        int[] lastPress = new int[DUEL_DIRS];
        Arrays.fill(lastPress, Integer.MIN_VALUE / 2);
        boolean[] consumed = new boolean[events.size()];
        List<TimelineHit> timeline = new ArrayList<>(chart.attackCount() + inputs.size());
        int perfect = 0, good = 0, extraMiss = 0;

        for (HitRating.NoteInput in : inputs) {
            int dir = in.target();
            int t = in.timeMs();
            if (t - lastPress[dir] < cfg.minPressIntervalMs()) continue;
            lastPress[dir] = t;

            int bestIdx = -1;
            double bestDelta = Double.MAX_VALUE;
            for (int i = 0; i < events.size(); i++) {
                if (consumed[i]) continue;
                DuelEvent ev = events.get(i);
                if (ev.direction() != dir) continue;
                double delta = Math.abs(t - ev.timeMs());
                if (delta <= cfg.goodWindowMs() && delta < bestDelta) {
                    bestDelta = delta;
                    bestIdx = i;
                }
                if (ev.timeMs() - t > cfg.goodWindowMs()) break;
            }

            if (bestIdx >= 0) {
                consumed[bestIdx] = true;
                DuelEvent matched = events.get(bestIdx);
                if (matched.feint()) {
                    extraMiss++;
                    timeline.add(new TimelineHit(matched.timeMs(), HitRating.MISS));
                } else {
                    HitRating rating = bestDelta <= cfg.perfectWindowMs() ? HitRating.PERFECT : HitRating.GOOD;
                    if (rating == HitRating.PERFECT) perfect++; else good++;
                    timeline.add(new TimelineHit(matched.timeMs(), rating));
                }
            } else {
                extraMiss++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
            }
        }

        int unhit = 0;
        for (int i = 0; i < events.size(); i++) {
            if (!consumed[i] && !events.get(i).feint()) {
                unhit++;
                timeline.add(new TimelineHit(events.get(i).timeMs(), HitRating.MISS));
            }
        }
        return finalizeResult(chart.attackCount(), perfect, good, unhit, extraMiss, timeline, cfg);
    }

    public static HitRating.EvalResult evaluateCatch(CatchChart chart, List<HitRating.NoteInput> rawInputs, HitRating.EvalConfig cfg) {
        List<CatchDrop> drops = chart.drops();
        int maxTime = chart.totalDurationMs() + (int) Math.ceil(cfg.goodWindowMs()) + 250;
        List<HitRating.NoteInput> inputs = sanitizeInputs(rawInputs, 0, Math.max(0, drops.size() - 1), maxTime, Math.max(drops.size() * 2, 256));

        boolean[] consumed = new boolean[drops.size()];
        List<TimelineHit> timeline = new ArrayList<>(drops.size());
        int perfect = 0, good = 0, stray = 0;

        for (HitRating.NoteInput in : inputs) {
            int idx = in.target();
            int t = in.timeMs();
            if (idx < 0 || idx >= drops.size() || consumed[idx]) {
                continue;
            }
            CatchDrop drop = drops.get(idx);
            double delta = Math.abs(t - drop.timeMs());
            if (delta <= cfg.goodWindowMs()) {
                consumed[idx] = true;
                HitRating rating = delta <= cfg.perfectWindowMs() ? HitRating.PERFECT : HitRating.GOOD;
                if (rating == HitRating.PERFECT) perfect++; else good++;
                timeline.add(new TimelineHit(drop.timeMs(), rating));
            } else {
                stray++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
            }
        }

        int unhit = 0;
        for (int i = 0; i < drops.size(); i++) {
            if (!consumed[i]) {
                unhit++;
                timeline.add(new TimelineHit(drops.get(i).timeMs(), HitRating.MISS));
            }
        }
        return finalizeResult(drops.size(), perfect, good, unhit, stray, timeline, cfg);
    }

    public static HitRating.EvalResult evaluatePulse(PulseChart chart, List<HitRating.NoteInput> rawInputs, HitRating.EvalConfig cfg) {
        List<PulseBeat> hits = chart.beatsToHit();
        int maxTime = chart.totalDurationMs() + (int) Math.ceil(cfg.goodWindowMs()) + 250;
        List<HitRating.NoteInput> inputs = sanitizeInputs(rawInputs, 0, 0, maxTime, Math.max(hits.size() * 3, 256));

        int lastPress = Integer.MIN_VALUE / 2;
        boolean[] consumed = new boolean[hits.size()];
        List<TimelineHit> timeline = new ArrayList<>(hits.size() + inputs.size());
        int perfect = 0, good = 0, stray = 0;

        for (HitRating.NoteInput in : inputs) {
            int t = in.timeMs();
            if (t - lastPress < cfg.minPressIntervalMs()) continue;
            lastPress = t;

            int bestIdx = -1;
            double bestDelta = Double.MAX_VALUE;
            for (int i = 0; i < hits.size(); i++) {
                if (consumed[i]) continue;
                PulseBeat beat = hits.get(i);
                double delta = Math.abs(t - beat.timeMs());
                if (delta <= cfg.goodWindowMs() && delta < bestDelta) {
                    bestDelta = delta;
                    bestIdx = i;
                }
                if (beat.timeMs() - t > cfg.goodWindowMs()) break;
            }

            if (bestIdx >= 0) {
                consumed[bestIdx] = true;
                HitRating rating = bestDelta <= cfg.perfectWindowMs() ? HitRating.PERFECT : HitRating.GOOD;
                if (rating == HitRating.PERFECT) perfect++; else good++;
                timeline.add(new TimelineHit(hits.get(bestIdx).timeMs(), rating));
            } else {
                stray++;
                timeline.add(new TimelineHit(t, HitRating.MISS));
            }
        }

        int unhit = 0;
        for (int i = 0; i < hits.size(); i++) {
            if (!consumed[i]) {
                unhit++;
                timeline.add(new TimelineHit(hits.get(i).timeMs(), HitRating.MISS));
            }
        }
        return finalizeResult(hits.size(), perfect, good, unhit, stray, timeline, cfg);
    }

    private static List<HitRating.NoteInput> sanitizeInputs(
            List<HitRating.NoteInput> rawInputs, int minTarget, int maxTarget, int maxTime, int maxCount
    ) {
        List<HitRating.NoteInput> out = new ArrayList<>();
        if (rawInputs == null) return out;
        int limit = Math.min(rawInputs.size(), maxCount);
        for (int i = 0; i < limit; i++) {
            HitRating.NoteInput in = rawInputs.get(i);
            if (in == null) continue;
            if (in.target() < minTarget || in.target() > maxTarget) continue;
            if (in.timeMs() < 0 || in.timeMs() > maxTime) continue;
            out.add(in);
        }
        out.sort(Comparator.comparingInt(HitRating.NoteInput::timeMs));
        return out;
    }

    private static HitRating.EvalResult finalizeResult(
            int totalTargets, int perfect, int good, int unhit, int extraMiss,
            List<TimelineHit> timeline, HitRating.EvalConfig cfg
    ) {
        timeline.sort(Comparator.comparingInt(TimelineHit::timeMs));
        int combo = 0, maxCombo = 0;
        for (TimelineHit ev : timeline) {
            if (ev.rating() == HitRating.MISS) {
                combo = 0;
            } else if (++combo > maxCombo) {
                maxCombo = combo;
            }
        }

        int totalMisses = unhit + extraMiss;
        double weighted = perfect + good * 0.80;
        double accuracy = totalTargets > 0 ? Math.clamp((weighted - extraMiss * 0.25) / totalTargets, 0.0, 1.0) : 0.0;
        double comboRatio = totalTargets > 0 ? (double) maxCombo / totalTargets : 0.0;

        HitRating.Outcome outcome;
        if (totalTargets > 0 && totalMisses == 0 && (perfect + good) == totalTargets) {
            outcome = HitRating.Outcome.FULL_PERFECT;
        } else if (accuracy >= cfg.perfectAccuracyThreshold()
                && comboRatio >= cfg.perfectComboRatioThreshold()
                && totalMisses <= Math.max(1, totalTargets / 10)) {
            outcome = HitRating.Outcome.PERFECT;
        } else if (accuracy >= cfg.successAccuracyThreshold()) {
            outcome = HitRating.Outcome.SUCCESS;
        } else {
            outcome = HitRating.Outcome.FAIL;
        }

        double mult = Math.min(cfg.maxRewardMultiplier(), 1.0 + maxCombo * cfg.comboMultiplierStep());
        int xpLost = totalMisses * cfg.xpLossPerMiss();
        int xpGained = switch (outcome) {
            case FAIL -> 0;
            case SUCCESS -> (int) Math.round(cfg.baseCatchXp() * mult);
            case PERFECT -> (int) Math.round((cfg.baseCatchXp() + cfg.perfectBonusXp()) * mult);
            case FULL_PERFECT -> (int) Math.round((cfg.baseCatchXp() + cfg.perfectBonusXp() * 1.5) * mult);
        };

        return new HitRating.EvalResult(outcome, totalTargets, perfect, good, totalMisses, extraMiss, maxCombo, accuracy, mult, xpGained, xpLost);
    }

    private static void addCountdownBeat(List<BeatMarker> beats, double baseBpm) {
        int countdownBeat = (int) Math.round(LEAD_IN_MS - 60000.0 / baseBpm);
        if (countdownBeat >= 120) {
            beats.add(new BeatMarker(countdownBeat, true));
        }
    }

    private static int pickNextLane(Random rng, int lastLane, int direction, int offset, int activeLanes) {
        if (activeLanes <= 1) return offset;
        double roll = rng.nextDouble();
        if (roll < 0.52) {
            int candidate = lastLane + direction;
            if (candidate < offset || candidate >= offset + activeLanes) candidate = lastLane - direction;
            return Math.clamp(candidate, offset, offset + activeLanes - 1);
        }
        if (roll < 0.85) {
            int candidate = offset + rng.nextInt(activeLanes);
            if (candidate == lastLane) {
                candidate = offset + ((lastLane - offset + 1 + rng.nextInt(activeLanes - 1)) % activeLanes);
            }
            return candidate;
        }
        return lastLane;
    }

    private static int pickNextDuelDir(Random rng, int lastDir) {
        if (rng.nextDouble() < 0.78) {
            int candidate = rng.nextInt(DUEL_DIRS);
            return candidate == lastDir ? (lastDir + 1 + rng.nextInt(DUEL_DIRS - 1)) % DUEL_DIRS : candidate;
        }
        return lastDir;
    }

    private static double[] pickNextOsuPos(
            Random rng, double curX, double curY, double prevX, double prevY,
            double flowAngle, double maxDist, boolean newGroup
    ) {
        double maxD = Math.max(OSU_MIN_DIST + 0.03, maxDist);
        for (int attempt = 0; attempt < 28; attempt++) {
            double angle = (attempt < 10 && !newGroup)
                    ? flowAngle + (rng.nextDouble() * 2.0 - 1.0) * (0.65 + attempt * 0.14)
                    : rng.nextDouble() * Math.PI * 2.0;
            double dist = OSU_MIN_DIST + rng.nextDouble() * (maxD - OSU_MIN_DIST);
            double nx = curX + Math.cos(angle) * dist;
            double ny = curY + Math.sin(angle) * dist;
            if (nx < OSU_MIN_COORD || nx > OSU_MAX_COORD || ny < OSU_MIN_COORD || ny > OSU_MAX_COORD) continue;
            if (prevX >= 0.0 && Math.hypot(nx - prevX, ny - prevY) < OSU_MIN_DIST * 0.85 && attempt < 18) continue;
            return new double[]{nx, ny};
        }
        double toCenter = Math.atan2(0.5 - curY, 0.5 - curX);
        return new double[]{
                Math.clamp(curX + Math.cos(toCenter) * OSU_MIN_DIST, OSU_MIN_COORD, OSU_MAX_COORD),
                Math.clamp(curY + Math.sin(toCenter) * OSU_MIN_DIST, OSU_MIN_COORD, OSU_MAX_COORD)
        };
    }

    private static int lanePitch(int lane, int beatIndex) {
        int baseIdx = Math.clamp(lane, 0, PENTATONIC.length - 1);
        int phraseShift = ((beatIndex / 4) % 2 == 1) && (baseIdx + 2 < PENTATONIC.length) ? 1 : 0;
        return PENTATONIC[Math.min(PENTATONIC.length - 1, baseIdx + phraseShift)];
    }

    private static int duelPitch(int dir, int beatIndex) {
        int base = Math.clamp(dir, 0, 3);
        int shift = ((beatIndex / 4) % 2 == 1) ? 1 : 0;
        return DUEL_SCALE[Math.min(DUEL_SCALE.length - 1, base + shift)];
    }
}
