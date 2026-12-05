package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.feature.fishing.FishingSessionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin {
    @Shadow private int nibble;
    @Shadow private Entity hookedIn;
    @Shadow @Final private int luck;

    @Inject(method = "retrieve(Lnet/minecraft/world/item/ItemStack;)I", at = @At("HEAD"), cancellable = true)
    private void rhythmcraft$onRetrieve(ItemStack rodStack, CallbackInfoReturnable<Integer> cir) {
        FishingHook self = (FishingHook) (Object) this;
        if (self.level().isClientSide()) return;

        if (FishingSessionManager.isHookActive(self)) {
            FishingSessionManager.abortForHook(self, "rhythmcraft.fishing.abort.recast");
            cir.setReturnValue(0);
            return;
        }
        if (!RhythmCraftConfig.get().fishing.enabled) return;
        if (hookedIn != null || nibble <= 0) return;

        if (FishingSessionManager.tryStartMinigame(self, rodStack, nibble, luck, false)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "catchingFish(Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), cancellable = true)
    private void rhythmcraft$holdBiteDuringSession(BlockPos pos, CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (FishingSessionManager.isHookActive(self)) {
            nibble = Math.max(nibble, 10);
            Vec3 anchor = FishingSessionManager.hookAnchorPos(self);
            if (anchor != null) {
                self.setPos(anchor.x, anchor.y, anchor.z);
                self.setDeltaMovement(Vec3.ZERO);
            }
            ci.cancel();
        }
    }

    @Inject(method = "catchingFish(Lnet/minecraft/core/BlockPos;)V", at = @At("TAIL"))
    private void rhythmcraft$autoStartOnBite(BlockPos pos, CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (!self.level().isClientSide() && nibble > 0 && hookedIn == null && RhythmCraftConfig.get().fishing.enabled) {
            FishingSessionManager.tryAutoStartOnBite(self, nibble, luck, false);
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void rhythmcraft$anchorHookDuringSession(CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (self.level().isClientSide() || !FishingSessionManager.isHookActive(self)) return;
        nibble = Math.max(nibble, 10);
        Vec3 anchor = FishingSessionManager.hookAnchorPos(self);
        if (anchor != null) {
            self.setPos(anchor.x, anchor.y, anchor.z);
            self.setDeltaMovement(Vec3.ZERO);
        }
    }
}
