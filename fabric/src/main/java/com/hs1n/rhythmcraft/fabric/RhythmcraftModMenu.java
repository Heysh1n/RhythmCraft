package com.hs1n.rhythmcraft.fabric;

import com.hs1n.heynightlib.util.ModCompat;
import com.hs1n.rhythmcraft.config.RhythmConfigOpener;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public final class RhythmcraftModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        if (!ModCompat.isModLoaded("modmenu")) {
            return parent -> parent;
        }
        return RhythmConfigOpener::createOrNotify;
    }
}
