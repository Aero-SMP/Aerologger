package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Level.class, priority = 500)
public abstract class ExplosionBreakMixin {

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"))
    private void aerologger$onExplosionBreak(BlockPos pos, BlockState newState, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (level.isClientSide() || !newState.isAir()) return;

        BlockState oldState = level.getBlockState(pos);
        if (oldState.isAir()) return;

        boolean isExplosion = false;
        String breakingAgent = "Explosion";

        for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
            String className = element.getClassName();
            if (className.contains("net.minecraft.world.level.Explosion")) {
                isExplosion = true;
                if (className.contains("PrimedTnt") || className.contains("TNT")) {
                    breakingAgent = "TNT";
                }
                break;
            }
        }

        if (!isExplosion) return;

        String dimension = level.dimension().location().toString();
        String oldBlockId = BuiltInRegistries.BLOCK.getKey(oldState.getBlock()).toString();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                "ENVIRONMENT",
                breakingAgent,
                "break",
                dimension,
                pos.getX(), pos.getY(), pos.getZ(),
                oldBlockId,
                "Destroyed by " + breakingAgent
        ));
    }
}