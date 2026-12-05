package com.hs1n.rhythmcraft.mixin;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BrushableBlockEntity.class)
public interface BrushableBlockEntityAccessor {
    @Accessor("brushCount") int rhythmcraft$brushCount();
    @Accessor("item") ItemStack rhythmcraft$item();
    @Accessor("item") void rhythmcraft$setItem(ItemStack stack);
    @Accessor("hitDirection") void rhythmcraft$setHitDirection(Direction dir);
    @Accessor("lootTable") ResourceKey<LootTable> rhythmcraft$lootTable();
    @Accessor("lootTable") void rhythmcraft$setLootTable(ResourceKey<LootTable> table);

    @Invoker("unpackLootTable")
    void rhythmcraft$unpackLootTable(ServerLevel level, LivingEntity entity, ItemInstance brush);

    @Invoker("brushingCompleted")
    void rhythmcraft$brushingCompleted(ServerLevel level, LivingEntity entity, ItemStack brush);
}
