package com.hs1n.rhythmcraft.compat;

import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.mixin.BrewingStandAccessor;
import com.hs1n.rhythmcraft.mixin.BrushableBlockEntityAccessor;
import com.hs1n.rhythmcraft.mixin.ZombieVillagerAccessor;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.networking.NetworkManager;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class RhythmCompat {
    private RhythmCompat() {}

    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Rhythmcraft.MOD_ID, path));
    }

    public static <T extends CustomPacketPayload> void registerC2S(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkManager.NetworkReceiver<T> receiver
    ) {
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, type, codec, receiver);
    }

    public static void registerRightClickBlock(BlockInteractHandler handler) {
        InteractionEvent.RIGHT_CLICK_BLOCK.register((player, hand, pos, face) -> {
            if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl
                    && handler.handle(sp, sl, pos, hand)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    public static void registerInteractEntity(EntityInteractHandler handler) {
        InteractionEvent.INTERACT_ENTITY.register((player, entity, hand) -> {
            if (player instanceof ServerPlayer sp && handler.handle(sp, entity, hand)) {
                return EventResult.interruptTrue();
            }
            return EventResult.pass();
        });
    }

    public static void triggerEnchantedItem(ServerPlayer player, ItemStack stack, int cost) {
        CriteriaTriggers.ENCHANTED_ITEM.trigger(player, stack, cost);
    }

    public static void triggerFishingRodHooked(
            ServerPlayer player, ItemStack rodStack, FishingHook hook, Collection<ItemStack> items
    ) {
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rodStack, hook, items);
    }

    public static void dropItem(ServerPlayer player, ItemStack stack) {
        player.drop(stack, false);
    }

    public static void sendOverlay(ServerPlayer player, Component message) {
        if (player != null && message != null) {
            player.displayClientMessage(message, true);
        }
    }

    public static boolean hasEntityTag(Entity entity, String tag) {
        return entity != null && tag != null && entity.getTags().contains(tag);
    }

    public static int getSelectedSlot(Inventory inventory) {
        return inventory.getSelectedSlot();
    }

    public static void onCraftedBy(ItemStack stack, ServerPlayer player, int count) {
        stack.onCraftedBy(player, count);
    }

    public static Item findItemById(String rawId) {
        if (rawId == null || rawId.isBlank()) return null;
        Identifier id = Identifier.tryParse(rawId.trim());
        if (id == null) return null;
        return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    public static boolean isBrewableAndDoBrew(
            ServerLevel level, BlockPos pos, BrewingStandBlockEntity stand, NonNullList<ItemStack> items
    ) {
        BrewingStandAccessor acc = (BrewingStandAccessor) stand;
        if (acc.rhythmcraft$brewTime() > 0 && BrewingStandAccessor.rhythmcraft$isBrewable(level.potionBrewing(), items)) {
            acc.rhythmcraft$setBrewTime(0);
            BrewingStandAccessor.rhythmcraft$doBrew(level, pos, items);
            return true;
        }
        return false;
    }

    public static void setUpgradedPotionContents(
            ItemStack stack, PotionContents contents, List<MobEffectInstance> upgraded
    ) {
        Optional<String> preservedName = contents.customName()
                .or(() -> contents.potion().map(p -> p.value().name()));
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(
                Optional.empty(),
                Optional.of(contents.getColor()),
                upgraded,
                preservedName
        ));
    }

    public static SoundEvent itemBreakSound() {
        return SoundEvents.ITEM_BREAK.value();
    }

    public static Holder<Enchantment> enchantmentHolder(EnchantmentInstance inst) {
        return inst.enchantment();
    }

    public static int enchantmentLevel(EnchantmentInstance inst) {
        return inst.level();
    }

    public static IdMap<Holder<Enchantment>> enchantmentHolderIdMap(RegistryAccess access) {
        return access.lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
    }

    public static void unpackBrushableLoot(
            BrushableBlockEntity be, ServerLevel level, ServerPlayer player, ItemStack brush
    ) {
        ((BrushableBlockEntityAccessor) be).rhythmcraft$unpackLootTable(level, player, brush);
    }

    public static void completeBrushable(
            BrushableBlockEntity be, ServerLevel level, ServerPlayer player, ItemStack brush
    ) {
        ((BrushableBlockEntityAccessor) be).rhythmcraft$brushingCompleted(level, player, brush);
    }

    public static boolean isVillager(Object obj) {
        return obj instanceof Villager;
    }

    public static boolean isZombieVillager(Object obj) {
        return obj instanceof ZombieVillager;
    }

    public static boolean isZombieVillagerConverting(LivingEntity entity) {
        return entity instanceof ZombieVillager zv && zv.isConverting();
    }

    public static void startZombieVillagerConverting(LivingEntity entity, UUID starter, int conversionTicks) {
        if (entity instanceof ZombieVillager zv) {
            ((ZombieVillagerAccessor) zv).rhythmcraft$startConverting(starter, conversionTicks);
        }
    }

    public static void addVillagerNegativeGossip(Entity entity, UUID playerId, int amount) {
        if (entity instanceof Villager villager) {
            villager.getGossips().add(playerId, GossipType.MINOR_NEGATIVE, amount);
        }
    }

    public static MerchantOffers getVillagerOffers(Entity entity) {
        if (entity instanceof Villager villager) {
            return villager.getOffers();
        }
        return null;
    }
}
