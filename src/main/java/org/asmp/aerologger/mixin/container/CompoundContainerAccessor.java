package org.asmp.aerologger.mixin.container;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Sdouble chest logging functionality
 */
@Mixin(CompoundContainer.class)
public interface CompoundContainerAccessor {

    @Accessor("container1")
    Container aerologger$first();

    @Accessor("container2")
    Container aerologger$second();
}
