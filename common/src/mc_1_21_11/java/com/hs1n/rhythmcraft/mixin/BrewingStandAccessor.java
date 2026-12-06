package com.hs1n.rhythmcraft.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BrewingStandBlockEntity.class)
public interface BrewingStandAccessor {
    @Accessor("brewTime") int rhythmcraft$brewTime();
    @Accessor("brewTime") void rhythmcraft$setBrewTime(int value);
    @Accessor("items") NonNullList<ItemStack> rhythmcraft$items();

    @Invoker("isBrewable")
    static boolean rhythmcraft$isBrewable(PotionBrewing potionBrewing, NonNullList<ItemStack> items) {
        throw new AssertionError();
    }

    @Invoker("doBrew")
    static void rhythmcraft$doBrew(Level level, BlockPos pos, NonNullList<ItemStack> items) {
        throw new AssertionError();
    }
}
