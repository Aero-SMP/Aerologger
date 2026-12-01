package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fence gates have no toggle helper, useWithoutItem is the player-only path
 */
@Mixin(FenceGateBlock.class)
public abstract class FenceGateToggleMixin {

    @Inject(method = "useWithoutItem", at = @At("RETURN"))
    private void aerologger$onToggle(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir) {
        // vanilla reassigns state before returning, so this is already the new state
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "interact",
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                state.getValue(FenceGateBlock.OPEN) ? "State: Opened" : "State: Closed"
        ));
    }
}
