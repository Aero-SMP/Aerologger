package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.BlockTake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks a successful use item instead of right click so dumbasses spamming
 * right click on random shit doesn't generate unneccesary operations
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class BlockUseMixin {
    // This includes sign application, jukebox disk and depots apparently
    @Inject(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/ItemUsedOnLocationTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", ordinal = 0))
    private void aerologger$onUseWithItem(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir, @Local BlockState blockstate, @Local(ordinal = 1) ItemStack itemstack) {
        // putting on or taking off a depot or packager is already logged as item rows
        if (blockstate.getBlock() instanceof BlockTake.Holder) return;

        // ordinal 1 is vanilla's copy from before the use, blockstate is read before the click
        aerologger$logUse(player, level, hitResult.getBlockPos(), blockstate, BuiltInRegistries.ITEM.getKey(itemstack.getItem()).toString());
    }

    // chest door lever button interactions 
    @Inject(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/DefaultBlockInteractionTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)V"))
    private void aerologger$onUseWithoutItem(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir, @Local BlockState blockstate) {
        Block block = blockstate.getBlock();
        // Signs edits are logged through SignTextMixin
        if (block instanceof SignBlock) return;
        // taking a book out of a chiseled bookshelf is logged as an item row through ChiseledBookshelfMixin
        if (block instanceof ChiseledBookShelfBlock) return;

        aerologger$logUse(player, level, hitResult.getBlockPos(), blockstate, null);
    }

    // usedItem is null when the block handled the click itself, with or without an item in hand
    @Unique
    private static void aerologger$logUse(ServerPlayer player, Level level, BlockPos pos, BlockState state, String usedItem) {
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.INTERACT,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                usedItem,
                null,
                null
        ));
    }
}
