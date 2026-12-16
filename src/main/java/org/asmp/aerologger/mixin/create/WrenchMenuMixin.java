package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Logs blocks changed through the wrench rotation menu
 * The client sends the whole block state
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.contraptions.wrench.RadialWrenchMenuSubmitPacket")
public abstract class WrenchMenuMixin {

    @WrapOperation(method = "handle", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/kinetics/base/KineticBlockEntity;switchToBlockState(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void aerologger$onMenuSubmit(Level level, BlockPos pos, BlockState state, Operation<Void> original, ServerPlayer player) {
        BlockState before = level.getBlockState(pos);
        original.call(level, pos, state);
        BlockState after = level.getBlockState(pos);

        // a ladder turned away from its wall or one half of a bed disappears
        if (after.isAir()) {
            aerologger$log(player, Action.BREAK, pos, before);
            return;
        }

        boolean wet = !after.getFluidState().isEmpty();
        if (wet == before.getFluidState().isEmpty()) aerologger$log(player, wet ? Action.WATERLOG : Action.UNWATERLOG, pos, after);
        // anything besides the water changed
        if (before.trySetValue(BlockStateProperties.WATERLOGGED, wet) != after) aerologger$log(player, Action.PLACE, pos, after);
    }

    @Unique
    private static void aerologger$log(ServerPlayer player, Action action, BlockPos pos, BlockState state) {
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                action,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                null,
                null,
                null
        ));
    }
}
