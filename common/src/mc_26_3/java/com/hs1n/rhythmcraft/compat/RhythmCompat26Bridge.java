package com.hs1n.rhythmcraft.compat;

import com.hs1n.rhythmcraft.mixin.BrewingStandAccessor;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.networking.NetworkManager;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.Collection;

final class RhythmCompat26Bridge {
    private RhythmCompat26Bridge() {}

    static <T extends CustomPacketPayload> void registerC2S(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkManager.NetworkReceiver<T> receiver
    ) {
        NetworkManager.registerC2S(type, codec, receiver);
    }

    static void registerRightClickBlock(BlockInteractHandler handler) {
        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl
                    && handler.handle(sp, sl, pos, hand)) {
                return EventResult.interruptTrue();
            }
            return EventResult.pass();
        });
    }

    static void triggerEnchantedItem(ServerPlayer player, ItemStack stack, int cost) {
        CriteriaTriggers.ENCHANTED_ITEM.trigger(player, stack, cost);
    }

    static void triggerFishingRodHooked(
            ServerPlayer player, ItemStack rodStack, FishingHook hook, Collection<ItemStack> items
    ) {
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rodStack, hook, items);
    }

    static void dropItem(ServerPlayer player, ItemStack stack) {
        player.drop(stack, false, Prediction.SERVER_ONLY);
    }

    static boolean isBrewableAndDoBrew(
            ServerLevel level, BlockPos pos, BrewingStandBlockEntity stand, NonNullList<ItemStack> items
    ) {
        BrewingStandAccessor acc = (BrewingStandAccessor) stand;
        if (acc.rhythmcraft$brewTime() > 0 && BrewingStandAccessor.rhythmcraft$isBrewable(level, stand)) {
            acc.rhythmcraft$setBrewTime(0);
            BrewingStandAccessor.rhythmcraft$doBrew(level, pos, stand);
            return true;
        }
        return false;
    }
}
