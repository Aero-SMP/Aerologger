package org.asmp.aerologger.mixin.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * funny method to mixin into I know but it 
 * has everything we want without calling
 * consume click for iron doors too
 */
@Mixin(DoorBlock.class)
public abstract class DoorToggleMixin {

    @Inject(method = "playSound", at = @At("HEAD"))
    private void aerologger$onToggle(Entity source, Level level, BlockPos pos, boolean isOpening, CallbackInfo ci) {
        if (!(source instanceof Player player)) return;

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "interact",
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey((Block) (Object) this).toString(),
                isOpening ? "State: Opened" : "State: Closed"
        ));
    }
}
