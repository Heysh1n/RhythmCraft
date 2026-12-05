package com.hs1n.rhythmcraft.feature.brewing;

import com.hs1n.rhythmcraft.config.RhythmCraftConfig;
import com.hs1n.rhythmcraft.core.HitRating;
import com.hs1n.rhythmcraft.core.RhythmFeatureType;
import com.hs1n.rhythmcraft.core.RhythmSessionHub;
import com.hs1n.rhythmcraft.mixin.BrewingStandAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class BrewingFeature {
    private BrewingFeature() {}

    public static boolean tryStart(ServerPlayer player, ServerLevel level, BlockPos pos, InteractionHand hand) {
        RhythmCraftConfig.BrewingConfig cfg = RhythmCraftConfig.get().brewing;
        if (!cfg.enabled || hand != InteractionHand.MAIN_HAND) return false;
        if (RhythmSessionHub.hasAnySession(player.getUUID())) return false;
        if (!(level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand)) return false;

        BrewingStandAccessor acc = (BrewingStandAccessor) stand;
        if (acc.rhythmcraft$brewTime() <= 0) return false;
        if (!player.isShiftKeyDown() && !player.getMainHandItem().isEmpty()) return false;

        BlockPos targetPos = pos.immutable();
        return RhythmSessionHub.start(
                player, RhythmFeatureType.BREWING, cfg,
                RhythmFeatureType.BREWING.translationKey(), cfg.timbre,
                cfg.baseBpm, cfg.baseDurationSec, 0.76, 0.18, cfg.duelFeintRatio,
                new RhythmSessionHub.SessionHandler() {
                    @Override
                    public boolean validateTick(ServerPlayer sp) {
                        if (sp.level() != level || sp.blockPosition().distSqr(targetPos) > 100.0) return false;
                        return level.getBlockEntity(targetPos) instanceof BrewingStandBlockEntity be
                                && ((BrewingStandAccessor) be).rhythmcraft$brewTime() > 0;
                    }

                    @Override
                    public RhythmSessionHub.OutcomeDetail onComplete(ServerPlayer sp, HitRating.EvalResult eval) {
                        if (!eval.outcome().isSuccess()) {
                            return new RhythmSessionHub.OutcomeDetail(
                                    Component.translatable("rhythmcraft.brewing.result.vanilla").getString(), false, 0, 0);
                        }
                        if (!(level.getBlockEntity(targetPos) instanceof BrewingStandBlockEntity be)) {
                            return new RhythmSessionHub.OutcomeDetail("", false, 0, 0);
                        }

                        BrewingStandAccessor beAcc = (BrewingStandAccessor) be;
                        NonNullList<ItemStack> items = beAcc.rhythmcraft$items();
                        boolean brewedNow = false;
                        if (beAcc.rhythmcraft$brewTime() > 0 && BrewingStandAccessor.rhythmcraft$isBrewable(level.potionBrewing(), items)) {
                            beAcc.rhythmcraft$setBrewTime(0);
                            BrewingStandAccessor.rhythmcraft$doBrew(level, targetPos, items);
                            brewedNow = true;
                        }

                        boolean fullPerfect = eval.outcome().isFullPerfect();
                        boolean perfect = eval.outcome().isPerfectOrBetter();
                        boolean enhanced = false;
                        if (brewedNow && perfect) {
                            for (int i = 0; i < 3; i++) {
                                if (upgradePotion(items.get(i), fullPerfect, cfg)) {
                                    enhanced = true;
                                }
                            }
                        }

                        boolean duplicated = false;
                        if (brewedNow) {
                            double dupChance = fullPerfect
                                    ? Math.clamp(cfg.perfectBonusPotionChance, 0.0, 1.0)
                                    : (eval.outcome() == HitRating.Outcome.SUCCESS ? Math.clamp(cfg.bonusPotionChance, 0.0, 1.0) : 0.0);
                            if (dupChance > 0.0 && level.getRandom().nextDouble() < dupChance) {
                                int emptySlot = -1;
                                ItemStack template = ItemStack.EMPTY;
                                for (int i = 0; i < 3; i++) {
                                    ItemStack s = items.get(i);
                                    if (s.isEmpty() && emptySlot < 0) emptySlot = i;
                                    else if (!s.isEmpty() && template.isEmpty()) template = s;
                                }
                                if (!template.isEmpty()) {
                                    if (emptySlot >= 0) {
                                        items.set(emptySlot, template.copyWithCount(1));
                                        duplicated = true;
                                    } else if (fullPerfect) {
                                        ItemStack copy = template.copyWithCount(1);
                                        if (!sp.getInventory().add(copy)) {
                                            sp.drop(copy, false);
                                        }
                                        duplicated = true;
                                    }
                                }
                            }
                        }

                        be.setChanged();
                        level.sendBlockUpdated(targetPos, be.getBlockState(), be.getBlockState(), 3);
                        level.sendParticles(ParticleTypes.WITCH, targetPos.getX() + 0.5, targetPos.getY() + 0.8, targetPos.getZ() + 0.5,
                                (enhanced || duplicated) ? 22 : 12, 0.25, 0.25, 0.25, 0.05);

                        String key;
                        if (enhanced && duplicated) key = "rhythmcraft.brewing.result.full_perfect";
                        else if (enhanced) key = "rhythmcraft.brewing.result.enhanced";
                        else if (duplicated) key = "rhythmcraft.brewing.result.bonus";
                        else key = "rhythmcraft.brewing.result.instant";
                        return new RhythmSessionHub.OutcomeDetail(Component.translatable(key).getString(), enhanced || duplicated, 0, 0);
                    }

                    @Override
                    public void onAbort(ServerPlayer sp, boolean disconnected) {
                    }
                }
        );
    }

    private static boolean upgradePotion(ItemStack stack, boolean fullPerfect, RhythmCraftConfig.BrewingConfig cfg) {
        if (stack == null || stack.isEmpty()) return false;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;

        List<MobEffectInstance> base = new ArrayList<>();
        contents.getAllEffects().forEach(base::add);
        if (base.isEmpty()) return false;

        int ampCap = Math.clamp(cfg.maxEffectAmplifierCap, 0, 10);
        double durMult = 1.0 + Math.clamp(cfg.perfectDurationBoost, 0.0, 2.0);
        List<MobEffectInstance> upgraded = new ArrayList<>(base.size());
        boolean changed = false;

        for (MobEffectInstance eff : base) {
            int dur = eff.getDuration();
            int amp = eff.getAmplifier();
            boolean instant = dur <= 1 || eff.isInfiniteDuration();
            int newDur = dur;
            int newAmp = amp;

            if (fullPerfect) {
                if (amp < ampCap) {
                    newAmp = amp + 1;
                    changed = true;
                } else if (!instant) {
                    newDur = Math.max(dur + 1, (int) Math.round(dur * durMult));
                    changed = true;
                }
            } else {
                if (instant || (dur >= 3600 && amp < ampCap)) {
                    if (amp < ampCap) {
                        newAmp = amp + 1;
                        changed = true;
                    }
                } else {
                    newDur = Math.max(dur + 1, (int) Math.round(dur * durMult));
                    changed = true;
                }
            }
            upgraded.add(new MobEffectInstance(eff.getEffect(), newDur, newAmp, eff.isAmbient(), eff.isVisible(), eff.showIcon()));
        }

        if (!changed) return false;
        Optional<String> preservedName = contents.customName()
                .or(() -> contents.potion().map(p -> p.value().name()));
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(
                Optional.empty(),
                Optional.of(contents.getColor()),
                upgraded,
                preservedName
        ));
        return true;
    }
}
