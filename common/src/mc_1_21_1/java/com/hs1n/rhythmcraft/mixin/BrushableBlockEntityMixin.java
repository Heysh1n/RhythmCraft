package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.feature.archaeology.ArchaeologyFeature;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BrushableBlockEntity.class)
public abstract class BrushableBlockEntityMixin {
    @Inject(method = "brush", at = @At("HEAD"), cancellable = true)
    private void rhythmcraft$onBrush(long gameTime, Player entity, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (!RhythmCraftConfig.get().archaeology.enabled) return;
        if (!(entity instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        ItemStack brushStack = player.getUseItem();
        if (brushStack.isEmpty()) {
            brushStack = player.getMainHandItem();
        }
        if (ArchaeologyFeature.tryStart(player, level, (BrushableBlockEntity) (Object) this, direction, brushStack)) {
            cir.setReturnValue(false);
        }
    }
}
