package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;

public class PlayerEventListener {

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID(),
                    player.getGameProfile().getName(),
                    player.level().dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    Action.PLAYER_JOIN,
                    null,
                    null,
                    null,
                    null
            ));
        }
    }

    @SubscribeEvent
    public void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(),
                    player.getUUID(),
                    player.getGameProfile().getName(),
                    player.level().dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ(),
                    Action.PLAYER_LEAVE,
                    null,
                    null,
                    null,
                    null
            ));
        }
    }

    // Log where players receive advancements
    @SubscribeEvent
    public void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        Player player = event.getEntity();
        BlockPos pos = player.blockPosition();

        DatabaseManager.queueLog(new LogRecord(
                System.currentTimeMillis(),
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                Action.ADVANCEMENT,
                event.getAdvancement().id().toString(),
                null,
                null,
                null
        ));
    }
}