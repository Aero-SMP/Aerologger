package org.asmp.aerologger.mixin.create;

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
 * Logs Create blocks picked up by sneaking with a wrench
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.equipment.wrench.IWrenchable")
public interface WrenchBreakMixin {

    @Inject(method = "onSneakWrenched", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private void aerologger$onWrenchBreak(BlockState state, UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        BlockEventListener.logWrenchBreak(context, state);
    }
}
