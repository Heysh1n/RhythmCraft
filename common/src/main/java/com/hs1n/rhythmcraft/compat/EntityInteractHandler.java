package com.hs1n.rhythmcraft.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

@FunctionalInterface
public interface EntityInteractHandler {
    boolean handle(ServerPlayer player, Entity entity, InteractionHand hand);
}
