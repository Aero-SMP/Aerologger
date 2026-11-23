package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.ContainerTracker;
import org.asmp.aerologger.util.InspectorCache;
import org.asmp.aerologger.util.InspectorUtil;

public class ServerEventListener {

    public static final java.util.Map<BlockPos, String[]> SIGN_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    public static final java.util.Map<BlockPos, PlayerCache> RECENT_SIGN_INTERACTIONS = new java.util.concurrent.ConcurrentHashMap<>();
    public static final java.util.Map<BlockPos, SignSession> ACTIVE_SIGN_SESSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    public record SignSession(String uuid, String name, long timestamp) {}
    public record PlayerCache(String uuid, String name, long timestamp) {}

    @SubscribeEvent
    public void onSignInteract(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ServerPlayer player) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            if (state.getBlock() instanceof net.minecraft.world.level.block.SignBlock || state.getBlock() instanceof net.minecraft.world.level.block.WallSignBlock) {
                SIGN_CACHE.put(event.getPos(), new String[]{player.getUUID().toString(), player.getGameProfile().getName()});
            }
        }
    }

    @SubscribeEvent
    public void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (InspectorCache.isInspecting(player.getUUID())) {
            event.setCanceled(true);
            InspectorUtil.performInspection((ServerPlayer) player, event.getPos(), event.getLevel());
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
            BlockState state = event.getLevel().getBlockState(event.getPos());
            net.minecraft.world.level.block.Block block = state.getBlock();

            boolean isHoldingBlockItem = event.getItemStack().getItem() instanceof BlockItem;

            if (!isHoldingBlockItem && (state.hasBlockEntity() || block == net.minecraft.world.level.block.Blocks.CRAFTING_TABLE || block == net.minecraft.world.level.block.Blocks.ENDER_CHEST)) {
                String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();

                ContainerTracker.setLastInteracted((ServerPlayer) player, event.getPos(), blockId);

                DatabaseManager.queueLog(new LogRecord(
                        System.currentTimeMillis(),
                        player.getUUID().toString(),
                        player.getGameProfile().getName(),
                        "interact",
                        event.getLevel().dimension().location().toString(),
                        event.getPos().getX(), event.getPos().getY(), event.getPos().getZ(),
                        blockId, ""
                ));
            }
        }

        if (player instanceof ServerPlayer sPlayer && !(sPlayer instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            if (state.getBlock() instanceof net.minecraft.world.level.block.SignBlock ||
                    state.getBlock() instanceof net.minecraft.world.level.block.WallSignBlock ||
                    state.getBlock() instanceof net.minecraft.world.level.block.CeilingHangingSignBlock ||
                    state.getBlock() instanceof net.minecraft.world.level.block.WallHangingSignBlock) {
                ACTIVE_SIGN_SESSIONS.put(event.getPos(), new SignSession(sPlayer.getUUID().toString(), sPlayer.getGameProfile().getName(), System.currentTimeMillis()));
            }
        }
    }

    @SubscribeEvent
    public void onEntityPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel().isClientSide()) return;

        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            BlockPos pos = event.getPos();
            BlockState state = event.getPlacedBlock();

            if (state.getBlock() instanceof net.minecraft.world.level.block.SignBlock || state.getBlock() instanceof net.minecraft.world.level.block.WallSignBlock) {
                RECENT_SIGN_INTERACTIONS.put(pos, new PlayerCache(player.getUUID().toString(), player.getGameProfile().getName(), System.currentTimeMillis()));
            }
        }

        if (event.getEntity() instanceof ServerPlayer player) {
            BlockPos pos = event.getPos();
            BlockState state = event.getPlacedBlock();
            String dimension = player.level().dimension().location().toString();
            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    "place",
                    dimension,
                    pos.getX(), pos.getY(), pos.getZ(),
                    blockId,
                    ""
            ));
        }
    }

    @SubscribeEvent
    public void onPlayerJoin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String dimension = player.level().dimension().location().toString();
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    "player-join",
                    dimension,
                    pos.getX(), pos.getY(), pos.getZ(),
                    "aerologger:player",
                    ""
            ));
        }
    }

    @SubscribeEvent
    public void onPlayerLeave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String dimension = player.level().dimension().location().toString();
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    "player-leave",
                    dimension,
                    pos.getX(), pos.getY(), pos.getZ(),
                    "aerologger:player",
                    ""
            ));
        }
    }
}