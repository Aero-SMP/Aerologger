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
import org.asmp.aerologger.util.InspectorCache.Result;
import org.asmp.aerologger.util.InspectorUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CommandListener {

    // a filter can be shortened to any start of its name, so u. is user. and t. is timemax
    private static final List<String> FILTERS = List.of("user", "xuser", "action", "radius", "include", "exclude", "timemax", "timemin", "pagemin");
    // 30s 5m 2h 1d 1w 1mo 1yr, a plain number is seconds
    private static final Pattern TIME = Pattern.compile("(\\d+)(s|m|h|d|w|mo|yr)?");

    private static final SuggestionProvider<CommandSourceStack> LOOKUP_SUGGESTIONS = (context, builder) -> {
        String input = builder.getRemaining();
        int lastSpace = input.lastIndexOf(' ');
        String token = input.substring(lastSpace + 1);
        int dot = token.indexOf('.');
        String filter = dot < 0 ? null : filter(token.substring(0, dot));

        // only the value being typed is replaced, the part after the dot or after the last comma of a list
        int start = filter == null ? 0 : Math.max(dot, token.lastIndexOf(',')) + 1;
        SuggestionsBuilder word = builder.createOffset(builder.getStart() + lastSpace + 1 + start);
        String typed = token.substring(start).toLowerCase(Locale.ROOT);

        // every user in the database, read off the server thread and handed back to it to send
        if ("user".equals(filter) || "xuser".equals(filter)) {
            return DatabaseManager.getUserNames(typed).thenApplyAsync(names -> {
                for (String name : names) word.suggest(name);
                return word.build();
            }, context.getSource().getServer());
        }

        List<String> options = new ArrayList<>();
        if (filter == null) {
            for (String name : FILTERS) options.add(name + ".");
        } else switch (filter) {
            case "action" -> {
                options.add("all");
                for (Action action : Action.values()) options.add(action.id);
            }
            case "include", "exclude" -> BuiltInRegistries.BLOCK.keySet().forEach(id -> options.add(id.toString()));
            case "timemin", "timemax" -> options.addAll(List.of("1s", "1m", "1h", "1d", "1w", "1mo", "1yr"));
        }

        // typing stone also finds the id with the minecraft namespace
        for (String option : options) {
            if (option.startsWith(typed) || option.startsWith("minecraft:" + typed)) word.suggest(option);
        }
        return word.buildFuture();
    };

    // null when what was typed before the dot is not the start of a filter name
    private static String filter(String typed) {
        if (typed.isEmpty()) return null;
        String lower = typed.toLowerCase(Locale.ROOT);
        for (String name : FILTERS) {
            if (name.startsWith(lower)) return name;
        }
        return null;
    }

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

            Result cached = InspectorCache.getResult(player.getUUID());
            if (cached == null) {
                player.sendSystemMessage(Component.literal("§cNo inspection history found. Inspect a block first."));
                return 0;
            }

            InspectorUtil.displayLogPage(player, cached, page);
        } catch (Exception ignored) {}
        return 1;
    }

    private int executeAdvancedLookup(CommandContext<CommandSourceStack> context) {
        try {
            ServerPlayer player = context.getSource().getPlayerOrException();

            List<String> users = new ArrayList<>();
            List<String> xusers = new ArrayList<>();
            Integer radius = null;
            long since = 0;
            long until = 0;
            int pagemin = 0;
            List<Action> actions = new ArrayList<>();
            boolean all = false;
            List<String> includes = new ArrayList<>();
            List<String> excludes = new ArrayList<>();
            long now = System.currentTimeMillis();

            for (String arg : StringArgumentType.getString(context, "query").split(" ")) {
                if (arg.isEmpty()) continue;
                int dot = arg.indexOf('.');
                String filter = dot < 0 ? null : filter(arg.substring(0, dot));
                String value = arg.substring(dot + 1);
                List<String> values = Arrays.stream(value.split(",")).filter(part -> !part.isEmpty()).toList();
                // a mistyped filter would otherwise be skipped and the lookup would search more than asked
                if (filter == null || values.isEmpty()) return fail(context, "Unknown filter: " + arg);

                switch (filter) {
                    case "user" -> users.addAll(values);
                    case "xuser" -> xusers.addAll(values);
                    case "include" -> includes.addAll(values);
                    case "exclude" -> excludes.addAll(values);
                    case "action" -> {
                        for (String id : values) {
                            if (id.equalsIgnoreCase("all")) {
                                all = true;
                                for (Action action : Action.values()) if (!action.isMessage()) actions.add(action);
                                continue;
                            }
                            Action action = Action.byId(id.toLowerCase(Locale.ROOT));
                            if (action == null) return fail(context, "Unknown action: " + id);
                            actions.add(action);
                        }
                    }
                    case "radius", "pagemin" -> {
                        if (!value.matches("\\d+")) return fail(context, "Unknown filter: " + arg);
                        // pagemin.100 starts where page 100 of the same lookup ended
                        if (filter.equals("pagemin")) pagemin = Integer.parseInt(value);
                        else radius = Integer.parseInt(value);
                    }
                    case "timemin", "timemax" -> {
                        Matcher time = TIME.matcher(value);
                        if (!time.matches()) return fail(context, "Unknown filter: " + arg);
                        long unit = switch (time.group(2) == null ? "s" : time.group(2)) {
                            case "m" -> 60_000L;
                            case "h" -> 3_600_000L;
                            case "d" -> 86_400_000L;
                            case "w" -> 604_800_000L;
                            case "mo" -> 2_592_000_000L;
                            case "yr" -> 31_536_000_000L;
                            default -> 1_000L;
                        };
                        long at = now - Long.parseLong(time.group(1)) * unit;
                        // timemax.1h is the last hour, timemin.1h is everything older than that
                        if (filter.equals("timemax")) since = at;
                        else until = at;
                    }
                }
            }

            if (!users.isEmpty() && !xusers.isEmpty()) return fail(context, "user. and xuser. cannot be used in the same lookup");
            if (all && users.isEmpty()) return fail(context, "action.all only works together with user.");

            player.sendSystemMessage(Component.literal("§e[AeroLogger] Performing advanced lookup..."));

            int skippedPages = pagemin;
            DatabaseManager.advancedLookup(
                    player.level().dimension().location().toString(),
                    player.blockPosition(),
                    users, xusers, radius, since, until, actions, includes, excludes, (long) pagemin * InspectorUtil.PAGE_SIZE
            ).thenAccept(lookup -> player.server.execute(() -> {
                if (!lookup.unknown().isEmpty()) {
                    player.sendSystemMessage(Component.literal("§cNothing was ever logged for: " + String.join(", ", lookup.unknown())));
                    return;
                }
                List<LogRecord> logs = lookup.rows();
                if (logs.isEmpty()) {
                    player.sendSystemMessage(Component.literal(skippedPages > 0 ? "§cNo results past page " + skippedPages + "." : "§cNo results found matching those filters."));
                    return;
                }
                player.sendSystemMessage(Component.literal("§aFound " + logs.size() + " results."));
                Result result = new Result(logs, skippedPages);
                InspectorCache.setResult(player.getUUID(), result);
                InspectorUtil.displayLogPage(player, result, skippedPages + 1);
            }));

        } catch (Exception e) {
            context.getSource().sendFailure(Component.literal("§cFailed to perform lookup: " + e.getMessage()));
        }
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal("§c" + message));
        return 0;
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