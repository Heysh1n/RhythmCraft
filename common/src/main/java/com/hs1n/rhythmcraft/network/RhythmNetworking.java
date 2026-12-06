package com.hs1n.rhythmcraft.network;

import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class RhythmNetworking {
    private RhythmNetworking() {}

    public static void registerCommon() {
        RhythmCompat.registerC2S(
                RhythmPayloads.FinishSessionPayload.TYPE,
                RhythmPayloads.FinishSessionPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.queue(() -> {
                    if (ctx.getPlayer() instanceof ServerPlayer player) {
                        RhythmSessionHub.handleFinish(player, payload);
                    }
                })
        );
        RhythmCompat.registerC2S(
                RhythmPayloads.ClientAbortPayload.TYPE,
                RhythmPayloads.ClientAbortPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.queue(() -> {
                    if (ctx.getPlayer() instanceof ServerPlayer player) {
                        RhythmSessionHub.handleAbort(player, payload);
                    }
                })
        );

        if (Platform.getEnvironment() == Env.SERVER) {
            NetworkManager.registerS2CPayloadType(RhythmPayloads.StartSessionPayload.TYPE, RhythmPayloads.StartSessionPayload.STREAM_CODEC);
            NetworkManager.registerS2CPayloadType(RhythmPayloads.ServerAbortPayload.TYPE, RhythmPayloads.ServerAbortPayload.STREAM_CODEC);
            NetworkManager.registerS2CPayloadType(RhythmPayloads.SessionResultPayload.TYPE, RhythmPayloads.SessionResultPayload.STREAM_CODEC);
        }
    }

    public static void sendFinish(long sessionId, int featureOrdinal, int elapsedMs, List<HitRating.NoteInput> inputs) {
        NetworkManager.sendToServer(new RhythmPayloads.FinishSessionPayload(sessionId, featureOrdinal, elapsedMs, inputs));
    }

    public static void sendAbort(long sessionId, int featureOrdinal) {
        NetworkManager.sendToServer(new RhythmPayloads.ClientAbortPayload(sessionId, featureOrdinal));
    }
}
