package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin into fluid spread instead of listening for block changes
 */
@Mixin(FlowingFluid.class)
public abstract class FluidSpreadMixin {

    // only reached when the fluid flows into a block that isn't air or waterloggable
    @Inject(method = "spreadTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FlowingFluid;beforeDestroyingBlock(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void aerologger$onSpreadTo(LevelAccessor levelAccessor, BlockPos pos, BlockState blockState, Direction direction, FluidState fluidState, CallbackInfo ci) {
        Level level = (Level) levelAccessor;

        // water flowing into lava replaces the lava, no block is broken
        if (!blockState.getFluidState().isEmpty()) return;

        // the actor is the source fluid's id, so flowing and still water both log as minecraft:water
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                null,
                BuiltInRegistries.FLUID.getKey(((FlowingFluid) (Object) this).getSource()).toString(),
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.BREAK,
                BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString(),
                null,
                null,
                null
        ));
    }
}
