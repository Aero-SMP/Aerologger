package org.asmp.aerologger.util;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;

/**
 * Adds up everything one shift click on a crafting result or one sneaking click on a Create blueprint crafts,
 * so the click is one craft row instead of one per craft
 */
public class CraftBatch {

    // null while no such click is running
    private static ItemStack total;
    private static Player crafter;

    // a blueprint click opens the batch before it crafts, a shift click opens it with its first craft
    public static void start() {
        total = ItemStack.EMPTY;
    }

    public static boolean open() {
        return total != null;
    }

    public static void craft(Player player, ItemStack crafted) {
        if (total == null && ShiftClick.player != player) {
            write(player, crafted.copy());
            return;
        }
        crafter = player;
        total = crafted.copyWithCount((total == null ? 0 : total.getCount()) + crafted.getCount());
    }

    public static void end() {
        if (!total.isEmpty()) write(crafter, total);
        total = null;
    }

    private static void write(Player player, ItemStack stack) {
        DatabaseManager.queueItemLog(player, player.blockPosition(), null, stack, Action.CRAFT, System.currentTimeMillis());
    }
}
