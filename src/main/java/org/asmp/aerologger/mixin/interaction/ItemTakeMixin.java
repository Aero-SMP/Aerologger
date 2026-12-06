package org.asmp.aerologger.mixin.interaction;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.util.BlockTake;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Logs depots, belts and packagers through the method target
 */
@Mixin(Inventory.class)
public abstract class ItemTakeMixin {
    @Shadow @Final public Player player;

    // a depot hands back all 8 of its output slots on every click so we skip the empty ones
    @Inject(method = "placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;Z)V", at = @At("HEAD"))
    private void aerologger$onTake(ItemStack stack, boolean sendPacket, CallbackInfo ci) {
        if (BlockTake.player == player && !stack.isEmpty()) BlockTake.write(stack.copy(), Action.ITEM_REMOVE);
    }
}
