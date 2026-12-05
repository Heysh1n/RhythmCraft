package com.hs1n.rhythmcraft.feature.archaeology;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.BrushableBlockEntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ArchaeologyFeature {
    private static final Map<UUID, Long> BYPASSED_BLOCK = new ConcurrentHashMap<>();

    private ArchaeologyFeature() {}

    public static boolean tryStart(
            ServerPlayer player, ServerLevel level, BrushableBlockEntity blockEntity,
            Direction direction, ItemStack brushStack
    ) {
        RhythmCraftConfig.ArchaeologyConfig cfg = RhythmCraftConfig.get().archaeology;
        if (!cfg.enabled) return false;
        if (RhythmSessionHub.hasAnySession(player.getUUID())) return true;

        BlockPos targetPos = blockEntity.getBlockPos().immutable();
        long posKey = targetPos.asLong();
        Long bypassed = BYPASSED_BLOCK.get(player.getUUID());
        if (bypassed != null && bypassed == posKey) return false;

        BrushableBlockEntityAccessor acc = (BrushableBlockEntityAccessor) blockEntity;
        if (acc.rhythmcraft$brushCount() > 0) return false;
        if (acc.rhythmcraft$lootTable() == null && acc.rhythmcraft$item().isEmpty()) return false;

        ResourceKey<LootTable> savedTable = acc.rhythmcraft$lootTable();
        EquipmentSlot brushSlot = player.getOffhandItem() == brushStack ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;

        return RhythmSessionHub.start(
                player, RhythmFeatureType.ARCHAEOLOGY, cfg,
                RhythmFeatureType.ARCHAEOLOGY.translationKey(), cfg.timbre,
                cfg.baseBpm, cfg.baseDurationSec, 0.70, 0.12, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public boolean validateTick(ServerPlayer sp) {
                        return sp.level() == level
                                && sp.blockPosition().distSqr(targetPos) <= 100.0
                                && level.getBlockEntity(targetPos) instanceof BrushableBlockEntity;
                    }

                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        if (!eval.outcome().isSuccess()) {
                            BYPASSED_BLOCK.put(sp.getUUID(), posKey);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.archaeology.result.vanilla").getString(), false, 0, 0);
                        }
                        if (!(level.getBlockEntity(targetPos) instanceof BrushableBlockEntity be)) {
                            return new RhythmSessionHub.OutcomeDetail("", false, 0, 0);
                        }

                        BrushableBlockEntityAccessor beAcc = (BrushableBlockEntityAccessor) be;
                        ItemStack currentBrush = sp.getItemBySlot(brushSlot);
                        if (currentBrush.isEmpty()) currentBrush = brushStack;

                        boolean fullPerfect = eval.outcome().isFullPerfect();
                        boolean perfect = eval.outcome().isPerfectOrBetter();

                        beAcc.rhythmcraft$setHitDirection(direction);
                        boolean upgradedRare = false;
                        if (perfect && savedTable != null && cfg.perfectExtraRareRolls > 0) {
                            int attempts = cfg.perfectExtraRareRolls + (fullPerfect ? 2 : 1);
                            ItemStack best = rollBestRareItem(level, targetPos, sp, currentBrush, savedTable, attempts);
                            if (!best.isEmpty()) {
                                beAcc.rhythmcraft$setItem(best);
                                beAcc.rhythmcraft$setLootTable(null);
                                upgradedRare = rarityScore(best) >= 3;
                            }
                        } else {
                            beAcc.rhythmcraft$unpackLootTable(level, sp, currentBrush);
                        }

                        ItemStack primaryFound = beAcc.rhythmcraft$item().copy();
                        String foundName = primaryFound.isEmpty() ? "" : primaryFound.getHoverName().getString();
                        beAcc.rhythmcraft$brushingCompleted(level, sp, currentBrush);
                        if (!currentBrush.isEmpty()) {
                            currentBrush.hurtAndBreak(1, sp, brushSlot);
                        }
                        BYPASSED_BLOCK.remove(sp.getUUID(), posKey);

                        List<ItemStack> extras = new ArrayList<>(2);
                        if (perfect) {
                            double extraLootChance = fullPerfect
                                    ? Math.clamp(cfg.fullPerfectBonusTrophyChance, 0.0, 1.0)
                                    : Math.clamp(cfg.perfectBonusTrophyChance, 0.0, 1.0);
                            if (extraLootChance > 0.0 && level.getRandom().nextDouble() < extraLootChance) {
                                ItemStack extraArch = savedTable != null
                                        ? rollBestRareItem(level, targetPos, sp, currentBrush, savedTable, fullPerfect ? 2 : 1)
                                        : primaryFound.copyWithCount(1);
                                if (!extraArch.isEmpty()) {
                                    giveOrDrop(sp, extraArch.copy());
                                    extras.add(extraArch);
                                }
                            }

                            double valuableChance = fullPerfect
                                    ? Math.clamp(cfg.fullPerfectValuableTrophyChance, 0.0, 1.0)
                                    : Math.clamp(cfg.perfectValuableTrophyChance, 0.0, 1.0);
                            if (valuableChance > 0.0 && level.getRandom().nextDouble() < valuableChance) {
                                ItemStack valuable = rollValuableTrophy(level, cfg);
                                if (!valuable.isEmpty()) {
                                    giveOrDrop(sp, valuable.copy());
                                    extras.add(valuable);
                                }
                            }
                        }

                        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                targetPos.getX() + 0.5, targetPos.getY() + 0.6, targetPos.getZ() + 0.5,
                                (!extras.isEmpty() || upgradedRare) ? 20 : 8, 0.3, 0.3, 0.3, 0.05);

                        if (!extras.isEmpty()) {
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.archaeology.result.trophy",
                                            foundName, formatStacks(extras)).getString(),
                                    true, 0, 0);
                        }
                        String key = upgradedRare ? "rhythmcraft.archaeology.result.rare" : "rhythmcraft.archaeology.result.clean";
                        return new RhythmSessionHub.OutcomeDetail(Component.translatable(key, foundName).getString(), upgradedRare, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                    }
                }
        );
    }

    private static ItemStack rollValuableTrophy(ServerLevel level, RhythmCraftConfig.ArchaeologyConfig cfg) {
        List<RhythmCraftConfig.ValuableTrophyEntry> pool = (cfg.valuableTrophyPool != null && !cfg.valuableTrophyPool.isEmpty())
                ? cfg.valuableTrophyPool
                : RhythmCraftConfig.ArchaeologyConfig.defaultValuableTrophies();

        record ResolvedEntry(Item item, int min, int max) {}
        List<ResolvedEntry> valid = new ArrayList<>(pool.size());
        for (RhythmCraftConfig.ValuableTrophyEntry entry : pool) {
            if (entry == null || entry.itemId == null || entry.itemId.isBlank()) continue;
            Identifier id = Identifier.tryParse(entry.itemId.trim());
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null || item == Items.AIR) continue;
            int min = Math.max(1, entry.minCount);
            int max = Math.max(min, entry.maxCount);
            valid.add(new ResolvedEntry(item, min, max));
        }

        if (valid.isEmpty()) return ItemStack.EMPTY;
        ResolvedEntry chosen = valid.get(level.getRandom().nextInt(valid.size()));
        int count = chosen.min() == chosen.max()
                ? chosen.min()
                : chosen.min() + level.getRandom().nextInt(chosen.max() - chosen.min() + 1);
        int clamped = Math.clamp(count, 1, Math.max(1, chosen.item().getDefaultMaxStackSize()));
        return new ItemStack(chosen.item(), clamped);
    }

    private static String formatStacks(List<ItemStack> stacks) {
        StringBuilder sb = new StringBuilder();
        for (ItemStack s : stacks) {
            if (s.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(s.getHoverName().getString());
            if (s.getCount() > 1) sb.append(" x").append(s.getCount());
        }
        return sb.toString();
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static ItemStack rollBestRareItem(
            ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack brush,
            ResourceKey<LootTable> tableKey, int attempts
    ) {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(tableKey);
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withParameter(LootContextParams.TOOL, brush)
                .withLuck(player.getLuck() + 1.5f)
                .create(LootContextParamSets.ARCHAEOLOGY);

        ItemStack best = ItemStack.EMPTY;
        int bestScore = -1;
        for (int i = 0; i < Math.max(1, attempts); i++) {
            List<ItemStack> rolled = table.getRandomItems(params);
            for (ItemStack stack : rolled) {
                if (stack.isEmpty()) continue;
                int score = rarityScore(stack);
                if (score > bestScore) {
                    bestScore = score;
                    best = stack.copy();
                }
            }
        }
        return best;
    }

    private static int rarityScore(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.contains("music_disc") || path.contains("smithing_template") || stack.is(Items.SNIFFER_EGG)) return 5;
        if (path.contains("pottery_sherd")) return 4;
        if (stack.is(Items.DIAMOND) || stack.is(Items.EMERALD) || stack.is(Items.GOLD_NUGGET)
                || !stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()) return 3;
        if (stack.is(Items.BRICK) || stack.is(Items.STICK) || stack.is(Items.WHEAT)
                || stack.is(Items.COAL) || stack.is(Items.WOODEN_HOE)) return 1;
        return 2;
    }
}
