package org.asmp.aerologger.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;

/**
 * Logs what one click puts on or takes off a Create depot, belt or packager,
 * one item row per stack
 */
public class BlockTake {
    // depots and packagers log everything going on and off them as item rows,
    // so BlockUseMixin skips their Used rows
    public interface Holder {}

    public static Player player;
    private static BlockPos pos;
    private static Block block;

    public static void start(Player clicker, BlockPos clicked, Block holder) {
        player = clicker;
        pos = clicked;
        block = holder;
    }

    // Every slot logged as is on depots
    public static void write(ItemStack copy, Action action) {
        DatabaseManager.queueItemLog(player, pos, BuiltInRegistries.BLOCK.getKey(block).toString(), copy, action, System.currentTimeMillis());
    }

    public static void end() {
        player = null;
    }
}
