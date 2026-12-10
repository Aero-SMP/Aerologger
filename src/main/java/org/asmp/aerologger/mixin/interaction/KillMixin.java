package org.asmp.aerologger.mixin.interaction;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A player or deployer killing a mob, other deaths never reach this
 */
@Mixin(Player.class)
public abstract class KillMixin {

    @Inject(method = "killedEntity", at = @At("HEAD"))
    private void aerologger$kill(ServerLevel level, LivingEntity victim, CallbackInfoReturnable<Boolean> cir) {
        PlayerEventListener.logKill((Player) (Object) this, victim);
    }
}
