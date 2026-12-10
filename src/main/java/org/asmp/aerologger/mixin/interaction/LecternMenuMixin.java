package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.util.LecternLink;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Taking the book with the lectern's Take Book button moves it straight into the inventory
 */
@Mixin(LecternMenu.class)
public abstract class LecternMenuMixin implements LecternLink {

    @Unique
    private BlockEntity aerologger$lectern;

    @Override
    public void aerologger$setLectern(BlockEntity lectern) {
        aerologger$lectern = lectern;
    }

    @WrapOperation(method = "clickMenuButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;removeItemNoUpdate(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack aerologger$take(Container lectern, int slot, Operation<ItemStack> original, @Local(argsOnly = true) Player player) {
        ItemStack book = original.call(lectern, slot);
        // empty when another player with the same lectern open took the book first
        if (!book.isEmpty()) DatabaseManager.queueItemLog(player, aerologger$lectern.getBlockPos(), BuiltInRegistries.BLOCK.getKey(aerologger$lectern.getBlockState().getBlock()).toString(), book.copy(), Action.ITEM_REMOVE, System.currentTimeMillis());
        return book;
    }
}
