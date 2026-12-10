package org.asmp.aerologger.util;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.asmp.aerologger.db.Action;
import org.asmp.aerologger.db.DatabaseManager;
import org.asmp.aerologger.db.DatabaseManager.LookupPos;
import org.asmp.aerologger.db.LogRecord;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class InspectorUtil {

    private static final DateTimeFormatter HOVER_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM yyyy HH:mm:ss.SSS z")
            .withZone(ZoneId.of("UTC"));

    public static void performInspection(ServerPlayer player, BlockPos pos, Level level) {
        String dimension = level.dimension().location().toString();
        player.sendSystemMessage(Component.literal("§e--- History for [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] ---"));

        // Merge both halves for item logs of a double chest, generic flag for items only (lookup flags could be useful in the future)
        BlockState state = level.getBlockState(pos);
        List<LookupPos> positions = state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? List.of(new LookupPos(pos, false), new LookupPos(pos.relative(ChestBlock.getConnectedDirection(state)), true))
                : List.of(new LookupPos(pos, false));

        DatabaseManager.getLogsAt(dimension, positions)
                .thenAccept(logs -> Objects.requireNonNull(player.getServer()).execute(() -> {
                    if (logs.isEmpty()) {
                        player.sendSystemMessage(Component.literal("§7No logs recorded here."));
                        return;
                    }
                    InspectorCache.setLogs(player.getUUID(), logs);
                    displayLogPage(player, logs, 1);
                }));
    }

    public static void displayLogPage(ServerPlayer player, List<LogRecord> logs, int page) {
        if (logs.isEmpty()) {
            player.sendSystemMessage(Component.literal("§7No logs recorded here."));
            return;
        }

        int pageSize = 10;
        int totalPages = (int) Math.ceil((double) logs.size() / pageSize);
        int currentPage = Math.clamp(page, 1, totalPages);

        int startIndex = (currentPage - 1) * pageSize;
        int endIndex = Math.min(startIndex + pageSize, logs.size());

        MutableComponent header = Component.literal("§e--- History (Page " + currentPage + "/" + totalPages + ") ");

        if (currentPage > 1) {
            header.append(Component.literal("§a[< Previous] ").withStyle(style -> style
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§ePrevious Page")))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al page " + (currentPage - 1)))
            ));
        }

        if (currentPage < totalPages) {
            header.append(Component.literal("§a[Next >]").withStyle(style -> style
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§eNext Page")))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al page " + (currentPage + 1)))
            ));
        }

        header.append(Component.literal("§e---"));
        player.sendSystemMessage(header);

        long now = System.currentTimeMillis();

        for (int i = startIndex; i < endIndex; i++) {
            final int index = i;
            LogRecord record = logs.get(index);

            String hoverTime = HOVER_FORMATTER.format(Instant.ofEpochMilli(record.time()));
            String relativeTime = formatRelativeTime(now - record.time());
            MutableComponent timeComponent = Component.literal("§8[" + relativeTime + " ago]")
                    .withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§e" + hoverTime))));

            MutableComponent msg = Component.empty().append(timeComponent).append(" ");
            MutableComponent playerComp = createPlayerComponent(record);

            switch (record.action()) {
                case PLAYER_JOIN -> msg.append(Component.literal("§a+ ")).append(playerComp).append(Component.literal(" §ejoined Server"));
                case PLAYER_LEAVE -> msg.append(Component.literal("§c- ")).append(playerComp).append(Component.literal(" §eleft Server"));
                case SIGN_EDIT -> msg.append(Component.literal("§d✎ ")).append(playerComp).append(Component.literal(" §dedited sign §7(" + record.text() + ")"));
                case BOOK_EDIT, BOOK_SIGN -> msg.append(Component.literal("§d✎ ")).append(playerComp)
                        .append(Component.literal(record.action() == Action.BOOK_SIGN ? " §dsigned " : " §dedited "))
                        .append(itemName(record.type()).withStyle(ChatFormatting.LIGHT_PURPLE))
                        .append(Component.literal(" §7(" + record.text() + ")"));
                case INTERACT -> {
                    msg.append(Component.literal("§e* ")).append(playerComp).append(Component.literal(" §einteracted with "))
                            .append(blockName(record.type()).withStyle(ChatFormatting.GRAY));
                    if (record.other() != null) {
                        msg.append(Component.literal(" §8(Used ")).append(itemName(record.other()).withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal("§8)"));
                    }
                }
                case WATERLOG, UNWATERLOG -> msg.append(Component.literal("§9~ ")).append(playerComp)
                        .append(Component.literal(record.action() == Action.WATERLOG ? " §9waterlogged " : " §9unwaterlogged "))
                        .append(blockName(record.type()).withStyle(ChatFormatting.GRAY));
                case ADVANCEMENT -> {
                    // Advancement is rebuilt from the ID in the database
                    Component title = Optional.ofNullable(player.server.getAdvancements().get(ResourceLocation.parse(record.type())))
                            .flatMap(advancement -> advancement.value().display())
                            .map(DisplayInfo::getTitle)
                            .orElse(Component.literal(record.type()));
                    msg.append(Component.literal("§6★ ")).append(playerComp).append(Component.literal(" §6earned ")).append(title.copy().withStyle(ChatFormatting.GRAY));
                }
                case CHAT -> msg.append(Component.literal("§7> ")).append(playerComp).append(Component.literal("§7: ")).append(Component.literal(record.text()).withStyle(ChatFormatting.WHITE));
                case ITEM_ADD, ITEM_REMOVE -> appendContainerAction(msg, record, record.action() == Action.ITEM_ADD, playerComp, index);
                default -> appendBlockAction(msg, record, record.action() == Action.BREAK, playerComp, index);
            }

            MutableComponent coordComp = Component.literal(" §8[" + record.x() + ", " + record.y() + ", " + record.z() + "]")
                    .withStyle(style -> style
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§eClick to teleport")))
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tp " + record.x() + " " + record.y() + " " + record.z()))
                    );
            msg.append(coordComp);

            player.sendSystemMessage(msg);
        }
    }

    private static void appendContainerAction(MutableComponent msg, LogRecord record, boolean isItemAdd, MutableComponent playerComp, int index) {
        String actionIcon = isItemAdd ? "§a+" : "§c-";
        String actionWord = isItemAdd ? "added" : "removed";
        String actionColor = isItemAdd ? "§a" : "§c";
        String preposition = isItemAdd ? "to" : "from";
        ItemStack item = record.item();

        MutableComponent itemHoverComp = Component.literal("§f[")
                .append(item.getHoverName().copy().withStyle(ChatFormatting.AQUA))
                .append("§f]");

        // an item whose mod was removed comes back empty and has nothing to show
        if (!item.isEmpty()) {
            // chat can't carry an item count over 99, the line already prints the amount
            ItemStack hover = item.copyWithCount(1);
            itemHoverComp.withStyle(style -> style
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(hover)))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al get " + index))
            );
        }

        msg.append(Component.literal(actionIcon + " ")).append(playerComp).append(Component.literal(" " + actionColor + actionWord + " §7" + item.getCount() + "x "))
                .append(itemHoverComp).append(Component.literal(" §7" + preposition + " ")).append(holderName(record.other()).withStyle(ChatFormatting.WHITE));
    }

    private static void appendBlockAction(MutableComponent msg, LogRecord record, boolean isBreak, MutableComponent playerComp, int index) {
        String actionIcon = isBreak ? "§c-" : "§a+";
        String actionWord = isBreak ? "Broke" : "Placed";
        String actionColor = isBreak ? "§c" : "§a";

        ItemStack blockStack = createItemStackFromLog(record);
        if (blockStack.isEmpty()) blockStack = new ItemStack(Items.BARRIER);

        ItemStack finalBlockStack = blockStack;
        MutableComponent blockComponent = blockName(record.type())
                .withStyle(style -> style
                        .withColor(ChatFormatting.WHITE)
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(finalBlockStack)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al get " + index))
                );

        msg.append(Component.literal(actionIcon + " ")).append(playerComp).append(Component.literal(" " + actionColor + actionWord + " §7block ")).append(blockComponent);
    }

    // item rows give the logged stack, capped to one full stack, block rows the block's item (Stone when it has none)
    // join and leave rows have nothing to give
    public static ItemStack createItemStackFromLog(LogRecord record) {
        if (record.item() != null) return record.item().copyWithCount(Math.min(record.item().getCount(), record.item().getMaxStackSize()));
        if (record.type() == null) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(record.type())).orElse(Items.STONE));
    }

    // non-player actors such as flowing water have no uuid and show as plain grey text
    private static MutableComponent createPlayerComponent(LogRecord record) {
        String playerName = record.name();
        if (record.uuid() == null) return fluidName(playerName).withStyle(ChatFormatting.GRAY);

        return Component.literal(playerName).withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§eClick to message §b" + playerName)))
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tell " + playerName + " "))
        );
    }

    // names go out as translations, so each player sees the game's real name in their own language
    // an id whose mod was removed shows as the raw id
    private static MutableComponent blockName(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).map(Block::getName).orElseGet(() -> Component.literal(id));
    }

    private static MutableComponent itemName(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(item -> item.getDescription().copy()).orElseGet(() -> Component.literal(id));
    }

    private static MutableComponent fluidName(String id) {
        return BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(id)).map(fluid -> fluid.getFluidType().getDescription().copy()).orElseGet(() -> Component.literal(id));
    }

    // containers are blocks, or entities such as chest minecarts
    private static MutableComponent holderName(String id) {
        ResourceLocation key = ResourceLocation.parse(id);
        return BuiltInRegistries.BLOCK.getOptional(key).map(Block::getName)
                .or(() -> BuiltInRegistries.ENTITY_TYPE.getOptional(key).map(type -> type.getDescription().copy()))
                .orElseGet(() -> Component.literal(id));
    }

    private static String formatRelativeTime(long diffMillis) {
        if (diffMillis < 0) diffMillis = 0;
        long totalMillis = diffMillis;
        long totalSecs = totalMillis / 1000;
        long totalMins = totalSecs / 60;
        long totalHours = totalMins / 60;
        long totalDays = totalHours / 24;

        if (totalDays > 0) return totalDays + "d";
        if (totalHours > 0) return totalHours + "h";
        if (totalMins > 0) {
            long secsRem = totalSecs % 60;
            return String.format("%02d:%02d/m", totalMins, secsRem);
        }
        long millisRem = totalMillis % 1000;
        return String.format("%02d:%03d/s", totalSecs, millisRem);
    }
}