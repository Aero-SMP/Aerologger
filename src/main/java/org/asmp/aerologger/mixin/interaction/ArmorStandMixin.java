package org.asmp.aerologger.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.event.PlayerEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Armor stands have no menu, so taking armor off one, putting it on and breaking the stand are logged here
 */
@Mixin(ArmorStand.class)
public abstract class ArmorStandMixin {

    // right clicking the stand takes the piece in that slot, swaps it with the held one or puts the held one on
    @WrapMethod(method = "swapItem")
    private boolean aerologger$swap(Player player, EquipmentSlot slot, ItemStack stack, InteractionHand hand, Operation<Boolean> original) {
        ArmorStand stand = (ArmorStand) (Object) this;
        ItemStack before = stand.getItemBySlot(slot).copy();
        if (!original.call(player, slot, stack, hand)) return false;
        ItemStack after = stand.getItemBySlot(slot);
        String holder = BuiltInRegistries.ENTITY_TYPE.getKey(stand.getType()).toString();
        long time = System.currentTimeMillis();
        if (!before.isEmpty()) DatabaseManager.queueItemLog(player, stand.blockPosition(), holder, before, Action.ITEM_REMOVE, time);
        if (!after.isEmpty()) DatabaseManager.queueItemLog(player, stand.blockPosition(), holder, after.copy(), Action.ITEM_ADD, time);
        return true;
    }

    // breaking the armor stand
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ArmorStand;kill()V"))
    private void aerologger$broken(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (source.getEntity() instanceof Player player) PlayerEventListener.logKill(player, (ArmorStand) (Object) this);
    }
}
