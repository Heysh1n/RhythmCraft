package com.hs1n.rhythmcraft.fabric;

import com.hs1n.rhythmcraft.Rhythmcraft;
import net.fabricmc.api.ModInitializer;

public final class RhythmcraftFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Rhythmcraft.init();
    }
}
