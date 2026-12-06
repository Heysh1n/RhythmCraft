package com.hs1n.rhythmcraft.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

@FunctionalInterface
public interface BlockInteractHandler {
    boolean handle(ServerPlayer player, ServerLevel level, BlockPos pos, InteractionHand hand);
}
