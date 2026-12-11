package org.asmp.aerologger.mixin.create;

import org.asmp.aerologger.util.StockOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Lets StockOrder read the items of both order classes, they already have the stacks method
 */
@Pseudo
@Mixin(
    targets = {
        "com.simibubi.create.content.logistics.stockTicker.PackageOrder",
        "com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts"
    }
)
public abstract class StockOrderItemsMixin implements StockOrder.Items {
}
