package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.event.BlockEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Logs blocks wrenched out of Copycats+ copycats
 */
@Pseudo
@Mixin(
    targets = {
        "com.copycatsplus.copycats.foundation.copycat.ICopycatBlock",
        "com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlock"
    }
)
public interface CopycatWrenchMixin {

    // creative players get no item back but still empty the copycat
    @Inject(method = "onWrenched", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isCreative()Z"))
    private void aerologger$onTakeMaterial(BlockState state, UseOnContext context, CallbackInfoReturnable<InteractionResult> cir, @Local ItemStack material) {
        BlockEventListener.logCopycatTake(context, material);
    }
}
