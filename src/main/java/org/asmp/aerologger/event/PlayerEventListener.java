package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;

public class PlayerEventListener {

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        log(event.getEntity(), Action.PLAYER_JOIN, null, null);
    }

    @SubscribeEvent
    public void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        log(event.getEntity(), Action.PLAYER_LEAVE, null, null);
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
