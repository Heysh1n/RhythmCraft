package com.hs1n.rhythmcraft.feature.trading;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.MerchantMenuAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;

public final class TradingFeature {
    private TradingFeature() {}

    public static boolean tryStart(ServerPlayer player, MerchantMenu menu) {
        RhythmCraftConfig.TradingConfig cfg = RhythmCraftConfig.get().trading;
        if (!cfg.enabled || RhythmSessionHub.hasAnySession(player.getUUID())) return false;

        MerchantMenuAccessor acc = (MerchantMenuAccessor) menu;
        Merchant trader = acc.rhythmcraft$trader();
        MerchantContainer tradeContainer = acc.rhythmcraft$tradeContainer();
        if (trader == null || tradeContainer == null) return false;

        MerchantOffer offer = tradeContainer.getActiveOffer();
        if (offer == null || offer.isOutOfStock() || tradeContainer.getItem(2).isEmpty()) return false;

        ItemStack before0 = tradeContainer.getItem(0).copy();
        ItemStack before1 = tradeContainer.getItem(1).copy();
        ItemStack rem0 = before0.copy();
        ItemStack rem1 = before1.copy();

        boolean normalOrder = offer.take(rem0, rem1);
        boolean swappedOrder = false;
        if (!normalOrder) {
            rem0 = before0.copy();
            rem1 = before1.copy();
            swappedOrder = offer.take(rem1, rem0);
        }
        if (!normalOrder && !swappedOrder) return false;

        ItemStack spent0 = diffStack(before0, rem0);
        ItemStack spent1 = diffStack(before1, rem1);
        ItemStack primarySpent = swappedOrder ? spent1 : spent0;
        ServerLevel level = player.level() instanceof ServerLevel sl ? sl : null;
        BlockPos tradePos = player.blockPosition().immutable();

        ItemStack finalRem0 = rem0;
        ItemStack finalRem1 = rem1;

        boolean started = RhythmSessionHub.start(
                player, RhythmFeatureType.TRADING, cfg,
                RhythmFeatureType.TRADING.translationKey(), cfg.timbre,
                cfg.baseBpm, cfg.baseDurationSec, 0.74, 0.14, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        if (offer.isOutOfStock()) {
                            returnPayments(sp, level, tradePos, spent0, spent1);
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.trading.result.refunded").getString(), false, 0, 0);
                        }

                        ItemStack traded = offer.assemble();
                        trader.notifyTrade(offer);
                        sp.awardStat(Stats.TRADED_WITH_VILLAGER);
                        trader.overrideXp(trader.getVillagerXp() + offer.getXp());
                        giveOrDrop(sp, traded);

                        boolean fullPerfect = eval.outcome().isFullPerfect();
                        boolean perfect = eval.outcome().isPerfectOrBetter();
                        int refundedCount = 0;
                        int bonusEmeralds = 0;
                        int bonusXp = 0;

                        if (perfect) {
                            double discount = Math.clamp(fullPerfect ? cfg.fullPerfectDiscountRefund : cfg.perfectDiscountRefund, 0.0, 0.9);
                            if (!primarySpent.isEmpty() && primarySpent.getCount() > 1 && discount > 0.0) {
                                refundedCount = Math.min(primarySpent.getCount() - 1, Math.max(1, (int) Math.round(primarySpent.getCount() * discount)));
                                giveOrDrop(sp, primarySpent.copyWithCount(refundedCount));
                            }

                            bonusEmeralds = Math.clamp(fullPerfect ? cfg.fullPerfectBonusEmeralds : cfg.perfectBonusEmeralds, 0, 16);
                            if (bonusEmeralds > 0) {
                                giveOrDrop(sp, new ItemStack(Items.EMERALD, bonusEmeralds));
                            }

                            bonusXp = Math.clamp(fullPerfect ? cfg.fullPerfectBonusXp : cfg.perfectBonusXp, 0, 200);
                            if (bonusXp > 0 && sp.level() instanceof ServerLevel sl) {
                                sl.addFreshEntity(new ExperienceOrb(sl, sp.getX(), sp.getY() + 0.5, sp.getZ() + 0.5, bonusXp));
                                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                        sp.getX(), sp.getY() + 1.0, sp.getZ(),
                                        fullPerfect ? 16 : 8, 0.4, 0.4, 0.4, 0.05);
                            }
                        }

                        String tradedName = traded.getHoverName().getString();
                        if (refundedCount > 0 || bonusEmeralds > 0 || bonusXp > 0) {
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.trading.result.bonus",
                                            tradedName, refundedCount, bonusEmeralds, bonusXp).getString(),
                                    true, bonusXp, 0);
                        }
                        return new RhythmSessionHub.OutcomeDetail(
                                Component.translatable("rhythmcraft.trading.result.vanilla", tradedName).getString(),
                                false, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                        returnPayments(sp, level, tradePos, spent0, spent1);
                    }
                }
        );

        if (started) {
            tradeContainer.setItem(0, finalRem0);
            tradeContainer.setItem(1, finalRem1);
            tradeContainer.updateSellItem();
            menu.broadcastChanges();
        }
        return started;
    }

    private static ItemStack diffStack(ItemStack before, ItemStack after) {
        if (before.isEmpty()) return ItemStack.EMPTY;
        int spent = before.getCount() - (after.isEmpty() ? 0 : after.getCount());
        return spent > 0 ? before.copyWithCount(spent) : ItemStack.EMPTY;
    }

    private static void returnPayments(ServerPlayer sp, ServerLevel level, BlockPos pos, ItemStack p0, ItemStack p1) {
        if (sp != null && sp.isAlive()) {
            giveOrDrop(sp, p0.copy());
            giveOrDrop(sp, p1.copy());
        } else if (level != null) {
            if (!p0.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, p0.copy()));
            if (!p1.isEmpty()) level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, p1.copy()));
        }
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
