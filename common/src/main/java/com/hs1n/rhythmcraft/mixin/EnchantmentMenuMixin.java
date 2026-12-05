package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.feature.enchanting.EnchantingFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin {
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void rhythmcraft$onEnchantClick(Player player, int buttonId, CallbackInfoReturnable<Boolean> cir) {
        if (!RhythmCraftConfig.get().enchanting.enabled) return;
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (EnchantingFeature.tryStart(serverPlayer, (EnchantmentMenu) (Object) this, buttonId)) {
            cir.setReturnValue(true);
        }
    }
}
