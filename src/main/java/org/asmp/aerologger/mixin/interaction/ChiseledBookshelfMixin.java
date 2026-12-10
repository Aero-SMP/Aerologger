package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Taking a book out of a chiseled bookshelf moves it straight into the inventory, there is no menu
 */
@Mixin(ChiseledBookShelfBlock.class)
public abstract class ChiseledBookshelfMixin {

    @WrapOperation(method = "removeBook", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity;removeItem(II)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack aerologger$take(ChiseledBookShelfBlockEntity shelf, int slot, int amount, Operation<ItemStack> original, @Local(argsOnly = true) Player player) {
        ItemStack book = original.call(shelf, slot, amount);
        DatabaseManager.queueItemLog(player, shelf.getBlockPos(), BuiltInRegistries.BLOCK.getKey(shelf.getBlockState().getBlock()).toString(), book.copy(), Action.ITEM_REMOVE, System.currentTimeMillis());
        return book;
    }
}
