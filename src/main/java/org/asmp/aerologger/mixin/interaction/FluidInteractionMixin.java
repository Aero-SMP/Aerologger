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
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wraps the bucket calls that change a block's waterlogged state, 
 * so vanilla's own position and result decide what gets logged
 * without requiring a positional raycast.
 */
@Mixin(BucketItem.class)
public abstract class FluidInteractionMixin {

    @WrapOperation(
        method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/LiquidBlockContainer;placeLiquid")
    )
    private boolean aerologger$onWaterlog(LiquidBlockContainer container, LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        boolean placed = original.call(container, level, pos, state, fluidState);
        if (placed) aerologger$logwater(player, pos, state, "waterlogged");
        return placed;
    }

    @WrapOperation(
        method = "use",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock")
    )
    private ItemStack aerologger$onUnwaterlog(BucketPickup pickup, Player player, LevelAccessor level, BlockPos pos, BlockState state, Operation<ItemStack> original) {
        ItemStack filled = original.call(pickup, player, level, pos, state);
        if (!filled.isEmpty() && state.getBlock() instanceof LiquidBlockContainer) aerologger$logwater(player, pos, state, "unwaterlogged");
        return filled;
    }

    @Unique
    private static void aerologger$logwater(Player player, BlockPos pos, BlockState state, String change) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                serverPlayer.getUUID().toString(),
                serverPlayer.getGameProfile().getName(),
                "waterlog",
                serverPlayer.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                change
        ));
    }
}
