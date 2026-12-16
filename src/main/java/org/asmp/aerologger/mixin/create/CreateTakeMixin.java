package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.util.BlockTake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Marks a right click on a depot, belt or packager so ItemTakeMixin can log what it hands back.
 * The hand back calls sit inside lambdas, so the whole use gets wrapped instead
 */
@Pseudo
@Mixin(
    targets = {
        "com.simibubi.create.content.logistics.depot.DepotBlock",
        "com.simibubi.create.content.kinetics.belt.BeltBlock",
        "com.simibubi.create.content.logistics.packager.PackagerBlock"
    }
)
public abstract class CreateTakeMixin {

    // unhandled edge case, a mid belt wrench split in survival that fails for missing shafts or belt connector hands back
    // what it already pulled from the player's inventory, that refund gets logged as taken off the belt
    @WrapMethod(method = "useItemOn")
    private ItemInteractionResult aerologger$onUse(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult, Operation<ItemInteractionResult> original) {
        if (player.isFakePlayer()) return original.call(stack, state, level, pos, player, hand, hitResult);

        ItemStack held = stack.copy();
        BlockTake.start(player, pos, state.getBlock());
        // a click that throws must not leave the take open, or items later handed back to the player would be logged as taken off this block
        try {
            ItemInteractionResult result = original.call(stack, state, level, pos, player, hand, hitResult);

            // belts and packagers shrink the held stack, the depot keeps the whole stack and empties the hand,
            // on a swap that stack first grows by what the depot handed back into the same slot
            int added = player.getItemInHand(hand) == stack ? held.getCount() - stack.getCount() : stack.isEmpty() ? held.getCount() : stack.getCount();
            if (added > 0) {
                held.setCount(added);
                BlockTake.write(held, Action.ITEM_ADD);
            }
            return result;
        } finally {
            BlockTake.end();
        }
    }
}
