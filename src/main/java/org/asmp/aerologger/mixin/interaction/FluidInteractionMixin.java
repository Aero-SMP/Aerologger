package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wraps the bucket calls that change a block
 * so vanilla's own position and result decide what gets logged
 * without requiring a positional raycast.
 */
@Mixin(BucketItem.class)
public abstract class FluidInteractionMixin {

    // waterlogging
    @WrapOperation(
        method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/LiquidBlockContainer;placeLiquid")
    )
    private boolean aerologger$onWaterlog(LiquidBlockContainer container, LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        boolean placed = original.call(container, level, pos, state, fluidState);
        if (placed) aerologger$log(player, Action.WATERLOG, pos, state);
        return placed;
    }

    // a bucket emptied onto a breakable object
    @WrapOperation(
        method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;destroyBlock")
    )
    private boolean aerologger$onFluidReplace(Level level, BlockPos pos, boolean drop, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        if (!(player instanceof ServerPlayer)) return original.call(level, pos, drop);

        BlockState state = level.getBlockState(pos);
        boolean destroyed = original.call(level, pos, drop);
        if (destroyed) aerologger$log(player, Action.BREAK, pos, state);
        return destroyed;
    }

    // water or lava poured out of a bucket
    @WrapOperation(
        method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock")
    )
    private boolean aerologger$onFluidPlace(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        boolean placed = original.call(level, pos, state, flags);
        if (placed) aerologger$log(player, Action.PLACE, pos, state);
        return placed;
    }

    // an empty bucket scooping up water, lava or powder snow, or draining a waterlogged block
    @WrapOperation(
        method = "use",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock")
    )
    private ItemStack aerologger$onPickup(BucketPickup pickup, Player player, LevelAccessor level, BlockPos pos, BlockState state, Operation<ItemStack> original) {
        ItemStack filled = original.call(pickup, player, level, pos, state);
        if (filled.isEmpty()) return filled;

        if (state.getBlock() instanceof LiquidBlockContainer) {
            aerologger$log(player, Action.UNWATERLOG, pos, state);
        } else {
            aerologger$log(player, Action.BREAK, pos, state);
        }
        return filled;
    }

    @Unique
    private static void aerologger$log(Player player, Action action, BlockPos pos, BlockState state) {
        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.isFakePlayer()) return;

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                serverPlayer.getUUID(),
                serverPlayer.getGameProfile().getName(),
                serverPlayer.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                action,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                null,
                null,
                null
        ));
    }
}
