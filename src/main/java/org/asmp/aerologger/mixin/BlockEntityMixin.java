package org.asmp.aerologger.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.ContainerTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {

    @Shadow public abstract Level getLevel();
    @Shadow public abstract BlockPos getBlockPos();
    @Shadow public abstract BlockState getBlockState();
    @Shadow protected abstract void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries);

    @Inject(method = "setChanged()V", at = @At("HEAD"))
    private void aerologger$onBlockEntityChanged(CallbackInfo ci) {
        Level level = getLevel();
        if (level == null || level.isClientSide()) return;

        BlockPos pos = getBlockPos();

        // Retrieve the player who most recently interacted with this block (within 3 seconds)
        ContainerTracker.PendingInteraction pending = ContainerTracker.getRecentInteraction(pos);
        if (pending == null) return;

        try {
            CompoundTag nbt = new CompoundTag();
            this.saveAdditional(nbt, level.registryAccess());

            String blockId = BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).toString();
            String blockData = blockId + " | NBT_UPDATE: " + nbt.toString();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    pending.playerUuid,
                    pending.playerName,
                    "data-change",
                    level.dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    blockId,
                    blockData
            ));
        } catch (Exception ignored) {}
    }
}