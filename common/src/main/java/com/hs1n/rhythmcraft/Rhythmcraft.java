package com.hs1n.rhythmcraft;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.feature.brewing.BrewingFeature;
import com.hs1n.rhythmcraft.feature.trading.TradingFeature;
import com.hs1n.rhythmcraft.network.RhythmNetworking;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Rhythmcraft {
    public static final String MOD_ID = "rhythmcraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private Rhythmcraft() {}

    public static void init() {
        RhythmCraftConfig.get();
        RhythmNetworking.registerCommon();

        TickEvent.SERVER_POST.register(RhythmSessionHub::tickServer);
        LifecycleEvent.SERVER_STOPPING.register(server -> {
            RhythmSessionHub.clearAll();
            TradingFeature.clearRuntimeState();
        });
        PlayerEvent.PLAYER_QUIT.register(RhythmSessionHub::onPlayerQuit);
        PlayerEvent.CHANGE_DIMENSION.register((player, oldLevel, newLevel) ->
                RhythmSessionHub.onPlayerChangeDimension(player));
        EntityEvent.LIVING_HURT.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player) {
                RhythmSessionHub.onPlayerDamaged(player);
            }
            return EventResult.pass();
        });
        EntityEvent.LIVING_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                RhythmSessionHub.onPlayerDeath(player);
            }
            return EventResult.pass();
        });
        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl
                    && BrewingFeature.tryStart(sp, sl, pos, hand)) {
                return EventResult.interruptTrue();
            }
            return EventResult.pass();
        });
        InteractionEvent.INTERACT_ENTITY.register((player, entity, hand) -> {
            if (player instanceof ServerPlayer sp && entity instanceof ZombieVillager zv
                    && TradingFeature.tryStartZombieCure(sp, zv, hand)) {
                return EventResult.interruptTrue();
            }
            return EventResult.pass();
        });
    }
}
