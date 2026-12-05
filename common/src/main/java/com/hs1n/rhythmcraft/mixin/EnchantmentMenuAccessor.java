package com.hs1n.rhythmcraft.mixin;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(EnchantmentMenu.class)
public interface EnchantmentMenuAccessor {
    @Accessor("enchantSlots") Container rhythmcraft$enchantSlots();
    @Accessor("access") ContainerLevelAccess rhythmcraft$access();

    @Invoker("getEnchantmentList")
    List<EnchantmentInstance> rhythmcraft$getEnchantmentList(
            RegistryAccess registryAccess, ItemStack stack, int slot, int cost);
}
