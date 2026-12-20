package org.asmp.aerologger.mixin.interaction;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import org.asmp.aerologger.event.BlockEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Log where the creeper blew up
 */
@Mixin(Creeper.class)
public abstract class CreeperExplodeMixin {

    @Inject(method = "explodeCreeper", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"))
    private void aerologger$explode(CallbackInfo ci) {
        BlockEventListener.logExplosion((Entity) (Object) this);
    }
}
