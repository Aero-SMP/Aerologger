package org.asmp.aerologger.util;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Lets a lectern's menu know which lectern it belongs to, vanilla only gives it the book
 */
public interface LecternLink {
    void aerologger$setLectern(BlockEntity lectern);
}
