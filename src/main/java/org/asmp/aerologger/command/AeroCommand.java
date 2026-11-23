package org.asmp.aerologger.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AeroCommand {
    private static final Set<UUID> INSPECTING_PLAYERS = ConcurrentHashMap.newKeySet();

    public static boolean isInspecting(UUID uuid) {
        return INSPECTING_PLAYERS.contains(uuid);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("aerologger")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("inspect")
                                .executes(ctx -> toggleInspector(ctx.getSource()))
                        )
                        .then(Commands.literal("i")
                                .executes(ctx -> toggleInspector(ctx.getSource()))
                        )
        );
    }

    private static int toggleInspector(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("Only players can execute this command."));
            return 0;
        }

        UUID uuid = player.getUUID();
        if (INSPECTING_PLAYERS.contains(uuid)) {
            INSPECTING_PLAYERS.remove(uuid);
            player.sendSystemMessage(Component.literal("§c[AeroLogger] Inspector mode disabled."));
        } else {
            INSPECTING_PLAYERS.add(uuid);
            player.sendSystemMessage(Component.literal("§a[AeroLogger] Inspector mode enabled. Click a block to inspect it."));
        }

        return 1;
    }
}