package org.asmp.aerologger.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.InspectorCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public class BlockItemMixin {

    @Inject(method = "place", at = @At("RETURN"))
    private void aerologger$onBlockPlace(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!cir.getReturnValue().consumesAction()) return;

        Level level = context.getLevel();
        if (level.isClientSide()) return;

        Player player = context.getPlayer();
        if (player == null || InspectorCache.isInspecting(player.getUUID())) return;

        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        String blockId = BuiltInRegistries.BLOCK.getKey(((BlockItem)(Object)this).getBlock()).toString();
        String dimension = level.dimension().location().toString();

        StringBuilder dataBuilder = new StringBuilder(state.toString());
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            try {
                CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());

                // Explicitly include the Block Entity type ID so items can parse it later
                ResourceLocation beKey = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
                if (beKey != null) {
                    tag.putString("id", beKey.toString());
                }

                dataBuilder.append(" | NBT: ").append(tag.toString());
            } catch (Exception ignored) {}
        }

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "place",
                dimension,
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                blockId,
                dataBuilder.toString()
        ));
    }
}