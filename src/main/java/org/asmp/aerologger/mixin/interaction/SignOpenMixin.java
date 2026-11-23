package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.asmp.aerologger.event.ServerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class SignOpenMixin {

    @Unique
    private void aerologger$onOpenSign(net.minecraft.world.level.block.entity.SignBlockEntity sign, boolean isFrontText, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        BlockPos pos = sign.getBlockPos();
        ServerEventListener.SIGN_CACHE.put(pos, new String[]{player.getUUID().toString(), player.getGameProfile().getName()});
    }
}