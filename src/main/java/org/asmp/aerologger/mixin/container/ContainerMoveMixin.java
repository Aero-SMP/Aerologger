package org.asmp.aerologger.mixin.container;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.CursorMove;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Logs each item move where it happens instead of diffing the container on open and close,
 * cursor moves get netted per container and item until the menu closes
 */
@Mixin(AbstractContainerMenu.class)
public abstract class ContainerMoveMixin {

    // moveItemStackTo has no player parameter for the duration of a shift-click
    @Unique
    private static Player aerologger$mover;

    // Cursor moves are written when the menu closes to handle potential mousetweaks logspam
    @Unique
    private final List<CursorMove> aerologger$cursorMoves = new ArrayList<>();

    // clicking a chest slot with an empty hand to grab the stack (or half with right click), or grabbing more from an output slot like a furnace
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;tryRemove(IILnet/minecraft/world/entity/player/Player;)Ljava/util/Optional;"))
    private Optional<ItemStack> aerologger$tryRemove(Slot slot, int count, int decrement, Player player, Operation<Optional<ItemStack>> original) {
        Optional<ItemStack> taken = original.call(slot, count, decrement, player);
        if (!(slot.container instanceof Inventory) && taken.isPresent()) aerologger$move(player, slot, taken.get(), -taken.get().getCount(), true);
        return taken;
    }

    // pressing Q over a chest slot drops the item on the ground so it logs right away, double clicking to collect a stack pulls it onto the cursor
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;safeTake(IILnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack aerologger$safeTake(Slot slot, int count, int decrement, Player player, Operation<ItemStack> original, @Local(argsOnly = true) ClickType clickType) {
        ItemStack taken = original.call(slot, count, decrement, player);
        if (!(slot.container instanceof Inventory)) aerologger$move(player, slot, taken, -taken.getCount(), clickType != ClickType.THROW);
        return taken;
    }

    // clicking a chest slot while holding items to put them in, only counts what actually fit
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;safeInsert(Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack aerologger$safeInsert(Slot slot, ItemStack stack, int increment, Operation<ItemStack> original, @Local(argsOnly = true) Player player) {
        int before = stack.getCount();
        ItemStack rest = original.call(slot, stack, increment);
        int moved = before - rest.getCount();
        if (!(slot.container instanceof Inventory) && moved > 0) aerologger$move(player, slot, slot.getItem(), moved, true);
        return rest;
    }

    // dragging items across slots and clicking a slot with a different item to swap go through the cursor, swapping with number keys
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;setByPlayer(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$set(Slot slot, ItemStack next, Operation<Void> original, @Local(argsOnly = true) Player player, @Local(argsOnly = true) ClickType clickType) {
        if (slot.container instanceof Inventory) {
            original.call(slot, next);
            return;
        }
        ItemStack old = slot.getItem();
        original.call(slot, next);
        aerologger$diff(player, slot, old, next, clickType != ClickType.SWAP);
    }

    // right clicking a chest slot with a shulker box on the cursor puts the stack into it or puts items out of it into an empty slot,
    // right clicking a shulker box sitting in the chest puts the held items into it or pulls items out onto the cursor,
    // ESB compat
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;tryItemClickBehaviourOverride(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/inventory/ClickAction;Lnet/minecraft/world/inventory/Slot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean aerologger$itemClick(AbstractContainerMenu menu, Player player, ClickAction action, Slot slot, ItemStack clicked, ItemStack carried, Operation<Boolean> original) {
        if (aerologger$holder(slot) == null) return original.call(menu, player, action, slot, clicked, carried);
        ItemStack before = clicked.copy();
        if (!original.call(menu, player, action, slot, clicked, carried)) return false;
        ItemStack after = slot.getItem();
        ItemContainerContents was = before.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        ItemContainerContents now = after.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        // only the contents of the shulker box in the slot changed, log the items that went in or out of it
        if (ItemStack.isSameItem(before, after) && before.getCount() == after.getCount() && !was.equals(now)) {
            for (ItemStack stack : was.nonEmptyItems()) aerologger$move(player, slot, stack, -stack.getCount(), true);
            for (ItemStack stack : now.nonEmptyItems()) aerologger$move(player, slot, stack, stack.getCount(), true);
        } else {
            aerologger$diff(player, slot, before, after, true);
        }
        return true;
    }

    // shift clicking out of a chest, also remembers who is clicking for the two hooks below
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack aerologger$quickMove(AbstractContainerMenu menu, Player player, int index, Operation<ItemStack> original) {
        aerologger$mover = player;
        ItemStack before = original.call(menu, player, index);
        aerologger$mover = null;
        Slot slot = menu.slots.get(index);
        if (!(slot.container instanceof Inventory)) {
            ItemStack now = slot.getItem();
            int moved = before.getCount() - (ItemStack.isSameItemSameComponents(before, now) ? now.getCount() : 0);
            aerologger$move(player, slot, before, -moved, false);
        }
        return before;
    }

    // shift clicking into a chest that already has a stack of the same item
    @WrapOperation(method = "moveItemStackTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;setCount(I)V"))
    private void aerologger$merge(ItemStack target, int count, Operation<Void> original, @Local(argsOnly = true) ItemStack moving, @Local Slot slot) {
        // target == moving is just the source stack getting emptied, not an insert
        if (target == moving || slot.container instanceof Inventory) {
            original.call(target, count);
            return;
        }
        int added = count - target.getCount();
        original.call(target, count);
        if (added > 0) aerologger$move(aerologger$mover, slot, target, added, false);
    }

    // shift clicking into an empty chest slot
    @WrapOperation(method = "moveItemStackTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;setByPlayer(Lnet/minecraft/world/item/ItemStack;)V"))
    private void aerologger$fill(Slot slot, ItemStack stack, Operation<Void> original) {
        original.call(slot, stack);
        if (!(slot.container instanceof Inventory)) aerologger$move(aerologger$mover, slot, stack, stack.getCount(), false);
    }

    // closing the chest, opening something else or logging off, logs what this visit moved through the cursor
    @Inject(method = "removed", at = @At("HEAD"))
    private void aerologger$closed(Player player, CallbackInfo ci) {
        aerologger$flushCursor(player);
    }

    // delta > 0 means items went into the chest, < 0 means items came out
    // moves through the cursor (grabbing, putting down, dragging, swapping) don't log yet, they get added up
    // per chest and item and logged as one row when the chest is closed, so scrolling 5 items out with
    // mouse tweaks is one "removed 5" instead of 5 rows. shift click, Q and number keys log right away
    @Unique
    private void aerologger$move(Player player, Slot slot, ItemStack stack, int delta, boolean cursor) {
        // empty when safeTake took nothing or a swap was with an empty slot or hand
        if (stack.isEmpty() || delta == 0) return;
        Container holder = aerologger$holder(slot);
        if (holder == null) return;
        if (!cursor) {
            aerologger$write(player, holder, stack.copyWithCount(Math.abs(delta)), delta, System.currentTimeMillis());
            return;
        }
        for (CursorMove move : aerologger$cursorMoves) {
            if (move.holder == holder && ItemStack.isSameItemSameComponents(move.item, stack)) {
                move.net += delta;
                return;
            }
        }
        CursorMove move = new CursorMove(holder, stack.copyWithCount(1));
        move.net = delta;
        aerologger$cursorMoves.add(move);
    }

    // a chest slot changed from one stack to another, the same item changing count is one row,
    // a different item replacing it is the old one taken out and the new one put in
    @Unique
    private void aerologger$diff(Player player, Slot slot, ItemStack old, ItemStack next, boolean cursor) {
        if (ItemStack.isSameItemSameComponents(old, next)) {
            aerologger$move(player, slot, next, next.getCount() - old.getCount(), cursor);
            return;
        }
        aerologger$move(player, slot, old, -old.getCount(), cursor);
        aerologger$move(player, slot, next, next.getCount(), cursor);
    }

    @Unique
    private void aerologger$flushCursor(Player player) {
        for (CursorMove move : aerologger$cursorMoves) {
            if (move.net != 0) aerologger$write(player, move.holder, move.item.copyWithCount(Math.abs(move.net)), move.net, move.time);
        }
        aerologger$cursorMoves.clear();
    }

    // block entity or entity behind the slot, double chests pick the half that owns the slot
    @Unique
    private static Container aerologger$holder(Slot slot) {
        Container container = slot.container;
        if (container instanceof CompoundContainer compound) {
            CompoundContainerAccessor halves = (CompoundContainerAccessor) compound;
            container = slot.getContainerSlot() < halves.aerologger$first().getContainerSize() ? halves.aerologger$first() : halves.aerologger$second();
        }
        // ender chest, crafting grid are not a block or entity in the world
        return container instanceof BlockEntity || container instanceof Entity ? container : null;
    }

    // stack is copied and serialized offthread 
    @Unique
    private static void aerologger$write(Player player, Container holder, ItemStack stack, int delta, long time) {
        BlockPos pos;
        String holderId;
        if (holder instanceof BlockEntity be) {
            pos = be.getBlockPos();
            holderId = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).toString();
        } else {
            Entity entity = (Entity) holder;
            pos = entity.blockPosition();
            holderId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        }

        DatabaseManager.queueItemLog(new LogRecord(
                time,
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                delta > 0 ? "item-add" : "item-remove",
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                holderId
        ), stack, player.registryAccess());
    }
}
