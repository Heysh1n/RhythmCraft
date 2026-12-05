package com.hs1n.rhythmcraft.mixin;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin {
    @ModifyConstant(method = "createResult()V", constant = @Constant(intValue = 40, ordinal = 2))
    private int rhythmcraft$removeTooExpensiveLimit(int original) {
        return RhythmCraftConfig.get().forging.removeAnvilTooExpensive ? Integer.MAX_VALUE : original;
    }
}
