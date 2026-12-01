package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Same as door toggle
 */
@Mixin(TrapDoorBlock.class)
public abstract class TrapDoorToggleMixin {

    @Inject(method = "playSound", at = @At("HEAD"))
    // Dumbass minecraft takes player as the first param unlike door and passes redstone/wind charge as null
    private void aerologger$onToggle(Player player, Level level, BlockPos pos, boolean isOpened, CallbackInfo ci) {
        // trapdoors can only be 
        if (player == null) return;

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "interact",
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey((Block) (Object) this).toString(),
                isOpened ? "State: Opened" : "State: Closed"
        ));
    }
}
