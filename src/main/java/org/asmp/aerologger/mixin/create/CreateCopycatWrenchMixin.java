package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.asmp.aerologger.event.BlockEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Logs blocks wrenched out of Create's own copycat panel and step
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.decoration.copycat.CopycatBlock")
public abstract class CreateCopycatWrenchMixin {

    // creative players get no item back but still empty the copycat
    @Inject(method = "lambda$onWrenched$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isCreative()Z"))
    private static void aerologger$onTakeMaterial(CallbackInfoReturnable<InteractionResult> cir, @Local(argsOnly = true) UseOnContext context, @Local ItemStack material) {
        BlockEventListener.logCopycatTake(context, material);
    }
}
