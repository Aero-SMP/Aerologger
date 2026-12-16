package org.asmp.aerologger.mixin.simulated;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nameplate edit logging
 */
@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.content.blocks.nameplate.NameplateBlockEntity")
public abstract class NameplateTextMixin {
    @Shadow
    public abstract String getName();

    // display name and sublevel syncing are ignored
    // closing the edit screen without typing sends the old name back, that keeps the name and is skipped
    @Inject(method = "setName", at = @At("HEAD"))
    private void aerologger$onNameplateEdit(String name, boolean updateNameplates, Player player, CallbackInfo ci) {
        if (player == null || player.isFakePlayer()) return;
        if (getName().equals(name)) return;

        BlockEntity nameplate = (BlockEntity) (Object) this;
        BlockPos pos = nameplate.getBlockPos();
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                nameplate.getLevel().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.SIGN_EDIT,
                BuiltInRegistries.BLOCK.getKey(nameplate.getBlockState().getBlock()).toString(),
                null,
                null,
                name
        ));
    }
}
