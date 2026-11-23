package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.asmp.aerologger.event.ServerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SignBlock.class)
public abstract class SignInteractionMixin {

    @Inject(method = "useWithoutItem", at = @At("HEAD"))
    private void aerologger$onUseWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide() && player instanceof ServerPlayer sPlayer) {
            ServerEventListener.SIGN_CACHE.put(pos, new String[]{sPlayer.getUUID().toString(), sPlayer.getGameProfile().getName()});
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void aerologger$onUseItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult, CallbackInfoReturnable<CallbackInfoReturnable<?>> cir) {
        // Handled via useItemOn hook
    }
}