package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.ContainerTracker;
import org.asmp.aerologger.util.InspectorCache;
import org.asmp.aerologger.util.InspectorUtil;

public class BlockEventListener {

    @SubscribeEvent
    public void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (InspectorCache.isInspecting(player.getUUID())) {
            event.setCanceled(true);
            // temporary fix for dumbass clients sending two packets in survival for clicking block
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) InspectorUtil.performInspection((ServerPlayer) player, event.getPos(), event.getLevel());
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (InspectorCache.isInspecting(player.getUUID())) {
            event.setCanceled(true);
            BlockPos targetPos = event.getFace() != null ? event.getPos().relative(event.getFace()) : event.getPos();
            InspectorUtil.performInspection((ServerPlayer) player, targetPos, event.getLevel());
        } else {
            // Leftover for chest logs
            BlockState state = event.getLevel().getBlockState(event.getPos());
            Block block = state.getBlock();
            if (state.hasBlockEntity() || block == Blocks.CRAFTING_TABLE || block == Blocks.ENDER_CHEST) {
                ContainerTracker.setLastInteracted((ServerPlayer) player, event.getPos(), BuiltInRegistries.BLOCK.getKey(block).toString());
            }
        }
    }

    @SubscribeEvent
    public void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        Level level = (Level) event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = event.getPlacedBlock();
        BlockEntity be = level.getBlockEntity(pos);
        String data = be == null ? state.toString() : state + " | NBT: " + be.saveWithId(level.registryAccess());

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "place",
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                data
        ));
    }
}