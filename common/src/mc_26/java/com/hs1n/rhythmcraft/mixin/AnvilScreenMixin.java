package com.hs1n.rhythmcraft.mixin;

import com.hs1n.heynightlib.util.AnvilGuard;
import com.hs1n.heynightlib.util.EnchantmentMergeAnalyzer;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {
    @ModifyConstant(method = "extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", constant = @Constant(intValue = 40))
    private int rhythmcraft$removeTooExpensiveLabel(int original) {
        return RhythmCraftConfig.get().forging.removeAnvilTooExpensive ? Integer.MAX_VALUE : original;
    }

    @Inject(method = "extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At("TAIL"))
    private void rhythmcraft$renderEnchantmentLossBanner(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        AnvilScreen self = (AnvilScreen) (Object) this;
        AnvilMenu menu = self.getMenu();
        if (menu == null) return;
        ItemStack left = menu.getSlot(0).getItem();
        ItemStack right = menu.getSlot(1).getItem();
        ItemStack result = menu.getSlot(AnvilMenu.RESULT_SLOT).getItem();
        if (left.isEmpty() || right.isEmpty() || result.isEmpty()) return;

        EnchantmentMergeAnalyzer.MergeAnalysis analysis = AnvilGuard.inspect(left, right, result);
        if (!analysis.hasLoss()) return;

        Font font = Minecraft.getInstance().font;
        Component banner = analysis.bannerWarning();
        int textW = font.width(banner);
        int boxW = Math.min(220, textW + 10);
        int boxX = (176 - boxW) / 2;
        int boxY = -18;
        g.fill(boxX, boxY, boxX + boxW, boxY + 14, 0xDD380A0A);
        g.outline(boxX, boxY, boxW, 14, 0xFFFF5555);
        g.text(font, banner, boxX + 5, boxY + 3, 0xFFFFD54F, true);
    }
}
