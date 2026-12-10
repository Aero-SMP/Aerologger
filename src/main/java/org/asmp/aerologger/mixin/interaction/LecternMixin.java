package org.asmp.aerologger.mixin.interaction;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import org.asmp.aerologger.util.LecternLink;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands the lectern to the menu it opens, so LecternMenuMixin can log a taken book at the lectern
 */
@Mixin(LecternBlockEntity.class)
public abstract class LecternMixin {

    @Inject(method = "createMenu", at = @At("RETURN"))
    private void aerologger$link(int containerId, Inventory playerInventory, Player player, CallbackInfoReturnable<AbstractContainerMenu> cir) {
        ((LecternLink) cir.getReturnValue()).aerologger$setLectern((BlockEntity) (Object) this);
    }
}
