package org.asmp.aerologger.mixin.container;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.asmp.aerologger.util.CraftBatch;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Shift clicking a crafting result crafts over and over inside one click, this makes it one craft row
 */
@Mixin(AbstractContainerMenu.class)
public abstract class ShiftCraftMixin {

    @WrapMethod(method = "doClick")
    private void aerologger$shiftCraft(int slotId, int button, ClickType clickType, Player player, Operation<Void> original) {
        if (clickType != ClickType.QUICK_MOVE) {
            original.call(slotId, button, clickType, player);
            return;
        }
        CraftBatch.start();
        // a click that throws must not leave the batch open, or the next crafts would be added up under this player
        try {
            original.call(slotId, button, clickType, player);
        } finally {
            CraftBatch.end(player);
        }
    }
}
