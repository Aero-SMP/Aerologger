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

    public static void start() {
        total = ItemStack.EMPTY;
    }

    public static void craft(Player player, ItemStack crafted) {
        if (total == null) write(player, crafted.copy());
        else total = crafted.copyWithCount(total.getCount() + crafted.getCount());
    }

    public static void end(Player player) {
        if (!total.isEmpty()) write(player, total);
        total = null;
    }

    private static void write(Player player, ItemStack stack) {
        DatabaseManager.queueItemLog(player, player.blockPosition(), null, stack, Action.CRAFT, System.currentTimeMillis());
    }
}
