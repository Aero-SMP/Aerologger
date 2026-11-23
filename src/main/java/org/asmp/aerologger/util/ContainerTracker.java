package org.asmp.aerologger.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ContainerTracker {

    public record ContainerSession(BlockPos pos, String blockId, List<ItemStack> initialSnapshot) {
    }

    public static class PendingInteraction {
        public final BlockPos pos;
        public final String blockId;
        public final String playerUuid;
        public final String playerName;
        public final long timestamp;

        public PendingInteraction(BlockPos pos, String blockId, String playerUuid, String playerName) {
            this.pos = pos;
            this.blockId = blockId;
            this.playerUuid = playerUuid;
            this.playerName = playerName;
            this.timestamp = System.currentTimeMillis();
        }
    }

    private static final Map<UUID, ContainerSession> activeSessions = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingInteraction> pendingInteractions = new ConcurrentHashMap<>();

    public static void setLastInteracted(ServerPlayer player, BlockPos pos, String blockId) {
        pendingInteractions.put(player.getUUID(), new PendingInteraction(pos, blockId, player.getUUID().toString(), player.getGameProfile().getName()));
    }

    public static PendingInteraction getRecentInteraction(BlockPos pos) {
        long now = System.currentTimeMillis();
        for (PendingInteraction pending : pendingInteractions.values()) {
            if (pending.pos.equals(pos) && (now - pending.timestamp < 3000)) {
                return pending;
            }
        }
        return null;
    }

    @SubscribeEvent
    public void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        AbstractContainerMenu menu = event.getContainer();
        UUID uuid = player.getUUID();

        BlockPos pos = null;
        String blockId = null;

        // 1. Direct Resolution: Read BlockEntity directly from container slots
        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory()) {
                if (slot.container instanceof BlockEntity be) {
                    pos = be.getBlockPos();
                    blockId = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).toString();
                    break;
                }
            }
        }

        // 2. Fallback Resolution: Use recent right-click interaction position if direct lookup failed
        if (pos == null) {
            PendingInteraction pending = pendingInteractions.remove(uuid);
            if (pending != null && (System.currentTimeMillis() - pending.timestamp < 3000)) {
                pos = pending.pos;
                blockId = pending.blockId;
            }
        } else {
            pendingInteractions.remove(uuid);
        }

        if (pos == null || blockId == null) return;

        // Capture initial snapshot synchronously upon container open
        List<ItemStack> snapshot = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory()) {
                snapshot.add(slot.getItem().copy());
            }
        }

        activeSessions.put(uuid, new ContainerSession(pos, blockId, snapshot));
    }

    @SubscribeEvent
    public void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UUID uuid = player.getUUID();
        ContainerSession session = activeSessions.remove(uuid);
        if (session == null) return;

        AbstractContainerMenu menu = event.getContainer();
        List<ItemStack> finalSnapshot = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory()) {
                finalSnapshot.add(slot.getItem().copy());
            }
        }

        String dim = player.level().dimension().location().toString();
        int slotsToCheck = Math.min(session.initialSnapshot.size(), finalSnapshot.size());

        // Reused slot-by-slot delta detection
        for (int i = 0; i < slotsToCheck; i++) {
            ItemStack before = session.initialSnapshot.get(i);
            ItemStack after = finalSnapshot.get(i);

            if (ItemStack.matches(before, after) && before.getCount() == after.getCount()) {
                continue;
            }

            // 1. Item Removed (Count decreased or slot cleared)
            if (!before.isEmpty() && (after.isEmpty() || (ItemStack.isSameItemSameComponents(before, after) && after.getCount() < before.getCount()))) {
                int removedCount = before.getCount() - (after.isEmpty() ? 0 : after.getCount());
                ItemStack removedStack = before.copyWithCount(removedCount);
                logTransfer(player, dim, session, removedStack, "item-remove");
            }
            // 2. Item Added (Count increased or new item inserted)
            else if (!after.isEmpty() && (before.isEmpty() || (ItemStack.isSameItemSameComponents(before, after) && after.getCount() > before.getCount()))) {
                int addedCount = after.getCount() - (before.isEmpty() ? 0 : before.getCount());
                ItemStack addedStack = after.copyWithCount(addedCount);
                logTransfer(player, dim, session, addedStack, "item-add");
            }
            // 3. Item Swapped (Different item placed directly into existing item slot)
            else if (!before.isEmpty() && !after.isEmpty() && !ItemStack.isSameItemSameComponents(before, after)) {
                logTransfer(player, dim, session, before.copy(), "item-remove");
                logTransfer(player, dim, session, after.copy(), "item-add");
            }
        }
    }

    private static void logTransfer(ServerPlayer player, String dim, ContainerSession session, ItemStack stack, String action) {
        try {
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();

            CompoundTag itemTag = (CompoundTag) ItemStack.CODEC.encodeStart(
                    player.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                    stack
            ).getOrThrow();

            String blockData = session.blockId + " | ITEM_NBT: " + itemTag.toString();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    action,
                    dim,
                    session.pos.getX(),
                    session.pos.getY(),
                    session.pos.getZ(),
                    itemId,
                    blockData
            ));
        } catch (Exception e) {
            System.err.println("[AeroLogger] Error logging container transfer: " + e.getMessage());
            e.printStackTrace();
        }
    }
}