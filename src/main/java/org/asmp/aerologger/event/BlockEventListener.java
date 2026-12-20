package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.InspectorCache;
import org.asmp.aerologger.util.InspectorUtil;

public class BlockEventListener {

    @SubscribeEvent
    public void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (InspectorCache.isInspecting(player.getUUID()) && !player.isFakePlayer()) {
            event.setCanceled(true);
            // temporary fix for dumbass clients sending two packets in survival for clicking block
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) InspectorUtil.performInspection((ServerPlayer) player, event.getPos(), event.getLevel());
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (InspectorCache.isInspecting(player.getUUID()) && !player.isFakePlayer()) {
            event.setCanceled(true);
            BlockPos targetPos = event.getFace() != null ? event.getPos().relative(event.getFace()) : event.getPos();
            InspectorUtil.performInspection((ServerPlayer) player, targetPos, event.getLevel());
        }
    }

    @SubscribeEvent
    public void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.isFakePlayer()) return;

        Level level = (Level) event.getLevel();
        BlockPos pos = event.getPos();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                level.dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.PLACE,
                BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()).toString(),
                null,
                null,
                null
        ));
    }

    // endermen logged under entity id
    public static void logEnderman(EnderMan enderman, BlockPos pos, BlockState state, Action action) {
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                null,
                BuiltInRegistries.ENTITY_TYPE.getKey(enderman.getType()).toString(),
                enderman.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                action,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                null,
                null,
                null
        ));
    }

    // wrenching create block 
    public static void logWrenchBreak(UseOnContext context, BlockState state) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.BREAK,
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                null,
                null,
                null
        ));
    }

    public static void logCopycatTake(UseOnContext context, ItemStack material) {
        if (material.isEmpty()) return;

        BlockPos pos = context.getClickedPos();
        String copycat = BuiltInRegistries.BLOCK.getKey(context.getLevel().getBlockState(pos).getBlock()).toString();
        DatabaseManager.queueItemLog(context.getPlayer(), pos, copycat, material.copy(), Action.ITEM_REMOVE, System.currentTimeMillis());
    }

    // logged under the id of what blew up
    public static void logExplosion(Entity entity) {
        BlockPos pos = entity.blockPosition();
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                null,
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),
                entity.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.EXPLODE,
                null,
                null,
                null,
                null
        ));
    }
}