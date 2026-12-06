package com.hs1n.rhythmcraft.feature.forging;

import com.hs1n.heynightlib.util.AnvilGuard;
import com.hs1n.heynightlib.util.EnchantmentMergeAnalyzer;
import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.AnvilMenuAccessor;
import com.hs1n.rhythmcraft.mixin.ItemCombinerMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public final class ForgingFeature {
    private ForgingFeature() {}

    public static boolean tryStart(ServerPlayer player, AnvilMenu menu) {
        RhythmCraftConfig.ForgingConfig cfg = RhythmCraftConfig.get().forging;
        if (!cfg.enabled || RhythmSessionHub.hasAnySession(player.getUUID())) return false;

        Slot resultSlot = menu.getSlot(AnvilMenu.RESULT_SLOT);
        if (!resultSlot.hasItem() || !resultSlot.mayPickup(player)) return false;

        AnvilMenuAccessor anvilAcc = (AnvilMenuAccessor) menu;
        ItemCombinerMenuAccessor combinerAcc = (ItemCombinerMenuAccessor) menu;

        int cost = anvilAcc.rhythmcraft$cost().get();
        if (cost <= 0) return false;
        if (!player.hasInfiniteMaterials() && player.experienceLevel < cost) return false;

        Container inputSlots = combinerAcc.rhythmcraft$inputSlots();
        ItemStack input0 = inputSlots.getItem(0).copy();
        ItemStack input1 = inputSlots.getItem(1).copy();
        ItemStack result = resultSlot.getItem().copy();
        if (input0.isEmpty() || result.isEmpty()) return false;

        // Pre-merge conflict check from HeyNightLib: notify player if enchantments will be lost
        EnchantmentMergeAnalyzer.MergeAnalysis mergeAnalysis = AnvilGuard.inspect(input0, input1, result);
        if (mergeAnalysis.hasLoss()) {
            Component warning = mergeAnalysis.bannerWarning();
            RhythmCompat.sendOverlay(player, warning);
            player.sendSystemMessage(warning);
        }

        int repairCountCost = anvilAcc.rhythmcraft$repairItemCountCost();
        boolean onlyRenaming = anvilAcc.rhythmcraft$onlyRenaming();

        BlockPos[] posBox = new BlockPos[1];
        ServerLevel[] levelBox = new ServerLevel[1];
        combinerAcc.rhythmcraft$access().execute((lvl, pos) -> {
            if (lvl instanceof ServerLevel sl) {
                levelBox[0] = sl;
                posBox[0] = pos.immutable();
            }
        });
        if (levelBox[0] == null || posBox[0] == null) return false;

        double bpm = Math.clamp(cfg.baseBpm + Math.min(cost * 1.1, 36.0), 60.0, 200.0);
        int durationSec = cfg.baseDurationSec + (cost >= 20 ? 4 : (cost >= 10 ? 2 : 0));
        double density = Math.clamp(0.68 + Math.min(cost, 30) * 0.008, 0.5, 1.05);
        double sync = Math.clamp(0.10 + Math.min(cost, 30) * 0.008, 0.05, 0.40);

        ServerLevel anvilLevel = levelBox[0];
        BlockPos anvilPos = posBox[0];

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.FORGING, cfg,
                RhythmFeatureType.FORGING.translationKey(), cfg.timbre,
                bpm, durationSec, density, sync, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        HitRating.Outcome outcome = eval.outcome();

                        // FAIL: XP is spent, items are NOT merged (returned untouched)
                        if (outcome == HitRating.Outcome.FAIL) {
                            if (!sp.hasInfiniteMaterials() && cost > 0) {
                                sp.giveExperienceLevels(-Math.min(sp.experienceLevel, cost));
                            }
                            returnInputs(sp, anvilLevel, anvilPos, input0, input1);
                            anvilLevel.playSound(null, anvilPos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7f, 0.65f);
                            String msg = Component.translatable("rhythmcraft.forging.result.fail",
                                    input0.getHoverName().getString(), cost).getString();
                            return new RhythmSessionHub.OutcomeDetail(msg, false, 0, 0);
                        }

                        // FULL_FAIL: XP is spent, items are NOT merged, and ALL enchantments on target item are wiped
                        if (outcome.isFullFail()) {
                            if (!sp.hasInfiniteMaterials() && cost > 0) {
                                sp.giveExperienceLevels(-Math.min(sp.experienceLevel, cost));
                            }
                            ItemStack wipedTarget = input0.copy();
                            String wipedNames = formatExistingEnchantments(wipedTarget);
                            EnchantmentHelper.setEnchantments(wipedTarget, ItemEnchantments.EMPTY);
                            returnInputs(sp, anvilLevel, anvilPos, wipedTarget, input1);
                            anvilLevel.playSound(null, anvilPos, SoundEvents.ANVIL_DESTROY, SoundSource.BLOCKS, 0.9f, 0.75f);
                            String msg = wipedNames.isEmpty()
                                    ? Component.translatable("rhythmcraft.forging.result.full_fail_none",
                                            wipedTarget.getHoverName().getString(), cost).getString()
                                    : Component.translatable("rhythmcraft.forging.result.full_fail_wiped",
                                            wipedTarget.getHoverName().getString(), wipedNames, cost).getString();
                            return new RhythmSessionHub.OutcomeDetail(msg, false, 0, 0);
                        }

                        // SUCCESS / PERFECT / FULL_PERFECT
                        boolean fullPerfect = outcome.isFullPerfect();
                        boolean perfect = outcome.isPerfectOrBetter();

                        double discount = fullPerfect ? Math.clamp(cfg.fullPerfectCostDiscount, 0.0, 0.95)
                                : (perfect ? Math.clamp(cfg.perfectCostDiscount, 0.0, 0.90)
                                : Math.clamp(cfg.goodCostDiscount, 0.0, 0.90));
                        int refundedLvls = discount > 0.0 ? (int) Math.round(cost * discount) : 0;
                        if (discount > 0.0 && refundedLvls == 0 && cost > 1) refundedLvls = 1;
                        int finalCost = Math.max(0, cost - refundedLvls);

                        if (!sp.hasInfiniteMaterials() && sp.experienceLevel < finalCost) {
                            returnInputs(sp, anvilLevel, anvilPos, input0, input1);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.forging.result.refunded").getString(), false, 0, 0);
                        }

                        if (!sp.hasInfiniteMaterials() && finalCost > 0) {
                            sp.giveExperienceLevels(-finalCost);
                        }

                        ItemStack output = result.copy();
                        int restoredDurability = 0;
                        if (perfect && output.isDamageableItem() && output.getDamageValue() > 0) {
                            double restoreFrac = fullPerfect
                                    ? Math.clamp(cfg.fullPerfectDurabilityRestore, 0.0, 1.0)
                                    : Math.clamp(cfg.perfectDurabilityRestore, 0.0, 1.0);
                            if (restoreFrac > 0.0) {
                                int heal = Math.max(1, (int) Math.round(output.getMaxDamage() * restoreFrac));
                                int before = output.getDamageValue();
                                int after = Math.max(0, before - heal);
                                output.setDamageValue(after);
                                restoredDurability = before - after;
                            }
                        }

                        String bonusEnchantName = "";
                        if (perfect) {
                            bonusEnchantName = rollBonusEnchantment(anvilLevel, output, cfg);
                            if (!bonusEnchantName.isEmpty()) {
                                anvilLevel.sendParticles(ParticleTypes.ENCHANT,
                                        anvilPos.getX() + 0.5, anvilPos.getY() + 1.1, anvilPos.getZ() + 0.5,
                                        18, 0.35, 0.35, 0.35, 0.25);
                            }
                        }

                        ItemStack leftover1 = computeLeftover(input1, repairCountCost, onlyRenaming);
                        giveOrDrop(sp, output);
                        giveOrDrop(sp, leftover1);

                        boolean skipDamage = cfg.preventAnvilDamageOnSuccess;
                        applyAnvilSoundAndDamage(sp, anvilLevel, anvilPos, skipDamage);

                        int saved = Math.max(0, cost - finalCost);
                        String text;
                        if (!bonusEnchantName.isEmpty()) {
                            text = Component.translatable("rhythmcraft.forging.result.bonus_enchant",
                                    output.getHoverName().getString(), saved, bonusEnchantName).getString();
                        } else if (restoredDurability > 0) {
                            text = Component.translatable("rhythmcraft.forging.result.bonus_durability",
                                    output.getHoverName().getString(), saved, restoredDurability).getString();
                        } else {
                            text = Component.translatable("rhythmcraft.forging.result.bonus",
                                    output.getHoverName().getString(), saved).getString();
                        }
                        if (mergeAnalysis.hasLoss()) {
                            text += " (-" + mergeAnalysis.lostNamesCsv() + ")";
                        }
                        return new RhythmSessionHub.OutcomeDetail(
                                text, saved > 0 || restoredDurability > 0 || !bonusEnchantName.isEmpty() || skipDamage, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        returnInputs(sp, anvilLevel, anvilPos, input0, input1);
                    }
                }
        );

        if (started) {
            inputSlots.setItem(0, ItemStack.EMPTY);
            inputSlots.setItem(1, ItemStack.EMPTY);
            combinerAcc.rhythmcraft$resultSlots().setItem(0, ItemStack.EMPTY);
            anvilAcc.rhythmcraft$cost().set(0);
            menu.broadcastChanges();
        }
        return started;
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

    private static String rollBonusEnchantment(ServerLevel level, ItemStack resultStack, RhythmCraftConfig.ForgingConfig cfg) {
        double mendingChance = Math.clamp(cfg.forgingMendingChance, 0.0, 1.0);
        double unbreakingChance = Math.clamp(cfg.forgingUnbreakingChance, 0.0, 1.0);
        double totalChance = mendingChance + unbreakingChance;
        if (totalChance <= 0.0 || resultStack.isEmpty()) return "";

        double roll = level.getRandom().nextDouble();
        if (roll >= totalChance) return "";

        HolderLookup.RegistryLookup<Enchantment> lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(resultStack);
        boolean isBook = resultStack.is(Items.ENCHANTED_BOOK);

        if (roll < mendingChance) {
            Holder<Enchantment> mending = lookup.get(Enchantments.MENDING).orElse(null);
            if (mending == null) return "";
            if (!isBook && !mending.value().canEnchant(resultStack)) return "";
            if (existing.getLevel(mending) > 0) return "";
            if (!EnchantmentHelper.isEnchantmentCompatible(existing.keySet(), mending)) return "";

            EnchantmentHelper.updateEnchantments(resultStack, mut -> mut.set(mending, 1));
            return Enchantment.getFullname(mending, 1).getString();
        }

        Holder<Enchantment> unbreaking = lookup.get(Enchantments.UNBREAKING).orElse(null);
        if (unbreaking == null) return "";
        if (!isBook && !unbreaking.value().canEnchant(resultStack)) return "";

        List<Holder<Enchantment>> others = new ArrayList<>();
        for (Holder<Enchantment> h : existing.keySet()) {
            if (!h.equals(unbreaking)) {
                others.add(h);
            }
        }
        if (!EnchantmentHelper.isEnchantmentCompatible(others, unbreaking)) return "";

        int currentLevel = existing.getLevel(unbreaking);
        if (currentLevel >= 3) return "";

        int rolledLevel = 1 + level.getRandom().nextInt(3);
        int targetLevel = Math.min(3, Math.max(currentLevel, rolledLevel));
        if (targetLevel <= currentLevel) return "";

        EnchantmentHelper.updateEnchantments(resultStack, mut -> mut.set(unbreaking, targetLevel));
        return Enchantment.getFullname(unbreaking, targetLevel).getString();
    }

    private static ItemStack computeLeftover(ItemStack input1, int repairCost, boolean onlyRenaming) {
        if (input1.isEmpty()) return ItemStack.EMPTY;
        if (repairCost > 0) {
            if (input1.getCount() > repairCost) {
                ItemStack copy = input1.copy();
                copy.shrink(repairCost);
                return copy;
            }
            return ItemStack.EMPTY;
        }
        return onlyRenaming ? input1.copy() : ItemStack.EMPTY;
    }

    private static void applyAnvilSoundAndDamage(ServerPlayer player, ServerLevel level, BlockPos pos, boolean skipDamage) {
        BlockState state = level.getBlockState(pos);
        if (!skipDamage && !player.hasInfiniteMaterials() && state.is(BlockTags.ANVIL) && player.getRandom().nextFloat() < 0.12f) {
            BlockState damaged = AnvilBlock.damage(state);
            if (damaged == null) {
                level.removeBlock(pos, false);
                level.levelEvent(LevelEvent.SOUND_ANVIL_BROKEN, pos, 0);
            } else {
                level.setBlock(pos, damaged, 2);
                level.levelEvent(LevelEvent.SOUND_ANVIL_USED, pos, 0);
            }
        } else {
            level.levelEvent(LevelEvent.SOUND_ANVIL_USED, pos, 0);
        }
    }

    private static void returnInputs(ServerPlayer sp, ServerLevel level, BlockPos pos, ItemStack input0, ItemStack input1) {
        if (sp != null && sp.isAlive()) {
            giveOrDrop(sp, input0.copy());
            giveOrDrop(sp, input1.copy());
        } else {
            dropAt(level, pos, input0.copy());
            dropAt(level, pos, input1.copy());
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
