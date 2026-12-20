package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.CraftBatch;
import org.asmp.aerologger.util.InspectorCache;

public class PlayerEventListener {

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        log(event.getEntity(), Action.PLAYER_JOIN, null, null);
    }

    @SubscribeEvent
    public void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        log(event.getEntity(), Action.PLAYER_LEAVE, null, null);
        InspectorCache.clear(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        log(event.getEntity(), Action.ADVANCEMENT, event.getAdvancement().id().toString(), null);
    }

    // runs after all modifications to the text are done
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChat(ServerChatEvent event) {
        log(event.getPlayer(), Action.CHAT, null, event.getRawText());
    }

    // reached through PlayerCommandMixin, the text comes without its slash
    public static void logCommand(Player player, String command) {
        log(player, Action.COMMAND, null, command);
    }

    // kills reach this through KillMixin and PlayerDeathMixin
    // armor stands and item frames break without dying, so their mixins log through here too
    public static void logKill(Player player, Entity victim) {
        if (player.isFakePlayer()) return;

        BlockPos pos = victim.blockPosition();
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                victim.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.KILL,
                BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString(),
                null,
                null,
                victim.hasCustomName() || victim instanceof Player ? victim.getName().getString() : null
        ));
    }

    // what did the player die to
    public static void logDeath(Player player, DamageSource cause) {
        Entity killer = cause.getEntity();
        String type = killer == null ? cause.typeHolder().getRegisteredName() : BuiltInRegistries.ENTITY_TYPE.getKey(killer.getType()).toString();
        log(player, Action.DEATH, type, player.getCombatTracker().getDeathMessage().getString());
    }

    // runs after other mods had the chance to cancel the drop
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDrop(ItemTossEvent event) {
        logItem(event.getPlayer(), event.getEntity().getItem().copy(), Action.DROP);
    }

    // everything a dying player spills, after other mods had the chance to keep it
    // a deployer that kills a player takes the items into itself instead
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeathDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getSource().getEntity() instanceof FakePlayer) return;
        for (ItemEntity drop : event.getDrops()) logItem(player, drop.getItem().copy(), Action.DROP);
    }

    @SubscribeEvent
    public void onPickup(ItemEntityPickupEvent.Post event) {
        ItemStack original = event.getOriginalStack();
        logItem(event.getPlayer(), original.copyWithCount(original.getCount() - event.getCurrentStack().getCount()), Action.PICKUP);
    }

    @SubscribeEvent
    public void onCraft(PlayerEvent.ItemCraftedEvent event) {
        CraftBatch.craft(event.getEntity(), event.getCrafting());
    }

    // spyglasses and goat horns finish a use too, only eating and drinking counts
    @SubscribeEvent
    public void onConsume(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player)) return;
        UseAnim animation = event.getItem().getUseAnimation();
        if (animation != UseAnim.EAT && animation != UseAnim.DRINK) return;
        logItem(player, event.getItem().copyWithCount(1), Action.CONSUME);
    }

    private static void logItem(Player player, ItemStack stack, Action action) {
        DatabaseManager.queueItemLog(player, player.blockPosition(), null, stack, action, System.currentTimeMillis());
    }

    private static void log(Player player, Action action, String type, String text) {
        BlockPos pos = player.blockPosition();
        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                action,
                type,
                null,
                null,
                text
        ));
    }
}
