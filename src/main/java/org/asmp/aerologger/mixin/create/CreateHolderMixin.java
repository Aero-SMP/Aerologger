package org.asmp.aerologger.mixin.create;

import org.asmp.aerologger.util.BlockTake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Tags depots and packagers so block use mixin recognizes them
 */
@Pseudo
@Mixin(
    targets = {
        "com.simibubi.create.content.logistics.depot.DepotBlock",
        "com.simibubi.create.content.logistics.packager.PackagerBlock"
    }
)
public abstract class CreateHolderMixin implements BlockTake.Holder {
}
