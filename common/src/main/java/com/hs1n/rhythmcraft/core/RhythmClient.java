package com.hs1n.rhythmcraft.core;

import com.hs1n.rhythmcraft.config.RhythmConfigOpener;
import com.hs1n.rhythmcraft.core.catchgame.CatchScreen;
import com.hs1n.rhythmcraft.core.duel.DuelScreen;
import com.hs1n.rhythmcraft.core.osu.OsuScreen;
import com.hs1n.rhythmcraft.core.piano.PianoScreen;
import com.hs1n.rhythmcraft.core.pulse.PulseScreen;
import com.hs1n.rhythmcraft.network.RhythmPayloads;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;

public final class RhythmClient {
    private static RhythmScreenBase activeScreen;

    private RhythmClient() {}

    public static void init() {
        RhythmKeyBindings.register();

        ClientTickEvent.CLIENT_POST.register(mc -> {
            if (RhythmKeyBindings.consumeOpenConfig() && mc.gui.screen() == null) {
                RhythmConfigOpener.openFromKeybind(mc);
            }
        });

        NetworkManager.registerS2C(
                RhythmPayloads.StartSessionPayload.TYPE,
                RhythmPayloads.StartSessionPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.queue(() -> {
                    RhythmScreenBase screen = switch (RhythmMode.fromId(payload.modeId())) {
                        case PIANO, RANDOM -> new PianoScreen(payload);
                        case OSU -> new OsuScreen(payload);
                        case DUEL -> new DuelScreen(payload);
                        case CATCH -> new CatchScreen(payload);
                        case PULSE -> new PulseScreen(payload);
                    };
                    activeScreen = screen;
                    Minecraft.getInstance().gui.setScreen(screen);
                })
        );
        NetworkManager.registerS2C(
                RhythmPayloads.ServerAbortPayload.TYPE,
                RhythmPayloads.ServerAbortPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.queue(() -> {
                    if (activeScreen != null) {
                        activeScreen.handleServerAbort(payload.sessionId());
                    }
                })
        );
        NetworkManager.registerS2C(
                RhythmPayloads.SessionResultPayload.TYPE,
                RhythmPayloads.SessionResultPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.queue(() -> {
                    if (activeScreen != null) {
                        activeScreen.applyServerResult(payload);
                    }
                })
        );
    }

    public static void clearActiveScreen(RhythmScreenBase screen) {
        if (activeScreen == screen) {
            activeScreen = null;
        }
    }
}
