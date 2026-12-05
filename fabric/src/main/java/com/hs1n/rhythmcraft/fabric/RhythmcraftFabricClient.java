package com.hs1n.rhythmcraft.fabric;

import com.hs1n.rhythmcraft.core.RhythmClient;
import net.fabricmc.api.ClientModInitializer;

public final class RhythmcraftFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        RhythmClient.init();
    }
}
