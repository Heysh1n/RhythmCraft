package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.feature.forging.ForgingFeature;
import com.hs1n.rhythmcraft.feature.smelting.SmeltingFeature;
import com.hs1n.rhythmcraft.feature.trading.TradingFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void rhythmcraft$onResultSlotClick(int slotId, int buttonNum, ContainerInput input, Player player, CallbackInfo ci) {
        if (input == ContainerInput.CLONE || !(player instanceof ServerPlayer serverPlayer)) return;

        Object self = this;
        if (self instanceof AnvilMenu anvil && slotId == AnvilMenu.RESULT_SLOT) {
            if (RhythmCraftConfig.get().forging.enabled && ForgingFeature.tryStart(serverPlayer, anvil)) {
                ci.cancel();
            }
            return;
        }
        if (self instanceof AbstractFurnaceMenu furnace && slotId == AbstractFurnaceMenu.RESULT_SLOT) {
            if (RhythmCraftConfig.get().smelting.enabled && SmeltingFeature.tryStart(serverPlayer, furnace)) {
                ci.cancel();
            }
            return;
        }
        if (self instanceof MerchantMenu merchant && slotId == 2) {
            if (RhythmCraftConfig.get().trading.enabled && TradingFeature.tryStart(serverPlayer, merchant)) {
                ci.cancel();
            }
        }
    }
}
