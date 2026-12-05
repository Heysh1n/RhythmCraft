package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {
    @ModifyConstant(method = "extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", constant = @Constant(intValue = 40))
    private int rhythmcraft$removeTooExpensiveLabel(int original) {
        return RhythmCraftConfig.get().forging.removeAnvilTooExpensive ? Integer.MAX_VALUE : original;
    }
}
