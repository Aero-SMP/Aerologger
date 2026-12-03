package org.asmp.aerologger.util;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Net count of one item moved between a container and the cursor,
 * turns into one row when the menu closes
 */
public class CursorMove {
    public final Container holder;
    public final ItemStack item;
    public final long time = System.currentTimeMillis();
    public int net;

    public CursorMove(Container holder, ItemStack item) {
        this.holder = holder;
        this.item = item;
    }
}
