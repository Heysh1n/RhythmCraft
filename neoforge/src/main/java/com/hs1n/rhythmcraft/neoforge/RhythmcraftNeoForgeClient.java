package com.hs1n.rhythmcraft.neoforge;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.config.RhythmConfigOpener;
import com.hs1n.rhythmcraft.core.RhythmClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = Rhythmcraft.MOD_ID, dist = Dist.CLIENT)
public final class RhythmcraftNeoForgeClient {
    public RhythmcraftNeoForgeClient(ModContainer container) {
        RhythmClient.init();
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (modContainer, parent) -> RhythmConfigOpener.createOrNotify(parent));
    }
}
