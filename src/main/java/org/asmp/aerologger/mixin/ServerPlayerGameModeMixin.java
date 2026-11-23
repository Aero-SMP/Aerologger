package org.asmp.aerologger.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
    @Unique private String aerologger$capturedBlockData;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void aerologger$captureBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!this.level.isClientSide()) {
            BlockState state = this.level.getBlockState(pos);
            aerologger$capturedBlockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

            StringBuilder dataBuilder = new StringBuilder(state.toString());
            BlockEntity be = this.level.getBlockEntity(pos);
            if (be != null) {
                try {
                    // Capture the exact NBT data natively, including the 'id', 'Items', and coordinates
                    CompoundTag tag = be.saveWithId(this.level.registryAccess());
                    dataBuilder.append(" | NBT: ").append(tag.toString());
                } catch (Exception ignored) {}
            }
            aerologger$capturedBlockData = dataBuilder.toString();
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void aerologger$onBlockBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        // Only log if the block break was actually successful and it's on the server
        if (!cir.getReturnValue() || this.level.isClientSide()) return;

        // Don't log breaks performed while inspecting
        if (InspectorCache.isInspecting(player.getUUID())) return;

        String dimension = this.level.dimension().location().toString();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "break",
                dimension,
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                aerologger$capturedBlockId,
                aerologger$capturedBlockData
        ));
    }
}