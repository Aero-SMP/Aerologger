package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Level.class, priority = 700)
public abstract class FluidBreakMixin {

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"))
    private void aerologger$onFluidOrBlockOverwrite(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (level.isClientSide()) return;

        BlockState oldState = level.getBlockState(pos);
        if (oldState.isAir() || state.isAir() || oldState.equals(state)) return;

        String overwritingAgent;

        if (!state.getFluidState().isEmpty() && oldState.getFluidState().isEmpty()) {
            ResourceLocation fluidLoc = BuiltInRegistries.FLUID.getKey(state.getFluidState().getType());
            overwritingAgent = aeroLogger$formatName(fluidLoc.getPath());
        } else if (state.getBlock() != oldState.getBlock()) {
            ResourceLocation blockLoc = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            overwritingAgent = aeroLogger$formatName(blockLoc.getPath());
        } else {
            return;
        }

        String dimension = level.dimension().location().toString();
        String oldBlockId = BuiltInRegistries.BLOCK.getKey(oldState.getBlock()).toString();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                "ENVIRONMENT",
                overwritingAgent,
                "break",
                dimension,
                pos.getX(), pos.getY(), pos.getZ(),
                oldBlockId,
                "Overwritten by " + overwritingAgent
        ));
    }

    @Unique
    private String aeroLogger$formatName(String path) {
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            sb.append(Character.toUpperCase(parts[i].charAt(0)))
                    .append(parts[i].substring(1));
            if (i < parts.length - 1) {
                sb.append(" ");
            }
        }
        return sb.toString();
    }
}