package org.asmp.aerologger.mixin.exposure;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * photo frames from exposure
 */
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.world.entity.PhotographFrameEntity")
public abstract class PhotographFrameMixin {

    @Shadow
    public abstract ItemStack getItem();

    @Inject(method = "interact", at = @At(value = "INVOKE", target = "Lio/github/mortuusars/exposure/world/entity/PhotographFrameEntity;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$put(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        aerologger$write(player, player.getItemInHand(hand).copy(), Action.ITEM_ADD);
    }

    @Inject(method = "dropItem(Lnet/minecraft/world/entity/Entity;Z)V", at = @At(value = "INVOKE", target = "Lio/github/mortuusars/exposure/world/entity/PhotographFrameEntity;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$drop(Entity entity, boolean dropSelf, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        if (!getItem().isEmpty()) aerologger$write(player, getItem().copy(), Action.ITEM_REMOVE);
        if (dropSelf) PlayerEventListener.logKill(player, (Entity) (Object) this);
    }

    @Unique
    private void aerologger$write(Player player, ItemStack stack, Action action) {
        Entity frame = (Entity) (Object) this;
        DatabaseManager.queueItemLog(player, frame.blockPosition(), BuiltInRegistries.ENTITY_TYPE.getKey(frame.getType()).toString(), stack, action, System.currentTimeMillis());
    }
}
