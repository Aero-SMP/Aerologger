package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.StockOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.OptionalInt;

/**
 * Logs at the ticker
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.logistics.stockTicker.StockTickerInteractionHandler")
public abstract class StockTickerUseMixin {

    // empty for a deployer, it can't open screens
    @ModifyExpressionValue(method = "interactWithLogisticsManagerAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;"))
    private static OptionalInt aerologger$onOpen(OptionalInt menu, Player player, Level level, BlockPos pos) {
        if (menu.isPresent()) {
            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID(),
                    player.getGameProfile().getName(),
                    level.dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    Action.INTERACT,
                    aerologger$blockId(level, pos),
                    null,
                    null,
                    null
            ));
        }
        return menu;
    }

    // the price of a shopping list moves from the player into the ticker
    @Inject(method = "interactWithShop", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private static void aerologger$onPay(Player player, Level level, BlockPos pos, ItemStack shoppingList, CallbackInfo ci, @Local List<ItemStack> payment) {
        long time = System.currentTimeMillis();
        for (ItemStack stack : payment) DatabaseManager.queueItemLog(player, pos, aerologger$blockId(level, pos), stack.copy(), Action.ITEM_ADD, time);
    }

    @WrapOperation(method = "interactWithShop", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/stockTicker/StockTickerBlockEntity;broadcastPackageRequest(Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrder;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z"))
    private static boolean aerologger$onShopOrder(@Coerce BlockEntity ticker, @Coerce Object type, @Coerce Object order, @Coerce Object ignoredHandler, String address, Operation<Boolean> original, Player player) {
        StockOrder.log(player, ticker, order, address);
        return original.call(ticker, type, order, ignoredHandler, address);
    }

    @Unique
    private static String aerologger$blockId(Level level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }
}
