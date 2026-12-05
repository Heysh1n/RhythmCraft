package com.hs1n.rhythmcraft.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {
    @Unique
    private static final String[] RHYTHMCRAFT$ROMAN = {
            "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"
    };

    @Inject(method = "getFullname(Lnet/minecraft/core/Holder;I)Lnet/minecraft/network/chat/Component;", at = @At("HEAD"), cancellable = true)
    private static void rhythmcraft$romanNumeralsUpToTen(Holder<Enchantment> holder, int level, CallbackInfoReturnable<Component> cir) {
        if (level < 6 || level >= RHYTHMCRAFT$ROMAN.length) return;
        MutableComponent name = holder.value().description().copy();
        ChatFormatting color = holder.is(EnchantmentTags.CURSE) ? ChatFormatting.RED : ChatFormatting.GRAY;
        ComponentUtils.mergeStyles(name, Style.EMPTY.withColor(color));
        name.append(CommonComponents.SPACE).append(Component.literal(RHYTHMCRAFT$ROMAN[level]));
        cir.setReturnValue(name);
    }
}
