package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({DoorBlock.class, TrapDoorBlock.class, FenceGateBlock.class})
public abstract class DoorToggleMixin {

    @Inject(method = "useWithoutItem", at = @At("RETURN"))
    private void aerologger$onDoorToggle(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide() && cir.getReturnValue().consumesAction() && player instanceof ServerPlayer sPlayer) {
            // The 'state' parameter is the state before interaction, so we invert it for the new state
            boolean wasOpen = state.getValue(BlockStateProperties.OPEN);
            String newState = wasOpen ? "Closed" : "Opened";

            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            String dimension = level.dimension().location().toString();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    sPlayer.getUUID().toString(),
                    sPlayer.getGameProfile().getName(),
                    "interact",
                    dimension,
                    pos.getX(), pos.getY(), pos.getZ(),
                    blockId,
                    "State: " + newState
            ));
        }
    }
}