package org.asmp.aerologger.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;

import java.util.List;

/**
 * Logs what a player orders from a Create stock ticker, one row per item
 */
public class StockOrder {
    // the request screen and a shopping list use two different order classes
    public interface Items {
        List<?> stacks();
    }

    // one ordered item with the ordered amount as its count
    public interface Entry {
        ItemStack aerologger$copy();
    }

    public static void log(Player player, BlockEntity ticker, Object order, String address) {
        if (player.isFakePlayer()) return;

        long time = System.currentTimeMillis();
        BlockPos pos = ticker.getBlockPos();
        String tickerId = BuiltInRegistries.BLOCK.getKey(ticker.getBlockState().getBlock()).toString();

        for (Object entry : ((Items) order).stacks()) {
            ItemStack item = ((Entry) entry).aerologger$copy();
            DatabaseManager.queueLog(new LogRecord(
                    time,
                    player.getUUID(),
                    player.getGameProfile().getName(),
                    player.level().dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    Action.ORDER,
                    BuiltInRegistries.ITEM.getKey(item.getItem()).toString(),
                    tickerId,
                    item,
                    address
            ));
        }
    }
}
