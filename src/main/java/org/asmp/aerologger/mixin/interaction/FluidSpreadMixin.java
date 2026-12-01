package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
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

    @Inject(method = "spreadTo", at = @At("HEAD"))
    private void aerologger$onSpreadTo(LevelAccessor levelAccessor, BlockPos pos, BlockState blockState, Direction direction, FluidState fluidState, CallbackInfo ci) {
        if (blockState.isAir()) return;
        Level level = (Level) levelAccessor;

        // very niche guard against having two sources spawning a waterlogged source inbetween them
        if (blockState.getBlock() instanceof LiquidBlockContainer) return;
        if (!blockState.getFluidState().isEmpty()) return;

        String agent = fluidState.getType().getFluidType().getDescription().getString();
        String dimension = level.dimension().location().toString();
        String oldBlockId = BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                "ENVIRONMENT",
                agent,
                "break",
                dimension,
                pos.getX(), pos.getY(), pos.getZ(),
                oldBlockId,
                "Overwritten by " + agent
        ));
    }
}
