package org.asmp.aerologger.mixin.create;

import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.util.StockOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Lets StockOrder read one ordered item, Create keeps the amount next to the stack
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.logistics.BigItemStack")
public abstract class BigItemStackMixin implements StockOrder.Entry {
    @Shadow public ItemStack stack;
    @Shadow public int count;

    @Override
    public ItemStack aerologger$copy() {
        return stack.copyWithCount(count);
    }
}
