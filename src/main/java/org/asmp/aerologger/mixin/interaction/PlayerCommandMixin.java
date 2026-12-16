package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Listen to player commands
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerCommandMixin {

    @Shadow public ServerPlayer player;

    // commands carrying a message such as /msg arrive signed, all others unsigned
    @WrapOperation(method = {"performUnsignedChatCommand", "performSignedChatCommand"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/Commands;performCommand(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)V"))
    private void aerologger$command(Commands commands, ParseResults<CommandSourceStack> parsed, String command, Operation<Void> original) {
        PlayerEventListener.logCommand(player, command);
        original.call(commands, parsed, command);
    }
}
