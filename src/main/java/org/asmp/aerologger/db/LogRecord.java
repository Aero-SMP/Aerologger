package org.asmp.aerologger.db;

import net.minecraft.world.item.ItemStack;

import java.util.UUID;

// uuid is null for non-player actors such as flowing water, and name is then the actor's id such as minecraft:water
// type is the block, item or advancement acted on, other the container of item rows or the item used on a block
// item is the moved stack of item rows
public record LogRecord(
        long time,
        UUID uuid,
        String name,
        String level,
        int x, int y, int z,
        Action action,
        String type,
        String other,
        ItemStack item,
        String text
) {}
