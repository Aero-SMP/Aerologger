package org.asmp.aerologger.util;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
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
            String action = record.action().toLowerCase();

            boolean isBreak = action.equals("break");
            boolean isInteract = action.equals("interact");
            boolean isItemAdd = action.equals("item-add");
            boolean isItemRemove = action.equals("item-remove");
            boolean isSignEdit = action.equals("sign-edit");
            boolean isJoin = action.equals("player-join");
            boolean isLeave = action.equals("player-leave");
            boolean isWaterlog = action.equals("waterlog");
            boolean isAdvancement = action.equals("advancement");

            String hoverTime = HOVER_FORMATTER.format(Instant.ofEpochMilli(record.timestamp()));
            String relativeTime = formatRelativeTime(now - record.timestamp());
            MutableComponent timeComponent = Component.literal("§8[" + relativeTime + " ago]")
                    .withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§e" + hoverTime))));

            MutableComponent msg = Component.empty().append(timeComponent).append(" ");
            MutableComponent playerComp = createPlayerComponent(record.playerName());

            if (isJoin) {
                msg.append(Component.literal("§a+ ")).append(playerComp).append(Component.literal(" §ejoined Server"));
            } else if (isLeave) {
                msg.append(Component.literal("§c- ")).append(playerComp).append(Component.literal(" §eleft Server"));
            } else if (isSignEdit) {
                String signData = record.blockData() != null ? record.blockData() : "";
                msg.append(Component.literal("§d✎ ")).append(playerComp).append(Component.literal(" §dedited sign §7(" + signData + ")"));
            } else if (isInteract) {
                String blockName = formatBlockName(record.blockId().replace("minecraft:", ""));
                msg.append(Component.literal("§e* ")).append(playerComp).append(Component.literal(" §einteracted with §7" + blockName));
                if (record.blockData() != null && !record.blockData().isEmpty()) {
                    msg.append(Component.literal(" §8(" + record.blockData() + ")"));
                }
            } else if (isWaterlog) {
                msg.append(Component.literal("§9~ ")).append(playerComp).append(Component.literal(" §9" + record.blockData() + " §7" + formatBlockName(record.blockId().replace("minecraft:", ""))));
            } else if (isAdvancement) {
                // Advancement is rebuilt from the ID in the database
                Component title = Optional.ofNullable(player.server.getAdvancements().get(ResourceLocation.parse(record.blockId())))
                        .flatMap(advancement -> advancement.value().display())
                        .map(DisplayInfo::getTitle)
                        .orElse(Component.literal(record.blockId()));
                msg.append(Component.literal("§6★ ")).append(playerComp).append(Component.literal(" §6earned ")).append(title.copy().withStyle(ChatFormatting.GRAY));
            } else if (isItemAdd || isItemRemove) {
                parseAndAppendContainerAction(msg, player, record, isItemAdd, playerComp, index);
            } else {
                parseAndAppendBlockAction(msg, player, record, isBreak, playerComp, index);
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

    private static void parseAndAppendContainerAction(MutableComponent msg, ServerPlayer player, LogRecord record, boolean isItemAdd, MutableComponent playerComp, int index) {
        String containerName = "Container";
        ItemStack hoverItem = ItemStack.EMPTY;

        if (record.blockData() != null && record.blockData().contains(" | ITEM_NBT: ")) {
            String[] parts = record.blockData().split(" \\| ITEM_NBT: ");
            containerName = formatBlockName(parts[0].replace("minecraft:", ""));
            try {
                CompoundTag itemTag = TagParser.parseTag(parts[1]);
                hoverItem = ItemStack.CODEC.parse(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), itemTag)
                        .result().orElse(ItemStack.EMPTY);
            } catch (Exception ignored) {}
        }

        String actionIcon = isItemAdd ? "§a+" : "§c-";
        String actionWord = isItemAdd ? "added" : "removed";
        String actionColor = isItemAdd ? "§a" : "§c";
        String preposition = isItemAdd ? "to" : "from";
        int count = hoverItem.isEmpty() ? 1 : hoverItem.getCount();

        MutableComponent itemHoverComp = Component.literal("§f[")
                .append(hoverItem.getHoverName().copy().withStyle(style -> style.withColor(net.minecraft.ChatFormatting.AQUA)))
                .append("§f]");

        if (!hoverItem.isEmpty()) {
            ItemStack finalHover = hoverItem.copy();
            itemHoverComp.withStyle(style -> style
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(finalHover)))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al get " + index))
            );
        }

        msg.append(Component.literal(actionIcon + " ")).append(playerComp).append(Component.literal(" " + actionColor + actionWord + " §7" + count + "x "))
                .append(itemHoverComp).append(Component.literal(" §7" + preposition + " §f" + containerName));
    }

    private static void parseAndAppendBlockAction(MutableComponent msg, ServerPlayer player, LogRecord record, boolean isBreak, MutableComponent playerComp, int index) {
        String actionIcon = isBreak ? "§c-" : "§a+";
        String actionWord = isBreak ? "Broke" : "Placed";
        String actionColor = isBreak ? "§c" : "§a";

        String formattedBlockName = formatBlockName(record.blockId().replace("minecraft:", ""));
        ItemStack blockStack = createItemStackFromLog(record, player.registryAccess());

        if (blockStack.isEmpty() || blockStack.getCount() <= 0) blockStack = new ItemStack(Items.BARRIER);

        ItemStack finalBlockStack = blockStack;
        MutableComponent blockComponent = Component.literal("§f" + formattedBlockName)
                .withStyle(style -> style
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(finalBlockStack)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/al get " + index))
                );

        msg.append(Component.literal(actionIcon + " ")).append(playerComp).append(Component.literal(" " + actionColor + actionWord + " §7block ")).append(blockComponent);
    }

    public static ItemStack createItemStackFromLog(LogRecord record, HolderLookup.Provider registries) {
        try {
            if (record.blockData() != null && !record.blockData().isEmpty()) {
                String nbtStr = record.blockData();

                if (nbtStr.contains(" | ITEM_NBT: ")) {
                    nbtStr = nbtStr.split(" \\| ITEM_NBT: ")[1];
                    CompoundTag tag = TagParser.parseTag(nbtStr);
                    ItemStack parsed = ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                            .result().orElse(ItemStack.EMPTY);
                    if (parsed.getCount() <= 0) parsed.setCount(1);
                    return parsed;
                }

                if (nbtStr.contains(" | NBT: ")) nbtStr = nbtStr.split(" \\| NBT: ")[1];

                ResourceLocation loc = ResourceLocation.parse(record.blockId());
                Item item = BuiltInRegistries.ITEM.getOptional(loc).orElse(Items.STONE);
                ItemStack stack = new ItemStack(item);

                if (nbtStr.trim().startsWith("{")) {
                    CompoundTag tag = TagParser.parseTag(nbtStr);
                    if (tag.contains("Items", net.minecraft.nbt.Tag.TAG_LIST)) {
                        net.minecraft.nbt.ListTag itemsNbt = tag.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
                        java.util.List<ItemStack> containerItems = new java.util.ArrayList<>();
                        for (int i = 0; i < itemsNbt.size(); i++) {
                            ItemStack.parse(registries, itemsNbt.getCompound(i)).ifPresent(containerItems::add);
                        }
                        stack.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(containerItems));
                    } else {
                        tag.remove("x"); tag.remove("y"); tag.remove("z");
                        stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
                    }
                }
                if (stack.getCount() <= 0) stack.setCount(1);
                return stack;
            }
        } catch (Exception ignored) {}

        ResourceLocation loc = ResourceLocation.parse(record.blockId());
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(loc).orElse(Items.STONE));
    }

    private static MutableComponent createPlayerComponent(String playerName) {
        if (playerName == null || !playerName.matches("^[a-zA-Z0-9_]{1,16}$")) {
            return Component.literal(playerName != null ? playerName : "Environment")
                    .withStyle(net.minecraft.ChatFormatting.GRAY);
        }

        return Component.literal(playerName).withStyle(style -> style
                .withColor(net.minecraft.ChatFormatting.AQUA)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§eClick to message §b" + playerName)))
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tell " + playerName + " "))
        );
    }

    private static String formatBlockName(String blockId) {
        String[] parts = blockId.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
            if (i < parts.length - 1) sb.append(" ");
        }
        return sb.toString();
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