package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.feature.trading.TradingFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerMixin {
    @Inject(method = "updateSpecialPrices", at = @At("TAIL"))
    private void rhythmcraft$applyCustomTradePricing(Player player, CallbackInfo ci) {
        TradingFeature.applyCustomPricing((Villager) (Object) this, player);
    }

    @Inject(method = "onReputationEventFrom", at = @At("TAIL"))
    private void rhythmcraft$onZombieVillagerCured(ReputationEventType type, Entity entity, CallbackInfo ci) {
        if (type == ReputationEventType.ZOMBIE_VILLAGER_CURED && entity instanceof ServerPlayer sp) {
            TradingFeature.onVillagerCured((Villager) (Object) this, sp);
        }
    }
}
