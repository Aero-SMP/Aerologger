package org.asmp.aerologger.mixin.simulated;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Plunger launcher logging
 */
@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.content.items.plunger_launcher.PlungerLauncherItem")
public class PlungerLauncherMixin {
    // Log only on the second shot
    @Inject(method = "use", at = @At(value = "INVOKE", target = "Ldev/simulated_team/simulated/content/entities/launched_plunger/LaunchedPlungerEntity;setOther(Ldev/simulated_team/simulated/content/entities/launched_plunger/LaunchedPlungerEntity;)V", ordinal = 0))
    private void aerologger$onPlungersConnected(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        BlockPos pos = player.blockPosition();
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.PLUNGER,
                null,
                null,
                null,
                null
        ));
    }
}
