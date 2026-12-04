package org.asmp.aerologger.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;

public class PlayerEventListener {

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String dimension = player.level().dimension().location().toString();
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(), player.getUUID().toString(), player.getGameProfile().getName(),
                    "player-join", dimension, pos.getX(), pos.getY(), pos.getZ(), "aerologger:player", ""
            ));
        }
    }

    @SubscribeEvent
    public void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String dimension = player.level().dimension().location().toString();
            BlockPos pos = player.blockPosition();

            DatabaseManager.queueLog(new LogRecord(
                    System.currentTimeMillis(), player.getUUID().toString(), player.getGameProfile().getName(),
                    "player-leave", dimension, pos.getX(), pos.getY(), pos.getZ(), "aerologger:player", ""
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
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                "advancement",
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                event.getAdvancement().id().toString(),
                ""
        ));
    }
}