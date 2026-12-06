package com.hs1n.rhythmcraft.network;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class RhythmPayloads {
    private static final int MAX_ENCODED_INPUTS = 1024;

    private RhythmPayloads() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, path);
    }

    public record StartSessionPayload(
            long sessionId,
            int featureOrdinal,
            long seed,
            String modeId,
            double modeExtraParam,
            String subtitleKey,
            int accentColor,
            String timbreName,
            RhythmPattern.Params patternParams,
            double perfectWindowMs,
            double goodWindowMs,
            double comboMultiplierStep,
            double maxRewardMultiplier,
            int xpLossPerMiss,
            int baseCatchXp,
            int perfectBonusXp,
            int noteScrollTimeMs,
            int countdownMs,
            long serverStartTimeMs,
            String catchPreviewId
    ) implements CustomPacketPayload {
        public StartSessionPayload(
                long sessionId,
                int featureOrdinal,
                long seed,
                String modeId,
                double modeExtraParam,
                String subtitleKey,
                int accentColor,
                String timbreName,
                RhythmPattern.Params patternParams,
                double perfectWindowMs,
                double goodWindowMs,
                double comboMultiplierStep,
                double maxRewardMultiplier,
                int xpLossPerMiss,
                int baseCatchXp,
                int perfectBonusXp,
                int noteScrollTimeMs,
                int countdownMs,
                long serverStartTimeMs
        ) {
            this(sessionId, featureOrdinal, seed, modeId, modeExtraParam, subtitleKey, accentColor, timbreName,
                    patternParams, perfectWindowMs, goodWindowMs, comboMultiplierStep, maxRewardMultiplier,
                    xpLossPerMiss, baseCatchXp, perfectBonusXp, noteScrollTimeMs, countdownMs, serverStartTimeMs, "");
        }

        public static final Type<StartSessionPayload> TYPE = new Type<>(id("session_start"));

        public static final StreamCodec<FriendlyByteBuf, StartSessionPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.sessionId);
                    buf.writeVarInt(p.featureOrdinal);
                    buf.writeLong(p.seed);
                    buf.writeUtf(p.modeId == null ? "piano" : p.modeId, 32);
                    buf.writeDouble(p.modeExtraParam);
                    buf.writeUtf(p.subtitleKey == null ? "" : p.subtitleKey, 128);
                    buf.writeInt(p.accentColor);
                    buf.writeUtf(p.timbreName == null ? "harp" : p.timbreName, 64);

                    RhythmPattern.Params pp = p.patternParams;
                    buf.writeDouble(pp.bpm());
                    buf.writeVarInt(pp.durationSec());
                    buf.writeDouble(pp.noteDensity());
                    buf.writeDouble(pp.syncopationRatio());
                    buf.writeBoolean(pp.tempoChanges());
                    buf.writeDouble(pp.tempoChangeMultiplier());
                    buf.writeDouble(pp.trapPauseChance());
                    buf.writeVarInt(pp.laneCount());
                    buf.writeVarInt(pp.activeLanes());

                    buf.writeDouble(p.perfectWindowMs);
                    buf.writeDouble(p.goodWindowMs);
                    buf.writeDouble(p.comboMultiplierStep);
                    buf.writeDouble(p.maxRewardMultiplier);
                    buf.writeVarInt(p.xpLossPerMiss);
                    buf.writeVarInt(p.baseCatchXp);
                    buf.writeVarInt(p.perfectBonusXp);
                    buf.writeVarInt(p.noteScrollTimeMs);
                    buf.writeVarInt(p.countdownMs);
                    buf.writeLong(p.serverStartTimeMs);
                    buf.writeUtf(p.catchPreviewId == null ? "" : p.catchPreviewId, 32);
                },
                buf -> {
                    long sessionId = buf.readLong();
                    int featureOrdinal = buf.readVarInt();
                    long seed = buf.readLong();
                    String modeId = buf.readUtf(32);
                    double modeExtraParam = buf.readDouble();
                    String subtitleKey = buf.readUtf(128);
                    int accentColor = buf.readInt();
                    String timbreName = buf.readUtf(64);
                    RhythmPattern.Params pp = new RhythmPattern.Params(
                            buf.readDouble(), buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                            buf.readBoolean(), buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readVarInt()
                    );
                    return new StartSessionPayload(
                            sessionId, featureOrdinal, seed, modeId, modeExtraParam, subtitleKey, accentColor, timbreName, pp,
                            buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                            buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                            buf.readVarInt(), buf.readVarInt(), buf.readLong(),
                            buf.readUtf(32)
                    );
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record FinishSessionPayload(
            long sessionId,
            int featureOrdinal,
            int clientElapsedMs,
            List<HitRating.NoteInput> inputs
    ) implements CustomPacketPayload {
        public static final Type<FinishSessionPayload> TYPE = new Type<>(id("session_finish"));

        public static final StreamCodec<FriendlyByteBuf, FinishSessionPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.sessionId);
                    buf.writeVarInt(p.featureOrdinal);
                    buf.writeVarInt(p.clientElapsedMs);
                    int count = Math.min(p.inputs.size(), MAX_ENCODED_INPUTS);
                    buf.writeVarInt(count);
                    for (int i = 0; i < count; i++) {
                        HitRating.NoteInput in = p.inputs.get(i);
                        buf.writeVarInt(in.target());
                        buf.writeVarInt(in.timeMs());
                    }
                },
                buf -> {
                    long sessionId = buf.readLong();
                    int featureOrdinal = buf.readVarInt();
                    int elapsed = buf.readVarInt();
                    int count = Math.clamp(buf.readVarInt(), 0, MAX_ENCODED_INPUTS);
                    List<HitRating.NoteInput> list = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        if (buf.readableBytes() < 2) break;
                        list.add(new HitRating.NoteInput(buf.readVarInt(), buf.readVarInt()));
                    }
                    return new FinishSessionPayload(sessionId, featureOrdinal, elapsed, list);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ClientAbortPayload(long sessionId, int featureOrdinal) implements CustomPacketPayload {
        public static final Type<ClientAbortPayload> TYPE = new Type<>(id("session_abort_c2s"));

        public static final StreamCodec<FriendlyByteBuf, ClientAbortPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.sessionId);
                    buf.writeVarInt(p.featureOrdinal);
                },
                buf -> new ClientAbortPayload(buf.readLong(), buf.readVarInt())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ServerAbortPayload(long sessionId, int featureOrdinal, String reasonKey) implements CustomPacketPayload {
        public static final Type<ServerAbortPayload> TYPE = new Type<>(id("session_abort_s2c"));

        public static final StreamCodec<FriendlyByteBuf, ServerAbortPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.sessionId);
                    buf.writeVarInt(p.featureOrdinal);
                    buf.writeUtf(p.reasonKey == null ? "" : p.reasonKey, 128);
                },
                buf -> new ServerAbortPayload(buf.readLong(), buf.readVarInt(), buf.readUtf(128))
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SessionResultPayload(
            long sessionId,
            int featureOrdinal,
            int outcomeOrdinal,
            int totalTargets,
            int perfectCount,
            int goodCount,
            int missCount,
            int maxCombo,
            double accuracy,
            double rewardMultiplier,
            int xpGained,
            int xpLost,
            String summaryText,
            boolean bonusTriggered
    ) implements CustomPacketPayload {
        public static final Type<SessionResultPayload> TYPE = new Type<>(id("session_result"));

        public static final StreamCodec<FriendlyByteBuf, SessionResultPayload> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.sessionId);
                    buf.writeVarInt(p.featureOrdinal);
                    buf.writeVarInt(p.outcomeOrdinal);
                    buf.writeVarInt(p.totalTargets);
                    buf.writeVarInt(p.perfectCount);
                    buf.writeVarInt(p.goodCount);
                    buf.writeVarInt(p.missCount);
                    buf.writeVarInt(p.maxCombo);
                    buf.writeDouble(p.accuracy);
                    buf.writeDouble(p.rewardMultiplier);
                    buf.writeVarInt(p.xpGained);
                    buf.writeVarInt(p.xpLost);
                    buf.writeUtf(p.summaryText == null ? "" : (p.summaryText.length() > 384 ? p.summaryText.substring(0, 381) + "..." : p.summaryText), 384);
                    buf.writeBoolean(p.bonusTriggered);
                },
                buf -> new SessionResultPayload(
                        buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readVarInt(),
                        buf.readUtf(384), buf.readBoolean()
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
