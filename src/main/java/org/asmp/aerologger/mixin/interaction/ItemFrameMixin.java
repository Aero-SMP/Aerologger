package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Item frames have no menu, so putting an item in, taking it out and breaking the frame are logged here
 */
@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {

    // right clicking an empty frame puts one of the held items in
    @Inject(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$put(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        aerologger$write(player, player.getItemInHand(hand).copyWithCount(1), Action.ITEM_ADD);
    }

    // punching the frame knocks its item out, breaking the frame drops the item and the frame
    @Inject(method = "dropItem(Lnet/minecraft/world/entity/Entity;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$drop(Entity entity, boolean dropSelf, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        ItemFrame frame = (ItemFrame) (Object) this;
        if (!frame.getItem().isEmpty()) aerologger$write(player, frame.getItem().copy(), Action.ITEM_REMOVE);
        if (dropSelf) PlayerEventListener.logKill(player, frame);
    }

    @Unique
    private void aerologger$write(Player player, ItemStack stack, Action action) {
        ItemFrame frame = (ItemFrame) (Object) this;
        DatabaseManager.queueItemLog(player, frame.blockPosition(), BuiltInRegistries.ENTITY_TYPE.getKey(frame.getType()).toString(), stack, action, System.currentTimeMillis());
    }
}
