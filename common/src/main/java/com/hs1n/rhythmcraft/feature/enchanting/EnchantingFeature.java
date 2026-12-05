package com.hs1n.rhythmcraft.feature.enchanting;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.EnchantmentMenuAccessor;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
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
import net.minecraft.world.item.enchantment.EnchantmentInstance;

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

        AtomicReference<List<EnchantmentInstance>> rolledRef = new AtomicReference<>();
        AtomicReference<ServerLevel> levelRef = new AtomicReference<>();
        AtomicReference<BlockPos> posRef = new AtomicReference<>();
        acc.rhythmcraft$access().execute((lvl, pos) -> {
            if (lvl instanceof ServerLevel sl) {
                levelRef.set(sl);
                posRef.set(pos.immutable());
                rolledRef.set(acc.rhythmcraft$getEnchantmentList(sl.registryAccess(), targetItem, buttonId, minReqLevel));
            }
        });

        List<EnchantmentInstance> rolled = rolledRef.get();
        if (levelRef.get() == null || posRef.get() == null || rolled == null || rolled.isEmpty()) return false;

        ItemStack heldItem = targetItem.copy();
        ItemStack heldLapis = player.hasInfiniteMaterials() ? ItemStack.EMPTY : lapisStack.copyWithCount(slotCost);
        List<EnchantmentInstance> snapshotEnchants = new ArrayList<>(rolled);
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
                        boolean fullPerfect = eval.outcome().isFullPerfect();
                        boolean perfect = eval.outcome().isPerfectOrBetter();
                        boolean success = eval.outcome().isSuccess();

                        if (!sp.hasInfiniteMaterials() && sp.experienceLevel < slotCost) {
                            returnInputs(sp, tableLevel, tablePos, heldItem, heldLapis);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.enchanting.result.refunded").getString(), false, 0, 0);
                        }

                        ItemStack result = heldItem.is(Items.BOOK) ? heldItem.transmuteCopy(Items.ENCHANTED_BOOK) : heldItem.copy();
                        List<EnchantmentInstance> finalEnchants = new ArrayList<>(snapshotEnchants);
                        boolean boosted = false;
                        boolean addedExtra = false;

                        if (perfect && cfg.boostEnchantLevelOnPerfect) {
                            int overcap = Math.clamp(cfg.maxEnchantmentLevelCap, 1, 10);
                            int boostIdx = -1;
                            for (int i = 0; i < finalEnchants.size(); i++) {
                                EnchantmentInstance inst = finalEnchants.get(i);
                                int vanillaMax = inst.enchantment().value().getMaxLevel();
                                int cap = cfg.allowOvercapEnchantments ? Math.max(vanillaMax, overcap) : vanillaMax;
                                if (inst.level() < cap) {
                                    boostIdx = i;
                                    break;
                                }
                            }
                            if (boostIdx >= 0) {
                                EnchantmentInstance old = finalEnchants.get(boostIdx);
                                finalEnchants.set(boostIdx, new EnchantmentInstance(old.enchantment(), old.level() + 1));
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
                            result.enchant(inst.enchantment(), inst.level());
                        }

                        int levelSpent = slotCost;
                        if (success && !sp.hasInfiniteMaterials()) {
                            int refundLvls = (perfect && !boosted && !addedExtra)
                                    ? 1
                                    : (eval.outcome() == HitRating.Outcome.SUCCESS ? Math.max(0, cfg.bonusLevelRefundOnGood) : 0);
                            levelSpent = Math.max(0, slotCost - refundLvls);
                        }

                        sp.onEnchantmentPerformed(result, levelSpent);
                        sp.awardStat(Stats.ENCHANT_ITEM);
                        CriteriaTriggers.ENCHANTED_ITEM.trigger(sp, result, slotCost);
                        tableLevel.playSound(null, tablePos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0f, tableLevel.getRandom().nextFloat() * 0.1f + 0.9f);

                        giveOrDrop(sp, result);

                        boolean refundedLapis = false;
                        if (success && cfg.refundLapisOnSuccess && !heldLapis.isEmpty()) {
                            int refundCount = perfect ? heldLapis.getCount() : Math.max(1, heldLapis.getCount() / 2);
                            giveOrDrop(sp, heldLapis.copyWithCount(refundCount));
                            refundedLapis = true;
                        }

                        String text;
                        if (addedExtra) {
                            text = Component.translatable(
                                    fullPerfect ? "rhythmcraft.enchanting.result.extra_max" : "rhythmcraft.enchanting.result.extra",
                                    result.getHoverName().getString()).getString();
                        } else if (boosted) {
                            text = Component.translatable("rhythmcraft.enchanting.result.boosted", result.getHoverName().getString()).getString();
                        } else if (success && (refundedLapis || levelSpent < slotCost)) {
                            text = Component.translatable("rhythmcraft.enchanting.result.saved", result.getHoverName().getString()).getString();
                        } else {
                            text = Component.translatable("rhythmcraft.enchanting.result.vanilla", result.getHoverName().getString()).getString();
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

    private static Holder<Enchantment> pickCompatibleBonus(
            ServerLevel level, ItemStack targetItem, List<EnchantmentInstance> existing
    ) {
        HolderLookup.RegistryLookup<Enchantment> lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        boolean isBook = targetItem.is(Items.BOOK);
        List<Holder<Enchantment>> candidates = new ArrayList<>();

        lookup.listElements().forEach(holder -> {
            if (holder.is(EnchantmentTags.CURSE)) return;
            for (EnchantmentInstance inst : existing) {
                if (inst.enchantment().equals(holder)) return;
                if (!Enchantment.areCompatible(inst.enchantment(), holder)) return;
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
            player.drop(stack, false);
        }
    }
}
