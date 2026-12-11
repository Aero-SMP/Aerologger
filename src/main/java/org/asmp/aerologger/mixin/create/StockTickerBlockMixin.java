package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * Logs shop payments taken out by right clicking the stock ticker
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.logistics.stockTicker.StockTickerBlock")
public abstract class StockTickerBlockMixin {

    // one click empties all 27 payment slots, most of them have nothing in them
    @ModifyExpressionValue(method = "lambda$useItemOn$0", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/foundation/item/SmartInventory;extractItem(IIZ)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack aerologger$onTakePayment(ItemStack taken, Player player, Level level, @Coerce BlockEntity ticker) {
        if (!taken.isEmpty()) DatabaseManager.queueItemLog(player, ticker.getBlockPos(), BuiltInRegistries.BLOCK.getKey(ticker.getBlockState().getBlock()).toString(), taken.copy(), Action.ITEM_REMOVE, System.currentTimeMillis());
        return taken;
    }
}
