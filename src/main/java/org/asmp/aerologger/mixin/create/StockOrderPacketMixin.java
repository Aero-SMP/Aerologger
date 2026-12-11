package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.util.StockOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * Logs orders sent from the stock ticker's request screen
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.logistics.stockTicker.PackageOrderRequestPacket")
public abstract class StockOrderPacketMixin {

    // closing the screen sends an empty order, that one and an order a full packager refuses come back false
    @WrapOperation(method = "applySettings(Lnet/minecraft/server/level/ServerPlayer;Lcom/simibubi/create/content/logistics/stockTicker/StockTickerBlockEntity;)V", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/logistics/stockTicker/StockTickerBlockEntity;broadcastPackageRequest(Lcom/simibubi/create/content/logistics/packagerLink/LogisticallyLinkedBehaviour$RequestType;Lcom/simibubi/create/content/logistics/stockTicker/PackageOrderWithCrafts;Lcom/simibubi/create/content/logistics/packager/IdentifiedInventory;Ljava/lang/String;)Z"))
    private boolean aerologger$onOrder(@Coerce BlockEntity ticker, @Coerce Object type, @Coerce Object order, @Coerce Object ignoredHandler, String address, Operation<Boolean> original, ServerPlayer player) {
        boolean sent = original.call(ticker, type, order, ignoredHandler, address);
        if (sent) StockOrder.log(player, ticker, order, address);
        return sent;
    }
}
