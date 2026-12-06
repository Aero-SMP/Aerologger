package org.asmp.aerologger.event;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.LogRecord;
import org.asmp.aerologger.util.InspectorCache;
import org.asmp.aerologger.util.InspectorUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class CommandListener {

    private static final SuggestionProvider<CommandSourceStack> LOOKUP_SUGGESTIONS = (context, builder) -> {
        String input = builder.getRemaining();
        int lastSpace = input.lastIndexOf(' ');
        String currentToken = lastSpace == -1 ? input : input.substring(lastSpace + 1);
        String prefix = currentToken.toLowerCase();

        // Shift the builder to only replace the word currently being typed
        SuggestionsBuilder word = builder.createOffset(builder.getStart() + lastSpace + 1);

        // every user in the database, read off the server thread and handed back to it to send
        if (prefix.startsWith("user.")) {
            return DatabaseManager.getUserNames(prefix.substring(5)).thenApplyAsync(names -> {
                for (String name : names) word.suggest("user." + name);
                return word.build();
            }, context.getSource().getServer());
        }

        List<String> suggestions = new ArrayList<>();
        if (prefix.startsWith("action.")) {
            for (Action action : Action.values()) suggestions.add("action." + action.id);
        } else if (prefix.startsWith("include.") || prefix.startsWith("exclude.")) {
            String base = prefix.startsWith("include.") ? "include." : "exclude.";
            BuiltInRegistries.BLOCK.keySet().forEach(loc -> suggestions.add(base + loc.toString()));
        } else if (prefix.startsWith("timemin.") || prefix.startsWith("timemax.")) {
            String base = prefix.startsWith("timemin.") ? "timemin." : "timemax.";
            suggestions.addAll(List.of(base + "1s", base + "1m", base + "1h", base + "1d", base + "1w", base + "1mo", base + "1yr"));
        } else {
            suggestions.addAll(List.of("user.", "radius.", "include.", "exclude.", "timemin.", "timemax.", "action."));
        }

        for (String suggestion : suggestions) {
            if (suggestion.toLowerCase().startsWith(prefix)) {
                word.suggest(suggestion);
            }
        }
        return word.buildFuture();
    };

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("al")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("inspect").executes(this::toggleInspect))
                        .then(Commands.literal("i").executes(this::toggleInspect))
                        .then(Commands.literal("page")
                                .then(Commands.argument("number", IntegerArgumentType.integer(1)).executes(this::executePage)))
                        .then(Commands.literal("lookup")
                                .then(Commands.argument("query", StringArgumentType.greedyString()).suggests(LOOKUP_SUGGESTIONS).executes(this::executeAdvancedLookup)))
                        .then(Commands.literal("get")
                                .then(Commands.argument("index", IntegerArgumentType.integer(0)).executes(this::giveInspectedItem)))
                        .executes(this::toggleInspect)
        );
    }

    private int toggleInspect(CommandContext<CommandSourceStack> context) {
        try {
            ServerPlayer player = context.getSource().getPlayerOrException();
            boolean enabled = InspectorCache.toggle(player.getUUID());
            if (enabled) {
                player.sendSystemMessage(Component.literal("§a[AeroLogger] Inspector enabled."));
                player.sendSystemMessage(Component.literal("§7- Left-Click a block to see its history."));
                player.sendSystemMessage(Component.literal("§7- Right-Click a block face to see placed adjacent blocks."));
            } else {
                player.sendSystemMessage(Component.literal("§c[AeroLogger] Inspector disabled."));
            }
        } catch (Exception ignored) {}
        return 1;
    }

    private int executePage(CommandContext<CommandSourceStack> context) {
        try {
            ServerPlayer player = context.getSource().getPlayerOrException();
            int page = IntegerArgumentType.getInteger(context, "number");

            List<LogRecord> cachedLogs = InspectorCache.getLogs(player.getUUID());
            if (cachedLogs == null || cachedLogs.isEmpty()) {
                player.sendSystemMessage(Component.literal("§cNo inspection history found. Inspect a block first."));
                return 0;
            }

            InspectorUtil.displayLogPage(player, cachedLogs, page);
        } catch (Exception ignored) {}
        return 1;
    }

    private int executeAdvancedLookup(CommandContext<CommandSourceStack> context) {
        try {
            ServerPlayer player = context.getSource().getPlayerOrException();
            String query = StringArgumentType.getString(context, "query");

            String user = null;
            Integer radius = null;
            String timeMin = null;
            String timeMax = null;
            Action action = null;
            List<String> includes = new ArrayList<>();
            List<String> excludes = new ArrayList<>();

            String[] args = query.split(" ");
            for (String arg : args) {
                if (arg.startsWith("user.")) user = arg.substring(5);
                else if (arg.startsWith("radius.")) radius = Integer.parseInt(arg.substring(7));
                else if (arg.startsWith("timemin.")) timeMin = arg.substring(8);
                else if (arg.startsWith("timemax.")) timeMax = arg.substring(8);
                else if (arg.startsWith("action.")) {
                    String id = arg.substring(7);
                    action = Action.byId(id);
                    if (action == null) {
                        context.getSource().sendFailure(Component.literal("§cUnknown action: " + id));
                        return 0;
                    }
                }
                else if (arg.startsWith("include.")) includes.add(arg.substring(8));
                else if (arg.startsWith("exclude.")) excludes.add(arg.substring(8));
            }

            player.sendSystemMessage(Component.literal("§e[AeroLogger] Performing advanced lookup..."));

            DatabaseManager.advancedLookup(
                    player.level().dimension().location().toString(),
                    player.blockPosition(),
                    user, radius, timeMin, timeMax, action, includes, excludes
            ).thenAccept(logs -> Objects.requireNonNull(player.getServer()).execute(() -> {
                if (logs == null || logs.isEmpty()) {
                    player.sendSystemMessage(Component.literal("§cNo results found matching those filters."));
                    return;
                }
                player.sendSystemMessage(Component.literal("§aFound " + logs.size() + " results."));
                InspectorCache.setLogs(player.getUUID(), logs);
                InspectorUtil.displayLogPage(player, logs, 1);
            }));

        } catch (Exception e) {
            context.getSource().sendFailure(Component.literal("§cFailed to perform lookup: " + e.getMessage()));
        }
        return 1;
    }

    private int giveInspectedItem(CommandContext<CommandSourceStack> context) {
        try {
            ServerPlayer player = context.getSource().getPlayerOrException();
            if (!player.isCreative()) {
                player.sendSystemMessage(Component.literal("§c[AeroLogger] You must be in Creative mode to retrieve inspected items."));
                return 0;
            }

            int index = IntegerArgumentType.getInteger(context, "index");
            LogRecord record = InspectorCache.getLog(player.getUUID(), index);
            if (record == null) {
                player.sendSystemMessage(Component.literal("§c[AeroLogger] Log entry expired or not found. Please inspect again."));
                return 0;
            }

            ItemStack stack = InspectorUtil.createItemStackFromLog(record);
            if (stack.isEmpty()) {
                player.sendSystemMessage(Component.literal("§c[AeroLogger] Failed to parse item data from log record."));
                return 0;
            }

            MutableComponent itemName = stack.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.AQUA);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
                player.sendSystemMessage(Component.literal("§e[AeroLogger] Inventory full! Dropped item on the ground."));
            } else {
                player.sendSystemMessage(Component.literal("§a[AeroLogger] Given ").append(itemName).append(" §awith data."));
            }
        } catch (Exception e) {
            context.getSource().sendFailure(Component.literal("§cFailed to retrieve item: " + e.getMessage()));
        }
        return 1;
    }
}