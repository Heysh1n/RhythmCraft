package com.hs1n.rhythmcraft.mixin;

import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AnvilMenu.class)
public interface AnvilMenuAccessor {
    @Accessor("cost") DataSlot rhythmcraft$cost();
    @Accessor("repairItemCountCost") int rhythmcraft$repairItemCountCost();

    default boolean rhythmcraft$onlyRenaming() {
        return false;
    }
}
