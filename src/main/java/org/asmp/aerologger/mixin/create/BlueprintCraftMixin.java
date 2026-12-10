package org.asmp.aerologger.mixin.create;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.asmp.aerologger.util.CraftBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Sneaking while right clicking a Create crafting blueprint crafts up to a stack in one click, this makes it one craft row
 */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.equipment.blueprint.BlueprintEntity")
public abstract class BlueprintCraftMixin {

    @WrapMethod(method = "interactAt")
    private InteractionResult aerologger$blueprintCraft(Player player, Vec3 vec, InteractionHand hand, Operation<InteractionResult> original) {
        CraftBatch.start();
        // a click that throws must not leave the batch open, or the next crafts would be added up under this player
        try {
            return original.call(player, vec, hand);
        } finally {
            CraftBatch.end(player);
        }
    }
}
