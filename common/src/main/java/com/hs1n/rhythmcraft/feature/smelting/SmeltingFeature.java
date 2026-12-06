package com.hs1n.rhythmcraft.feature.smelting;

import com.hs1n.rhythmcraft.compat.RhythmCompat;
import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.AbstractFurnaceMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

public final class SmeltingFeature {
    private SmeltingFeature() {}

    public static boolean tryStart(ServerPlayer player, AbstractFurnaceMenu menu) {
        RhythmCraftConfig.SmeltingConfig cfg = RhythmCraftConfig.get().smelting;
        if (!cfg.enabled || RhythmSessionHub.hasAnySession(player.getUUID())) return false;

        Slot resultSlot = menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT);
        if (!resultSlot.hasItem() || !resultSlot.mayPickup(player)) return false;

        ItemStack smelted = resultSlot.getItem().copy();
        if (smelted.isEmpty()) return false;

        Container container = ((AbstractFurnaceMenuAccessor) menu).rhythmcraft$container();
        ServerLevel level = player.level() instanceof ServerLevel sl ? sl : null;
        BlockPos furnacePos = (container instanceof AbstractFurnaceBlockEntity fbe) ? fbe.getBlockPos().immutable() : player.blockPosition().immutable();

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.SMELTING, cfg,
                RhythmFeatureType.SMELTING.translationKey(), cfg.timbre,
                cfg.baseBpm, cfg.baseDurationSec, 0.72, 0.14, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        ItemStack output = smelted.copy();
                        RhythmCompat.onCraftedBy(output, sp, output.getCount());
                        giveOrDrop(sp, output);

                        if (container instanceof AbstractFurnaceBlockEntity furnace) {
                            furnace.awardUsedRecipesAndPopExperience(sp);
                        }

                        boolean fullPerfect = eval.outcome().isFullPerfect();
                        boolean perfect = eval.outcome().isPerfectOrBetter();
                        int bonusItems = 0;
                        int bonusXp = 0;

                        if (perfect) {
                            bonusItems = Math.clamp(fullPerfect ? cfg.fullPerfectBonusItems : cfg.perfectBonusItems, 0, 16);
                            bonusXp = Math.clamp(fullPerfect ? cfg.fullPerfectBonusXp : cfg.perfectBonusXp, 0, 200);

                            int remaining = bonusItems;
                            int maxStack = Math.max(1, smelted.getMaxStackSize());
                            while (remaining > 0) {
                                int batch = Math.min(remaining, maxStack);
                                giveOrDrop(sp, smelted.copyWithCount(batch));
                                remaining -= batch;
                            }

                            if (bonusXp > 0 && sp.level() instanceof ServerLevel sl) {
                                sl.addFreshEntity(new ExperienceOrb(sl, sp.getX(), sp.getY() + 0.5, sp.getZ() + 0.5, bonusXp));
                                sl.sendParticles(ParticleTypes.FLAME,
                                        furnacePos.getX() + 0.5, furnacePos.getY() + 0.8, furnacePos.getZ() + 0.5,
                                        fullPerfect ? 18 : 10, 0.25, 0.25, 0.25, 0.04);
                            }
                        }

                        String itemName = output.getHoverName().getString();
                        if (bonusItems > 0 || bonusXp > 0) {
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.smelting.result.bonus", itemName, bonusItems, bonusXp).getString(),
                                    true, bonusXp, 0);
                        }
                        return new RhythmSessionHub.OutcomeDetail(
                                Component.translatable("rhythmcraft.smelting.result.vanilla", itemName).getString(),
                                false, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        if (resultSlot.getItem().isEmpty()) {
                            resultSlot.set(smelted.copy());
                            menu.broadcastChanges();
                        } else if (sp != null && sp.isAlive()) {
                            giveOrDrop(sp, smelted.copy());
                        } else if (level != null) {
                            level.addFreshEntity(new ItemEntity(level,
                                    furnacePos.getX() + 0.5, furnacePos.getY() + 1.0, furnacePos.getZ() + 0.5,
                                    smelted.copy()));
                        }
                    }
                }
        );

        if (started) {
            resultSlot.set(ItemStack.EMPTY);
            menu.broadcastChanges();
        }
        return started;
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            RhythmCompat.dropItem(player, stack);
        }
    }
}
