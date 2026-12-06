package com.hs1n.rhythmcraft.feature.enchanting;

import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.EnchantmentMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class EnchantingFeature {
    private EnchantingFeature() {}

    public static boolean tryStart(ServerPlayer player, EnchantmentMenu menu, int buttonId) {
        RhythmCraftConfig.EnchantingConfig cfg = RhythmCraftConfig.get().enchanting;
        if (!cfg.enabled || RhythmSessionHub.hasAnySession(player.getUUID())) return false;
        if (buttonId < 0 || buttonId >= menu.costs.length) return false;

        EnchantmentMenuAccessor acc = (EnchantmentMenuAccessor) menu;
        Container slots = acc.rhythmcraft$enchantSlots();
        ItemStack targetItem = slots.getItem(0);
        ItemStack lapisStack = slots.getItem(1);
        int slotCost = buttonId + 1;
        int minReqLevel = menu.costs[buttonId];

        if (targetItem.isEmpty() || minReqLevel <= 0) return false;
        if (!player.hasInfiniteMaterials()) {
            if (lapisStack.isEmpty() || lapisStack.getCount() < slotCost) return false;
            if (player.experienceLevel < minReqLevel || player.experienceLevel < slotCost) return false;
        }

        int clueId = buttonId < menu.enchantClue.length ? menu.enchantClue[buttonId] : -1;
        int clueLevel = buttonId < menu.levelClue.length ? menu.levelClue[buttonId] : 0;

        AtomicReference<List<EnchantmentInstance>> rolledRef = new AtomicReference<>();
        AtomicReference<EnchantmentInstance> basicClueRef = new AtomicReference<>();
        AtomicReference<ServerLevel> levelRef = new AtomicReference<>();
        AtomicReference<BlockPos> posRef = new AtomicReference<>();
        acc.rhythmcraft$access().execute((lvl, pos) -> {
            if (lvl instanceof ServerLevel sl) {
                levelRef.set(sl);
                posRef.set(pos.immutable());
                List<EnchantmentInstance> rolled = acc.rhythmcraft$getEnchantmentList(sl.registryAccess(), targetItem, buttonId, minReqLevel);
                rolledRef.set(rolled);
                basicClueRef.set(resolveBasicGuaranteedEnchant(sl, rolled, clueId, clueLevel));
            }
        });

        List<EnchantmentInstance> rolled = rolledRef.get();
        if (levelRef.get() == null || posRef.get() == null || rolled == null || rolled.isEmpty()) return false;

        ItemStack heldItem = targetItem.copy();
        ItemStack heldLapis = player.hasInfiniteMaterials() ? ItemStack.EMPTY : lapisStack.copyWithCount(slotCost);
        List<EnchantmentInstance> snapshotEnchants = new ArrayList<>(rolled);
        EnchantmentInstance guaranteedClue = basicClueRef.get() != null ? basicClueRef.get() : snapshotEnchants.getFirst();
        ServerLevel tableLevel = levelRef.get();
        BlockPos tablePos = posRef.get();

        double bpm = cfg.baseBpm + buttonId * 10.0;
        int durationSec = cfg.baseDurationSec + buttonId * 2;
        double density = 0.72 + buttonId * 0.08;
        double sync = 0.14 + buttonId * 0.08;

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.ENCHANTING, cfg,
                RhythmFeatureType.ENCHANTING.translationKey(), cfg.timbre,
                bpm, durationSec, density, sync, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        HitRating.Outcome outcome = eval.outcome();
                        if (!sp.hasInfiniteMaterials() && sp.experienceLevel < slotCost) {
                            returnInputs(sp, tableLevel, tablePos, heldItem, heldLapis);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.enchanting.result.refunded").getString(), false, 0, 0);
                        }

                        // FULL_FAIL: consume XP & lapis, wipe all existing enchantments and apply none
                        if (outcome.isFullFail()) {
                            ItemStack wiped = heldItem.copy();
                            String wipedNames = formatExistingEnchantments(wiped);
                            EnchantmentHelper.setEnchantments(wiped, ItemEnchantments.EMPTY);
                            sp.onEnchantmentPerformed(wiped, slotCost);
                            tableLevel.playSound(null, tablePos, RhythmCompat.itemBreakSound(), SoundSource.BLOCKS, 0.8f, 0.7f);
                            giveOrDrop(sp, wiped);
                            String msg = wipedNames.isEmpty()
                                    ? Component.translatable("rhythmcraft.enchanting.result.full_fail_none",
                                            wiped.getHoverName().getString(), slotCost).getString()
                                    : Component.translatable("rhythmcraft.enchanting.result.full_fail_wiped",
                                            wiped.getHoverName().getString(), wipedNames, slotCost).getString();
                            return new RhythmSessionHub.OutcomeDetail(msg, false, 0, 0);
                        }

                        // FAIL: strictly ONLY the single basic guaranteed slot enchantment — zero bonus enchantments!
                        if (outcome == HitRating.Outcome.FAIL) {
                            ItemStack result = heldItem.is(Items.BOOK) ? heldItem.transmuteCopy(Items.ENCHANTED_BOOK) : heldItem.copy();
                            List<EnchantmentInstance> basicOnly = selectBasicOnly(guaranteedClue, snapshotEnchants);
                            for (EnchantmentInstance inst : basicOnly) {
                                result.enchant(RhythmCompat.enchantmentHolder(inst), RhythmCompat.enchantmentLevel(inst));
                            }
                            sp.onEnchantmentPerformed(result, slotCost);
                            sp.awardStat(Stats.ENCHANT_ITEM);
                            RhythmCompat.triggerEnchantedItem(sp, result, slotCost);
                            tableLevel.playSound(null, tablePos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.85f, 0.75f);
                            giveOrDrop(sp, result);
                            String appliedName = formatEnchantInstances(basicOnly);
                            String msg = Component.translatable("rhythmcraft.enchanting.result.fail_basic",
                                    result.getHoverName().getString(), appliedName, slotCost).getString();
                            return new RhythmSessionHub.OutcomeDetail(msg, false, 0, 0);
                        }

                        // SUCCESS / PERFECT / FULL_PERFECT
                        boolean fullPerfect = outcome.isFullPerfect();
                        boolean perfect = outcome.isPerfectOrBetter();
                        ItemStack result = heldItem.is(Items.BOOK) ? heldItem.transmuteCopy(Items.ENCHANTED_BOOK) : heldItem.copy();
                        List<EnchantmentInstance> finalEnchants = new ArrayList<>(snapshotEnchants);
                        boolean boosted = false;
                        boolean addedExtra = false;

                        if (perfect && cfg.boostEnchantLevelOnPerfect) {
                            int overcap = Math.clamp(cfg.maxEnchantmentLevelCap, 1, 10);
                            int boostIdx = -1;
                            for (int i = 0; i < finalEnchants.size(); i++) {
                                EnchantmentInstance inst = finalEnchants.get(i);
                                int vanillaMax = RhythmCompat.enchantmentHolder(inst).value().getMaxLevel();
                                int cap = cfg.allowOvercapEnchantments ? Math.max(vanillaMax, overcap) : vanillaMax;
                                if (RhythmCompat.enchantmentLevel(inst) < cap) {
                                    boostIdx = i;
                                    break;
                                }
                            }
                            if (boostIdx >= 0) {
                                EnchantmentInstance old = finalEnchants.get(boostIdx);
                                finalEnchants.set(boostIdx, new EnchantmentInstance(
                                        RhythmCompat.enchantmentHolder(old),
                                        RhythmCompat.enchantmentLevel(old) + 1));
                                boosted = true;
                            } else {
                                Holder<Enchantment> extraHolder = pickCompatibleBonus(tableLevel, heldItem, finalEnchants);
                                if (extraHolder != null) {
                                    int maxLvl = Math.max(1, extraHolder.value().getMaxLevel());
                                    int bonusLvl = fullPerfect
                                            ? maxLvl
                                            : Math.min(maxLvl, 1 + tableLevel.getRandom().nextInt(2));
                                    finalEnchants.add(new EnchantmentInstance(extraHolder, bonusLvl));
                                    addedExtra = true;
                                }
                            }
                        }

                        for (EnchantmentInstance inst : finalEnchants) {
                            result.enchant(RhythmCompat.enchantmentHolder(inst), RhythmCompat.enchantmentLevel(inst));
                        }

                        int levelSpent = slotCost;
                        if (!sp.hasInfiniteMaterials()) {
                            int refundLvls = (perfect && !boosted && !addedExtra)
                                    ? 1
                                    : (outcome == HitRating.Outcome.SUCCESS ? Math.max(0, cfg.bonusLevelRefundOnGood) : 0);
                            levelSpent = Math.max(0, slotCost - refundLvls);
                        }

                        sp.onEnchantmentPerformed(result, levelSpent);
                        sp.awardStat(Stats.ENCHANT_ITEM);
                        RhythmCompat.triggerEnchantedItem(sp, result, slotCost);
                        tableLevel.playSound(null, tablePos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0f, tableLevel.getRandom().nextFloat() * 0.1f + 0.9f);
                        giveOrDrop(sp, result);

                        boolean refundedLapis = false;
                        if (cfg.refundLapisOnSuccess && !heldLapis.isEmpty()) {
                            int refundCount = perfect ? heldLapis.getCount() : Math.max(1, heldLapis.getCount() / 2);
                            giveOrDrop(sp, heldLapis.copyWithCount(refundCount));
                            refundedLapis = true;
                        }

                        String enchSummary = formatEnchantInstances(finalEnchants);
                        String text;
                        if (addedExtra) {
                            text = Component.translatable(
                                    fullPerfect ? "rhythmcraft.enchanting.result.extra_max" : "rhythmcraft.enchanting.result.extra",
                                    result.getHoverName().getString()).getString()
                                    + " [" + enchSummary + ", -" + levelSpent + " lvl]";
                        } else if (boosted) {
                            text = Component.translatable("rhythmcraft.enchanting.result.boosted",
                                    result.getHoverName().getString()).getString()
                                    + " [" + enchSummary + ", -" + levelSpent + " lvl]";
                        } else if (refundedLapis || levelSpent < slotCost) {
                            text = Component.translatable("rhythmcraft.enchanting.result.saved",
                                    result.getHoverName().getString()).getString()
                                    + " [" + enchSummary + ", -" + levelSpent + " lvl]";
                        } else {
                            text = Component.translatable("rhythmcraft.enchanting.result.vanilla",
                                    result.getHoverName().getString()).getString()
                                    + " [" + enchSummary + ", -" + levelSpent + " lvl]";
                        }
                        return new RhythmSessionHub.OutcomeDetail(text, addedExtra || boosted || refundedLapis || levelSpent < slotCost, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        returnInputs(sp, tableLevel, tablePos, heldItem, heldLapis);
                    }
                }
        );

        if (started) {
            slots.setItem(0, ItemStack.EMPTY);
            if (!player.hasInfiniteMaterials()) {
                lapisStack.shrink(slotCost);
                if (lapisStack.isEmpty()) slots.setItem(1, ItemStack.EMPTY);
            }
            slots.setChanged();
            menu.broadcastChanges();
        }
        return started;
    }

    /**
     * Resolves the exact guaranteed base enchantment shown as the enchanting table clue for {@code buttonId},
     * falling back to the first rolled entry if no clue ID is present.
     */
    private static EnchantmentInstance resolveBasicGuaranteedEnchant(
            ServerLevel level,
            List<EnchantmentInstance> rolled,
            int clueId,
            int clueLevel
    ) {
        if (clueId >= 0 && clueLevel > 0) {
            IdMap<Holder<Enchantment>> idMap = RhythmCompat.enchantmentHolderIdMap(level.registryAccess());
            Holder<Enchantment> holder = idMap.byId(clueId);
            if (holder != null) {
                return new EnchantmentInstance(holder, clueLevel);
            }
        }
        return (rolled != null && !rolled.isEmpty()) ? rolled.getFirst() : null;
    }

    /**
     * Publicly testable selector for FAIL outcomes: guarantees strictly 1 basic enchantment
     * with zero bonus enchantments.
     */
    public static List<EnchantmentInstance> selectBasicOnly(
            EnchantmentInstance guaranteedClue,
            List<EnchantmentInstance> fullRoll
    ) {
        if (guaranteedClue != null) {
            return List.of(guaranteedClue);
        }
        if (fullRoll != null && !fullRoll.isEmpty()) {
            return List.of(fullRoll.getFirst());
        }
        return List.of();
    }

    private static String formatEnchantInstances(List<EnchantmentInstance> list) {
        if (list == null || list.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (EnchantmentInstance inst : list) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(Enchantment.getFullname(RhythmCompat.enchantmentHolder(inst), RhythmCompat.enchantmentLevel(inst)).getString());
        }
        return sb.toString();
    }

    private static String formatExistingEnchantments(ItemStack stack) {
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (existing.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        existing.entrySet().forEach(entry -> {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
        });
        return sb.toString();
    }

    private static Holder<Enchantment> pickCompatibleBonus(
            ServerLevel level, ItemStack targetItem, List<EnchantmentInstance> existing
    ) {
        HolderLookup.RegistryLookup<Enchantment> lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        boolean isBook = targetItem.is(Items.BOOK);
        List<Holder<Enchantment>> candidates = new ArrayList<>();

        lookup.listElements().forEach(holder -> {
            if (holder.is(EnchantmentTags.CURSE)) return;
            for (EnchantmentInstance inst : existing) {
                if (RhythmCompat.enchantmentHolder(inst).equals(holder)) return;
                if (!Enchantment.areCompatible(RhythmCompat.enchantmentHolder(inst), holder)) return;
            }
            if (isBook) {
                if (!holder.is(EnchantmentTags.IN_ENCHANTING_TABLE)) return;
            } else {
                if (!holder.value().canEnchant(targetItem)) return;
            }
            candidates.add(holder);
        });

        if (candidates.isEmpty()) return null;
        return candidates.get(level.getRandom().nextInt(candidates.size()));
    }

    private static void returnInputs(ServerPlayer sp, ServerLevel level, BlockPos pos, ItemStack item, ItemStack lapis) {
        if (sp != null && sp.isAlive()) {
            giveOrDrop(sp, item.copy());
            giveOrDrop(sp, lapis.copy());
        } else {
            dropAt(level, pos, item.copy());
            dropAt(level, pos, lapis.copy());
        }
    }

    private static void dropAt(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (level == null || pos == null || stack == null || stack.isEmpty()) return;
        level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, stack));
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            RhythmCompat.dropItem(player, stack);
        }
    }
}
