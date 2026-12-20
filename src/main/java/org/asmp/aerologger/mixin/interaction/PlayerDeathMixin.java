package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A player dying, also writes the kill when a player did it since a dying player never tells its killer like a mob does
 */
@Mixin(ServerPlayer.class)
public abstract class PlayerDeathMixin {

    @WrapOperation(method = "die", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/CommonHooks;onLivingDeath(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean aerologger$died(LivingEntity victim, DamageSource cause, Operation<Boolean> original) {
        // true when another mod cancelled the death
        if (original.call(victim, cause)) return true;
        if (cause.getEntity() instanceof Player killer) PlayerEventListener.logKill(killer, victim);
        PlayerEventListener.logDeath((Player) victim, cause);
        return false;
    }
}
