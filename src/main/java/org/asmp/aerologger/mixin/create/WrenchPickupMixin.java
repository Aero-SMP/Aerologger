package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.event.BlockEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Logs hoppers, rails, redstone and other blocks without wrench code of their own picked up by sneaking with a wrench
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.equipment.wrench.WrenchItem")
public abstract class WrenchPickupMixin {

    @Inject(method = "onItemUseOnOther", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private void aerologger$onWrenchPickup(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir, @Local BlockState state) {
        BlockEventListener.logWrenchBreak(context, state);
    }
}
