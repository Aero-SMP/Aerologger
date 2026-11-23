package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
public abstract class FluidInteractionMixin {

    @Inject(method = "use", at = @At("RETURN"))
    private void aerologger$onBucketUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) return;

        // Only log if the fluid action was successful
        if (cir.getReturnValue().getResult().consumesAction()) {
            ItemStack stack = player.getItemInHand(hand);
            Item item = stack.getItem();

            boolean isEmptyBucket = (item == Items.BUCKET);

            BlockHitResult hit = Item.getPlayerPOVHitResult(
                    level, player,
                    isEmptyBucket ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE
            );

            if (hit.getType() != HitResult.Type.BLOCK) return;

            BlockPos clickedPos = hit.getBlockPos();
            BlockPos targetPos = clickedPos.relative(hit.getDirection());
            String dimension = level.dimension().location().toString();

            if (isEmptyBucket) {
                BlockState targetState = level.getBlockState(clickedPos);
                if (!targetState.getFluidState().isEmpty()) {
                    String fluidId = BuiltInRegistries.FLUID.getKey(targetState.getFluidState().getType()).toString();
                    DatabaseManager.queueLog(new LogRecord(System.currentTimeMillis(), serverPlayer.getUUID().toString(), serverPlayer.getGameProfile().getName(), "bucket-fill", dimension, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ(), fluidId, "Picked up fluid: " + fluidId));
                }
            } else {
                String bucketItemId = BuiltInRegistries.ITEM.getKey(item).toString();
                DatabaseManager.queueLog(new LogRecord(System.currentTimeMillis(), serverPlayer.getUUID().toString(), serverPlayer.getGameProfile().getName(), "bucket-empty", dimension, targetPos.getX(), targetPos.getY(), targetPos.getZ(), bucketItemId, "Placed fluid via: " + bucketItemId));
            }
        }
    }
}