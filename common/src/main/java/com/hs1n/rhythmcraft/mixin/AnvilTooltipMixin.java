package com.hs1n.rhythmcraft.mixin;

import com.hs1n.heynightlib.util.AnvilGuard;
import com.hs1n.heynightlib.util.EnchantmentMergeAnalyzer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(AbstractContainerScreen.class)
public abstract class AnvilTooltipMixin {
    @Shadow
    protected Slot hoveredSlot;

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true)
    private void rhythmcraft$appendAnvilLossTooltip(ItemStack stack, CallbackInfoReturnable<List<Component>> cir) {
        if (!((Object) this instanceof AnvilScreen anvil)) return;
        if (this.hoveredSlot == null || this.hoveredSlot.index != AnvilMenu.RESULT_SLOT) return;

        AnvilMenu menu = anvil.getMenu();
        if (menu == null) return;
        ItemStack left = menu.getSlot(0).getItem();
        ItemStack right = menu.getSlot(1).getItem();
        if (left.isEmpty() || right.isEmpty() || stack == null || stack.isEmpty()) return;

        EnchantmentMergeAnalyzer.MergeAnalysis analysis = AnvilGuard.inspect(left, right, stack);
        if (!analysis.hasLoss()) return;

        List<Component> original = cir.getReturnValue();
        List<Component> updated = new ArrayList<>(original != null ? original : List.of());
        updated.add(Component.empty());
        updated.addAll(analysis.tooltipWarningLines());
        cir.setReturnValue(updated);
    }
}
