package org.asmp.aerologger.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.InspectorCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public class ServerPlayerGameModeMixin {

    @Shadow @Final protected ServerPlayer player;
    @Shadow protected ServerLevel level;

    @Unique private String aerologger$capturedBlockId;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void aerologger$captureBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!this.level.isClientSide()) {
            aerologger$capturedBlockId = BuiltInRegistries.BLOCK.getKey(this.level.getBlockState(pos).getBlock()).toString();
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void aerologger$onBlockBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        // Only log if the block break was actually successful and it's on the server
        if (!cir.getReturnValue() || this.level.isClientSide()) return;

        // Don't log breaks performed while inspecting
        if (InspectorCache.isInspecting(player.getUUID())) return;

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                this.level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.BREAK,
                aerologger$capturedBlockId,
                null,
                null,
                null
        ));
    }
}