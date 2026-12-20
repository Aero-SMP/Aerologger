package org.asmp.aerologger.mixin.interaction;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import org.asmp.aerologger.event.BlockEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Log where the tnt exploded
 */
@Mixin({PrimedTnt.class, MinecartTNT.class})
public abstract class TntExplodeMixin {

    @Inject(method = {"explode()V", "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"))
    private void aerologger$explode(CallbackInfo ci) {
        BlockEventListener.logExplosion((Entity) (Object) this);
    }
}
