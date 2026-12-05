package com.hs1n.rhythmcraft.feature.fishing;

import com.hs1n.rhythmcraft.core.RhythmMode;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.UUID;

public final class FishingSession {
    public final UUID playerId;
    public final int hookEntityId;
    public final Vec3 hookAnchorPos;
    public final WeakReference<FishingHook> hookRef;
    public final WeakReference<ServerLevel> levelRef;
    public final InteractionHand rodHand;
    public final int initialSlot;
    public final float hookLuck;
    public final RhythmMode mode;
    public final FishingTier tier;
    public final String timbreName;
    public final List<ItemStack> preRolledLoot;
    public final double perfectBonusDropChance;
    public final boolean allowInCreative;
    public final boolean abortOnDamage;
    public final boolean announceRareCatch;
    public final int waterLostGraceTicks;
    public int outOfWaterStreakTicks;
    public String invalidFinishReason = "rhythmcraft.fishing.abort.hook_lost";
    public volatile boolean finished;

    public FishingSession(
            UUID playerId, FishingHook hook, ServerLevel level,
            InteractionHand rodHand, int initialSlot, float hookLuck,
            RhythmMode mode, FishingTier tier, String timbreName,
            List<ItemStack> preRolledLoot, double perfectBonusDropChance,
            boolean allowInCreative, boolean abortOnDamage, boolean announceRareCatch,
            int waterLostGraceTicks
    ) {
        this.playerId = playerId;
        this.hookEntityId = hook.getId();
        this.hookAnchorPos = hook.position();
        this.hookRef = new WeakReference<>(hook);
        this.levelRef = new WeakReference<>(level);
        this.rodHand = rodHand;
        this.initialSlot = initialSlot;
        this.hookLuck = hookLuck;
        this.mode = mode;
        this.tier = tier;
        this.timbreName = timbreName;
        this.preRolledLoot = preRolledLoot;
        this.perfectBonusDropChance = perfectBonusDropChance;
        this.allowInCreative = allowInCreative;
        this.abortOnDamage = abortOnDamage;
        this.announceRareCatch = announceRareCatch;
        this.waterLostGraceTicks = waterLostGraceTicks;
    }
}
