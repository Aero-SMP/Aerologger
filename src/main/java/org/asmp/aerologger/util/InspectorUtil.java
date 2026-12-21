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
import net.minecraft.server.MinecraftServer;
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
import org.asmp.aerologger.util.InspectorCache.Result;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

public class InspectorUtil {

    private static final DateTimeFormatter HOVER_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM yyyy HH:mm:ss.SSS z")
            .withZone(ZoneId.of("UTC"));
    public static final int PAGE_SIZE = 10;

    public static void performInspection(ServerPlayer player, BlockPos pos, Level level) {
        String dimension = level.dimension().location().toString();
        player.sendSystemMessage(Component.literal("§e--- History for [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] ---"));

        // Merge both halves for item logs of a double chest, generic flag for items only (lookup flags could be useful in the future)
        BlockState state = level.getBlockState(pos);
        List<LookupPos> positions = state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                ? List.of(new LookupPos(pos, false), new LookupPos(pos.relative(ChestBlock.getConnectedDirection(state)), true))
                : List.of(new LookupPos(pos, false));

        DatabaseManager.getLogsAt(dimension, positions)
                .thenAccept(logs -> player.server.execute(() -> {
                    if (logs.isEmpty()) {
                        player.sendSystemMessage(Component.literal("§7No logs recorded here."));
                        return;
                    }
                    Result result = new Result(logs, 0);
                    InspectorCache.setResult(player.getUUID(), result);
                    displayLogPage(player, result, 1);
                }));
    }

    // every caller has already told the player when nothing was found, so logs is never empty here
    public static void displayLogPage(ServerPlayer player, Result result, int page) {
        List<LogRecord> logs = result.logs();
        int firstPage = result.pagemin() + 1;
        int totalPages = result.pagemin() + (logs.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int currentPage = Math.clamp(page, firstPage, totalPages);

        long now = System.currentTimeMillis();
        int startIndex = (currentPage - firstPage) * PAGE_SIZE;
        int endIndex = Math.min(startIndex + PAGE_SIZE, logs.size());
        for (int i = startIndex; i < endIndex; i++) {
            LogRecord record = logs.get(i);
            String hoverTime = HOVER_FORMATTER.format(Instant.ofEpochMilli(record.time()));
            MutableComponent time = Component.literal("§7[" + formatRelativeTime(now - record.time()) + " ago]")
                    .withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§e" + hoverTime))));

            player.sendSystemMessage(Component.empty().append(time).append(" ").append(describe(record, i, player.server))
                    .append(button(" §a[" + record.x() + ", " + record.y() + ", " + record.z() + "]", "§eClick to teleport", ClickEvent.Action.RUN_COMMAND, "/tp " + record.x() + " " + record.y() + " " + record.z())));
        }

        // Move paging below
        MutableComponent footer = Component.literal("§e--- History (Page " + currentPage + "/" + totalPages + ") ");
        if (currentPage > firstPage) footer.append(button("§a[< Previous] ", "§ePrevious Page", ClickEvent.Action.RUN_COMMAND, "/al page " + (currentPage - 1)));
        if (currentPage < totalPages) footer.append(button("§a[Next >]", "§eNext Page", ClickEvent.Action.RUN_COMMAND, "/al page " + (currentPage + 1)));
        player.sendSystemMessage(footer.append("§e---"));
    }

    // one chat line per action, a new action doesn't compile until it gets its own line here
    private static MutableComponent describe(LogRecord record, int index, MinecraftServer server) {
        MutableComponent actor = createPlayerComponent(record);
        return switch (record.action()) {
            case BREAK -> blockLine("§c-", actor, "§cBroke", record, index);
            case PLACE -> blockLine("§a+", actor, "§aPlaced", record, index);
            case WATERLOG, UNWATERLOG -> line("§9~", actor, record.action() == Action.WATERLOG ? "§9waterlogged " : "§9unwaterlogged ")
                    .append(blockName(record.type()).withStyle(ChatFormatting.GRAY));
            case INTERACT -> {
                MutableComponent line = line("§e*", actor, "§einteracted with ").append(blockName(record.type()).withStyle(ChatFormatting.GRAY));
                if (record.other() != null) line.append(" §7(Used ").append(itemName(record.other()).withStyle(ChatFormatting.WHITE)).append("§7)");
                yield line;
            }
            case SIGN_EDIT -> line("§d✎", actor, "§dedited sign §7(" + record.text() + ")");
            case PLUNGER -> line("§e*", actor, "§econnected two plungers");
            case ITEM_ADD -> containerLine("§a+", actor, "§aadded", "to", record, index);
            case ITEM_REMOVE -> containerLine("§c-", actor, "§cremoved", "from", record, index);
            case ORDER -> {
                MutableComponent line = itemLine("§6→", actor, "§6ordered", record, index);
                // the address box can be left empty
                if (!record.text().isEmpty()) line.append(" §7to ").append(Component.literal(record.text()).withStyle(ChatFormatting.WHITE));
                yield line;
            }
            case DROP -> itemLine("§c-", actor, "§cdropped", record, index);
            case PICKUP -> itemLine("§a+", actor, "§apicked up", record, index);
            case CRAFT -> itemLine("§e*", actor, "§ecrafted", record, index);
            case CONSUME -> itemLine("§e*", actor, "§econsumed", record, index);
            case BOOK_EDIT, BOOK_SIGN -> line("§d✎", actor, record.action() == Action.BOOK_SIGN ? "§dsigned " : "§dedited ")
                    .append(itemName(record.type()).withStyle(ChatFormatting.LIGHT_PURPLE))
                    .append(" §7(" + record.text() + ")");
            case PLAYER_JOIN -> line("§a+", actor, "§ejoined Server");
            case PLAYER_LEAVE -> line("§c-", actor, "§eleft Server");
            case ADVANCEMENT -> {
                // Advancement is rebuilt from the ID in the database
                Component title = Optional.ofNullable(server.getAdvancements().get(ResourceLocation.parse(record.type())))
                        .flatMap(advancement -> advancement.value().display())
                        .map(DisplayInfo::getTitle)
                        .orElse(Component.literal(record.type()));
                yield line("§6★", actor, "§6earned ").append(title.copy().withStyle(ChatFormatting.GRAY));
            }
            case CHAT -> Component.literal("§7> ").append(actor).append("§7: ").append(Component.literal(record.text()).withStyle(ChatFormatting.WHITE));
            case COMMAND -> line("§7>", actor, "§7ran ").append(Component.literal("/" + record.text()).withStyle(ChatFormatting.WHITE));
            case KILL -> {
                MutableComponent line = line("§c✖", actor, "§ckilled ").append(entityName(record.type()).withStyle(ChatFormatting.GRAY));
                if (record.text() != null) line.append(" §7(" + record.text() + ")");
                yield line;
            }
            case EXPLODE -> line("§c✹", actor, "§cexploded");
            case DEATH -> line("§c✖", actor, "§cdied §7(" + record.text() + ")");
            case THROW, SHOOT -> line("§7?", actor, "§7" + record.action().id);
        };
    }

    // icon, who did it, then what they did
    private static MutableComponent line(String icon, MutableComponent actor, String words) {
        return Component.literal(icon + " ").append(actor).append(" " + words);
    }

    private static MutableComponent blockLine(String icon, MutableComponent actor, String word, LogRecord record, int index) {
        ItemStack stack = createItemStackFromLog(record);
        return line(icon, actor, word + " §7block ")
                .append(itemLink(blockName(record.type()).withStyle(ChatFormatting.WHITE), stack.isEmpty() ? new ItemStack(Items.BARRIER) : stack, index));
    }

    private static MutableComponent itemLine(String icon, MutableComponent actor, String word, LogRecord record, int index) {
        ItemStack item = record.item();
        MutableComponent name = Component.literal("§f[").append(item.getHoverName().copy().withStyle(ChatFormatting.AQUA)).append("§f]");
        // an item whose mod was removed comes back empty and has nothing to show
        // chat can't carry an item count over 99, the line already prints the amount
        if (!item.isEmpty()) name = itemLink(name, item.copyWithCount(1), index);
        return line(icon, actor, word + " §7" + item.getCount() + "x ").append(name);
    }

    private static MutableComponent containerLine(String icon, MutableComponent actor, String word, String preposition, LogRecord record, int index) {
        return itemLine(icon, actor, word, record, index).append(" §7" + preposition + " ").append(holderName(record.other()).withStyle(ChatFormatting.WHITE));
    }

    // hovering shows the logged item, clicking gives it back with /al get
    private static MutableComponent itemLink(MutableComponent text, ItemStack hover, int index) {
        return text.withStyle(style -> style
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(hover)))
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al get " + index)));
    }

    private static MutableComponent button(String text, String hover, ClickEvent.Action action, String value) {
        return Component.literal(text).withStyle(style -> style
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover)))
                .withClickEvent(new ClickEvent(action, value)));
    }

    // item rows give the logged stack, capped to one full stack, block rows the block's item (Stone when it has none)
    // join and leave rows have nothing to give
    public static ItemStack createItemStackFromLog(LogRecord record) {
        if (record.item() != null) return record.item().copyWithCount(Math.min(record.item().getCount(), record.item().getMaxStackSize()));
        if (record.type() == null) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(record.type())).orElse(Items.STONE));
    }

    // non-player actors such as flowing water or an enderman have no uuid and show as plain grey text
    private static MutableComponent createPlayerComponent(LogRecord record) {
        String playerName = record.name();
        if (record.uuid() == null) return actorName(playerName).withStyle(ChatFormatting.GRAY);
        return button(playerName, "§eClick to copy §3" + playerName, ClickEvent.Action.COPY_TO_CLIPBOARD, playerName).withStyle(ChatFormatting.DARK_AQUA);
    }

    // names go out as translations, so each player sees the game's real name in their own language
    // an id whose mod was removed shows as the raw id
    private static MutableComponent blockName(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).map(Block::getName).orElseGet(() -> Component.literal(id));
    }

    private static MutableComponent itemName(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(item -> item.getDescription().copy()).orElseGet(() -> Component.literal(id));
    }

    private static MutableComponent actorName(String id) {
        ResourceLocation key = ResourceLocation.parse(id);
        return BuiltInRegistries.FLUID.getOptional(key).map(fluid -> fluid.getFluidType().getDescription().copy())
                .or(() -> BuiltInRegistries.ENTITY_TYPE.getOptional(key).map(type -> type.getDescription().copy()))
                .orElseGet(() -> Component.literal(id));
    }

    private static MutableComponent entityName(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(id)).map(type -> type.getDescription().copy()).orElseGet(() -> Component.literal(id));
    }

    // containers are blocks, or entities such as chest minecarts
    private static MutableComponent holderName(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).map(Block::getName).orElseGet(() -> entityName(id));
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
