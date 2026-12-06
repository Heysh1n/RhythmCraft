package com.hs1n.rhythmcraft.feature.fishing;

import com.hs1n.heynightlib.util.ModCompat;
import com.hs1n.rhythmcraft.Rhythmcraft;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmMode;
import com.hs1n.rhythmcraft.core.RhythmPattern;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class FishingLoot {
    private static final String LIFE_XP_MOD_ID = "life_xp_challenge";

    private static final Set<String> LIFE_XP_RARE_ITEMS = Set.of(
            "life_bottle", "dynamic_xp_bottle", "shield_core"
    );

    private static final Set<Item> JUNK_ITEMS = Set.of(
            Items.LILY_PAD, Items.BOWL, Items.FISHING_ROD, Items.LEATHER, Items.LEATHER_BOOTS,
            Items.ROTTEN_FLESH, Items.STICK, Items.STRING, Items.POTION, Items.BONE,
            Items.INK_SAC, Items.TRIPWIRE_HOOK, Items.BAMBOO
    );

    private FishingLoot() {}

    public static List<ItemStack> rollLoot(
            ServerLevel level, FishingHook hook, ItemStack rodStack,
            float effectiveLuck, ResourceKey<LootTable> tableKey
    ) {
        try {
            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, hook.position())
                    .withParameter(LootContextParams.TOOL, rodStack.copy())
                    .withParameter(LootContextParams.THIS_ENTITY, hook)
                    .withLuck(effectiveLuck)
                    .create(LootContextParamSets.FISHING);

            LootTable table = level.getServer().reloadableRegistries().getLootTable(tableKey);
            List<ItemStack> rolled = table.getRandomItems(params);
            if (rolled == null || rolled.isEmpty()) return Collections.emptyList();
            List<ItemStack> copy = new ArrayList<>(rolled.size());
            for (ItemStack s : rolled) {
                if (!s.isEmpty()) copy.add(s.copy());
            }
            return copy;
        } catch (Exception e) {
            Rhythmcraft.LOGGER.warn("Failed to roll fishing loot table {}", tableKey, e);
            return Collections.emptyList();
        }
    }

    public static FishingTier classifyTier(List<ItemStack> loot) {
        if (loot == null || loot.isEmpty()) return FishingTier.COMMON_FISH;
        FishingTier best = FishingTier.JUNK;
        boolean matched = false;
        for (ItemStack stack : loot) {
            if (stack.isEmpty()) continue;
            FishingTier t = classifyStack(stack);
            if (!matched || t.ordinal() > best.ordinal()) {
                best = t;
                matched = true;
            }
        }
        return matched ? best : FishingTier.COMMON_FISH;
    }

    private static FishingTier classifyStack(ItemStack stack) {
        Item item = stack.getItem();
        if (ModCompat.isModLoaded(LIFE_XP_MOD_ID)) {
            Identifier key = BuiltInRegistries.ITEM.getKey(item);
            if (LIFE_XP_MOD_ID.equals(key.getNamespace()) && LIFE_XP_RARE_ITEMS.contains(key.getPath())) {
                return FishingTier.RARE;
            }
        }
        if (item == Items.ENCHANTED_BOOK || item == Items.NAUTILUS_SHELL) {
            return FishingTier.RARE;
        }
        ItemEnchantments enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (!enchants.isEmpty() || item == Items.NAME_TAG || item == Items.SADDLE || item == Items.BOW) {
            return FishingTier.TREASURE;
        }
        if (stack.is(ItemTags.FISHES)) {
            return FishingTier.COMMON_FISH;
        }
        if (JUNK_ITEMS.contains(item)) {
            return FishingTier.JUNK;
        }
        return FishingTier.COMMON_FISH;
    }

    public static FishingCatchPreview detectCatchPreview(List<ItemStack> loot, FishingTier tier) {
        FishingTier resolved = tier != null ? tier : classifyTier(loot);
        return switch (resolved) {
            case TREASURE, RARE -> FishingCatchPreview.TREASURE;
            case JUNK -> FishingCatchPreview.JUNK;
            case COMMON_FISH -> {
                if (loot != null) {
                    for (ItemStack stack : loot) {
                        if (!stack.isEmpty() && stack.getItem() == Items.SALMON) {
                            yield FishingCatchPreview.FISH_SALMON;
                        }
                    }
                }
                yield FishingCatchPreview.FISH_TROUT;
            }
        };
    }

    public static String detectEnvironment(ServerLevel level, BlockPos pos) {
        Holder<Biome> biome = level.getBiome(pos);
        if ((!level.canSeeSky(pos.above()) && pos.getY() < 55)
                || biome.is(Biomes.DRIPSTONE_CAVES) || biome.is(Biomes.LUSH_CAVES)) {
            return "cave";
        }
        if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) return "swamp";
        if (biome.is(Biomes.WARM_OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN)
                || biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(BiomeTags.IS_JUNGLE)) {
            return "warm_water";
        }
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN)) return "ocean";
        if (biome.is(BiomeTags.IS_RIVER)) return "river";
        return "default";
    }

    public static void spawnAwardedItems(ServerPlayer player, ServerLevel level, FishingHook hook,
                                         ItemStack rodStack, List<ItemStack> awarded) {
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rodStack, hook, awarded);
        for (ItemStack stack : awarded) {
            ItemEntity entity = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), stack);
            double dx = player.getX() - hook.getX();
            double dy = player.getY() - hook.getY();
            double dz = player.getZ() - hook.getZ();
            entity.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
            level.addFreshEntity(entity);
            if (stack.is(ItemTags.FISHES)) {
                player.awardStat(Stats.FISH_CAUGHT, 1);
            }
        }
    }

    public static void deliverVanillaCatch(
            ServerPlayer player, ServerLevel level, FishingHook hook,
            ItemStack rodStack, InteractionHand rodHand, List<ItemStack> preRolledLoot
    ) {
        List<ItemStack> awarded = new ArrayList<>();
        for (ItemStack s : preRolledLoot) {
            if (!s.isEmpty()) awarded.add(s.copy());
        }
        spawnAwardedItems(player, level, hook, rodStack, awarded);
        int vanillaXp = level.getRandom().nextInt(6) + 1;
        level.addFreshEntity(new ExperienceOrb(level, player.getX(), player.getY() + 0.5, player.getZ() + 0.5, vanillaXp));
        rodStack.hurtAndBreak(1, player, rodHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        if (!hook.isRemoved()) hook.discard();
    }

    public static String formatSummary(List<ItemStack> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (ItemStack s : items) {
            if (s.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(s.getHoverName().getString());
            if (s.getCount() > 1) sb.append(" x").append(s.getCount());
        }
        String str = sb.toString();
        return str.length() > 240 ? str.substring(0, 237) + "..." : str;
    }

    public static void spawnStartSplash(ServerLevel level, FishingHook hook) {
        level.sendParticles(ParticleTypes.SPLASH, hook.getX(), hook.getY() + 0.1, hook.getZ(), 10, 0.2, 0.1, 0.2, 0.05);
    }

    public static void spawnOutcomeEffects(ServerLevel level, Vec3 pos, RhythmMode mode,
                                           String timbreName, FishingTier tier, HitRating.Outcome outcome) {
        double x = pos.x;
        double y = pos.y + 0.15;
        double z = pos.z;
        BlockPos soundPos = BlockPos.containing(x, y, z);
        SoundEvent timbre = resolveTimbre(timbreName);
        boolean high = tier == FishingTier.RARE || tier == FishingTier.TREASURE;

        switch (outcome) {
            case FULL_PERFECT, PERFECT -> {
                boolean full = outcome.isFullPerfect();
                level.sendParticles(ParticleTypes.SPLASH, x, y, z, (high || full) ? 28 : 18, 0.35, 0.25, 0.35, 0.15);
                level.sendParticles(ParticleTypes.BUBBLE_POP, x, y + 0.1, z, 14, 0.3, 0.2, 0.3, 0.08);
                level.sendParticles(ParticleTypes.NOTE, x, y + 0.5, z, (high || full) ? 10 : 6, 0.45, 0.35, 0.45, 1.0);
                level.sendParticles(ParticleTypes.END_ROD, x, y + 0.2, z, (high || full) ? 18 : 10, 0.35, 0.4, 0.35, 0.07);
                if (mode == RhythmMode.DUEL) {
                    level.sendParticles(ParticleTypes.ENCHANTED_HIT, x, y + 0.35, z, high ? 24 : 16, 0.45, 0.35, 0.45, 0.15);
                    level.sendParticles(ParticleTypes.FIREWORK, x, y + 0.4, z, high ? 16 : 10, 0.35, 0.35, 0.35, 0.12);
                    level.playSound(null, soundPos, SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), SoundSource.PLAYERS, 1.0f, RhythmPattern.notePitch(15));
                    level.playSound(null, soundPos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0f, RhythmPattern.notePitch(19));
                    level.playSound(null, soundPos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0f, RhythmPattern.notePitch(22));
                } else {
                    level.playSound(null, soundPos, timbre, SoundSource.PLAYERS, 1.0f, RhythmPattern.notePitch(18));
                    level.playSound(null, soundPos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.9f, RhythmPattern.notePitch(22));
                }
                if (tier == FishingTier.RARE || full) {
                    level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.3, z, 20, 0.4, 0.4, 0.4, 0.18);
                }
            }
            case SUCCESS -> {
                level.sendParticles(ParticleTypes.SPLASH, x, y, z, 16, 0.3, 0.2, 0.3, 0.12);
                level.sendParticles(ParticleTypes.BUBBLE_POP, x, y + 0.1, z, 10, 0.25, 0.15, 0.25, 0.05);
                level.sendParticles(ParticleTypes.NOTE, x, y + 0.45, z, high ? 6 : 3, 0.35, 0.25, 0.35, 1.0);
                if (high) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y + 0.3, z, 10, 0.35, 0.3, 0.35, 0.05);
                level.playSound(null, soundPos, timbre, SoundSource.PLAYERS, 0.9f, RhythmPattern.notePitch(15));
            }
            case FAIL, FULL_FAIL -> {
                level.sendParticles(ParticleTypes.SPLASH, x, y, z, 8, 0.25, 0.1, 0.25, 0.05);
                level.playSound(null, soundPos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.7f,
                        outcome.isFullFail() ? RhythmPattern.notePitch(1) : RhythmPattern.notePitch(4));
            }
        }
    }

    private static SoundEvent resolveTimbre(String name) {
        if (name == null) return SoundEvents.NOTE_BLOCK_HARP.value();
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "bell" -> SoundEvents.NOTE_BLOCK_BELL.value();
            case "bass" -> SoundEvents.NOTE_BLOCK_BASS.value();
            case "flute" -> SoundEvents.NOTE_BLOCK_FLUTE.value();
            case "chime" -> SoundEvents.NOTE_BLOCK_CHIME.value();
            case "guitar" -> SoundEvents.NOTE_BLOCK_GUITAR.value();
            case "pling" -> SoundEvents.NOTE_BLOCK_PLING.value();
            case "xylophone" -> SoundEvents.NOTE_BLOCK_XYLOPHONE.value();
            case "iron_xylophone" -> SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value();
            case "cow_bell" -> SoundEvents.NOTE_BLOCK_COW_BELL.value();
            case "didgeridoo" -> SoundEvents.NOTE_BLOCK_DIDGERIDOO.value();
            case "bit" -> SoundEvents.NOTE_BLOCK_BIT.value();
            case "banjo" -> SoundEvents.NOTE_BLOCK_BANJO.value();
            case "hat" -> SoundEvents.NOTE_BLOCK_HAT.value();
            case "basedrum" -> SoundEvents.NOTE_BLOCK_BASEDRUM.value();
            case "snare" -> SoundEvents.NOTE_BLOCK_SNARE.value();
            default -> SoundEvents.NOTE_BLOCK_HARP.value();
        };
    }
}
