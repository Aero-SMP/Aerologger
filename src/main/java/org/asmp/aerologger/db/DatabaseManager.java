package org.asmp.aerologger.db;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.util.DebugLogger;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class DatabaseManager {
    private static Connection writeConnection;
    // every lookup opens its own connection, so nobody waits for someone else's slow lookup
    private static String url;

    private static final BlockingQueue<LogRecord> logQueue = new LinkedBlockingQueue<>();
    private static final ExecutorService writeExecutor = Executors.newSingleThreadExecutor();
    private static volatile boolean running = true;

    // item components are encoded and decoded against the server's registries
    private static RegistryOps<Tag> ops;

    // users with a uuid are players, keyed by uuid so a renamed player keeps one id
    // users without one are non-player actors such as flowing water, keyed by their id such as minecraft:water
    // joins, leaves and advancements go to player_events, chat and commands to messages
    // neither has a block for the actions position index to find
    private static final String SCHEMA = """
            CREATE TABLE users (id INTEGER PRIMARY KEY, uuid TEXT, name TEXT NOT NULL);
            CREATE UNIQUE INDEX users_uuid ON users(uuid) WHERE uuid IS NOT NULL;
            CREATE UNIQUE INDEX users_actor ON users(name) WHERE uuid IS NULL;
            CREATE INDEX users_name ON users(name COLLATE NOCASE);
            CREATE TABLE levels (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE);
            CREATE TABLE materials (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE);
            CREATE TABLE nbt (id INTEGER PRIMARY KEY, hash BLOB NOT NULL UNIQUE, data TEXT NOT NULL);
            CREATE TABLE actions (
                time INTEGER NOT NULL,
                user INTEGER NOT NULL,
                level INTEGER NOT NULL,
                x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                action INTEGER NOT NULL,
                type INTEGER,
                other INTEGER,
                amount INTEGER,
                nbt INTEGER,
                text TEXT
            );
            CREATE INDEX actions_pos ON actions(level, x, y, z, time);
            CREATE INDEX actions_user ON actions(user, time);
            CREATE INDEX actions_time ON actions(level, time);
            CREATE INDEX actions_action ON actions(level, action, time, x, y, z);
            CREATE TABLE messages (
                time INTEGER NOT NULL,
                user INTEGER NOT NULL,
                level INTEGER NOT NULL,
                x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                action INTEGER NOT NULL,
                text TEXT NOT NULL
            );
            CREATE INDEX messages_user ON messages(user, time);
            CREATE INDEX messages_time ON messages(level, time);
            CREATE TABLE player_events (
                time INTEGER NOT NULL,
                user INTEGER NOT NULL,
                level INTEGER NOT NULL,
                x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                action INTEGER NOT NULL,
                type INTEGER
            );
            CREATE INDEX player_events_user ON player_events(user, time);
            CREATE INDEX player_events_time ON player_events(level, time);
            PRAGMA user_version = 1
            """;

    // writer thread only
    private static PreparedStatement insertAction;
    private static PreparedStatement insertPlayerEvent;
    private static PreparedStatement insertMessage;
    private static PreparedStatement upsertPlayer;
    private static PreparedStatement upsertActor;
    private static PreparedStatement upsertLevel;
    private static PreparedStatement upsertMaterial;
    private static PreparedStatement selectNbt;
    private static PreparedStatement insertNbt;
    private static MessageDigest sha256;

    // ids of names already in the database, so a known name costs no query
    private record User(int id, String name) {}
    private static final Map<UUID, User> playerIds = new HashMap<>();
    private static final Map<String, Integer> actorIds = new HashMap<>();
    private static final Map<String, Integer> levelIds = new HashMap<>();
    private static final Map<String, Integer> materialIds = new HashMap<>();

    public static void init(File serverDir, RegistryAccess registries) {
        try {
            Path dbPath = serverDir.toPath().resolve("aerologger.db");
            File dbFile = dbPath.toFile();

            Class<?> driverClass = null;
            ClassLoader[] classLoaders = new ClassLoader[]{
                    DatabaseManager.class.getClassLoader(),
                    Thread.currentThread().getContextClassLoader(),
                    ClassLoader.getSystemClassLoader()
            };

            for (ClassLoader cl : classLoaders) {
                if (cl == null) continue;
                try {
                    driverClass = Class.forName("org.sqlite.JDBC", true, cl);
                    break;
                } catch (ClassNotFoundException ignored) {}
            }

            if (driverClass == null) return;
            Driver driver = (Driver) driverClass.getDeclaredConstructor().newInstance();
            DriverManager.registerDriver(new DriverShim(driver));

            url = "jdbc:sqlite:" + dbFile.getAbsolutePath();

            writeConnection = DriverManager.getConnection(url);
            ops = registries.createSerializationContext(NbtOps.INSTANCE);

            try (Statement stmt = writeConnection.createStatement()) {
                stmt.execute("PRAGMA journal_mode = WAL;");
                stmt.execute("PRAGMA synchronous = NORMAL;");

                int version;
                try (ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
                    version = rs.getInt(1);
                }
                if (version == 0) {
                    writeConnection.setAutoCommit(false);
                    for (String ddl : SCHEMA.split(";")) stmt.execute(ddl);
                    writeConnection.commit();
                    writeConnection.setAutoCommit(true);
                }
            }

            insertAction = writeConnection.prepareStatement("INSERT INTO actions(time, user, level, x, y, z, action, type, other, amount, nbt, text) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)");
            insertPlayerEvent = writeConnection.prepareStatement("INSERT INTO player_events(time, user, level, x, y, z, action, type) VALUES(?,?,?,?,?,?,?,?)");
            insertMessage = writeConnection.prepareStatement("INSERT INTO messages(time, user, level, x, y, z, action, text) VALUES(?,?,?,?,?,?,?,?)");
            // the update on conflict is what makes RETURNING give back the existing id, for players it also stores a new name
            upsertPlayer = writeConnection.prepareStatement("INSERT INTO users(uuid, name) VALUES(?, ?) ON CONFLICT(uuid) WHERE uuid IS NOT NULL DO UPDATE SET name = excluded.name RETURNING id");
            upsertActor = writeConnection.prepareStatement("INSERT INTO users(name) VALUES(?) ON CONFLICT(name) WHERE uuid IS NULL DO UPDATE SET name = excluded.name RETURNING id");
            upsertLevel = writeConnection.prepareStatement("INSERT INTO levels(name) VALUES(?) ON CONFLICT(name) DO UPDATE SET name = excluded.name RETURNING id");
            upsertMaterial = writeConnection.prepareStatement("INSERT INTO materials(name) VALUES(?) ON CONFLICT(name) DO UPDATE SET name = excluded.name RETURNING id");
            selectNbt = writeConnection.prepareStatement("SELECT id FROM nbt WHERE hash = ?");
            insertNbt = writeConnection.prepareStatement("INSERT INTO nbt(hash, data) VALUES(?, ?) RETURNING id");
            sha256 = MessageDigest.getInstance("SHA-256");

            writeExecutor.submit(DatabaseManager::processQueue);
            DebugLogger.log("Database initialized successfully.");
        } catch (Exception e) {
            DebugLogger.log("EXCEPTION during database initialization:", e);
        }
    }

    public static void queueLog(LogRecord record) {
        if (writeConnection != null) logQueue.offer(record);
    }

    // writer thread encodes the item's components later, so pass a copy (stack.copy()) nothing else touches
    public static void queueItemLog(Player player, BlockPos pos, String holderId, ItemStack copy, Action action, long time) {
        if (player.isFakePlayer()) return;

        queueLog(new LogRecord(
                time,
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                action,
                BuiltInRegistries.ITEM.getKey(copy.getItem()).toString(),
                holderId,
                copy,
                null
        ));
    }

    private static void processQueue() {
        while (running || !logQueue.isEmpty()) {
            try {
                List<LogRecord> batch = new ArrayList<>();
                LogRecord first = logQueue.poll(1000, TimeUnit.MILLISECONDS);

                if (first != null) {
                    batch.add(first);
                    logQueue.drainTo(batch, 99);
                }

                if (!batch.isEmpty()) {
                    writeBatchToDatabase(batch);
                }
            } catch (InterruptedException ignored) {
            } catch (Exception e) {
                DebugLogger.log("CRITICAL ERROR in queue thread:", e);
            }
        }
    }

    private static void writeBatchToDatabase(List<LogRecord> batch) {
        try {
            writeConnection.setAutoCommit(false);

            for (LogRecord record : batch) {
                // join, leave, advancement and chat rows do not have block or item info
                PreparedStatement insert = record.action().isPlayerEvent() ? insertPlayerEvent : record.action().isMessage() ? insertMessage : insertAction;
                insert.setLong(1, record.time());
                insert.setInt(2, userId(record.uuid(), record.name()));
                insert.setInt(3, nameId(levelIds, upsertLevel, record.level()));
                insert.setInt(4, record.x());
                insert.setInt(5, record.y());
                insert.setInt(6, record.z());
                insert.setInt(7, record.action().code);
                if (insert == insertMessage) {
                    insert.setString(8, record.text());
                } else {
                    insert.setObject(8, record.type() == null ? null : nameId(materialIds, upsertMaterial, record.type()));
                }
                if (insert == insertAction) {
                    insert.setObject(9, record.other() == null ? null : nameId(materialIds, upsertMaterial, record.other()));
                    insert.setObject(10, record.item() == null ? null : record.item().getCount());
                    insert.setObject(11, record.item() == null ? null : nbtId(record.item()));
                    insert.setString(12, record.text());
                }
                insert.addBatch();
            }

            insertAction.executeBatch();
            insertPlayerEvent.executeBatch();
            insertMessage.executeBatch();
            writeConnection.commit();
            writeConnection.setAutoCommit(true);
        } catch (SQLException e) {
            DebugLogger.log("Failed to write batch:", e);
            // the rollback also removes names inserted in this batch, so their remembered ids are gone too
            playerIds.clear();
            actorIds.clear();
            levelIds.clear();
            materialIds.clear();
            try {
                insertAction.clearBatch();
                insertPlayerEvent.clearBatch();
                insertMessage.clearBatch();
                writeConnection.rollback();
                writeConnection.setAutoCommit(true);
            } catch (SQLException ignored) {}
        }
    }

    private static int userId(UUID uuid, String name) throws SQLException {
        if (uuid == null) return nameId(actorIds, upsertActor, name);

        User user = playerIds.get(uuid);
        if (user != null && user.name().equals(name)) return user.id();

        upsertPlayer.setString(1, uuid.toString());
        upsertPlayer.setString(2, name);
        int id = returnedId(upsertPlayer);
        playerIds.put(uuid, new User(id, name));
        return id;
    }

    private static int nameId(Map<String, Integer> ids, PreparedStatement upsert, String name) throws SQLException {
        Integer id = ids.get(name);
        if (id == null) {
            upsert.setString(1, name);
            id = returnedId(upsert);
            ids.put(name, id);
        }
        return id;
    }

    // a plain item has no components and stores no nbt row
    // equal components give equal SNBT (keys are sorted), so they share one row through the hash
    private static Integer nbtId(ItemStack item) throws SQLException {
        DataComponentPatch patch = item.getComponentsPatch();
        if (patch.isEmpty()) return null;

        String snbt;
        try {
            snbt = DataComponentPatch.CODEC.encodeStart(ops, patch).getOrThrow().toString();
        } catch (RuntimeException e) {
            // Caught per row so failing encode wouldn't toss the whole batch out
            DebugLogger.log("Item NBT encode failed, logging without NBT:", e);
            return null;
        }
        byte[] hash = sha256.digest(snbt.getBytes(StandardCharsets.UTF_8));

        selectNbt.setBytes(1, hash);
        try (ResultSet rs = selectNbt.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        }
        insertNbt.setBytes(1, hash);
        insertNbt.setString(2, snbt);
        return returnedId(insertNbt);
    }

    private static int returnedId(PreparedStatement statement) throws SQLException {
        try (ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // %s is an optional INDEXED BY clause
    private static final String SELECT = """
            SELECT a.time, u.uuid, u.name, a.x, a.y, a.z, a.action, t.name AS type, o.name AS other, a.amount, a.nbt, n.data, a.text
            FROM actions a%s
            JOIN users u ON u.id = a.user
            LEFT JOIN materials t ON t.id = a.type
            LEFT JOIN materials o ON o.id = a.other
            LEFT JOIN nbt n ON n.id = a.nbt
            WHERE\s""";

    // same columns in the same order as SELECT, so a lookup can join the tables with UNION ALL
    // aliased a so the lookup filters apply unchanged
    private static final String PLAYER_EVENT_SELECT = """
            SELECT a.time, u.uuid, u.name, a.x, a.y, a.z, a.action, t.name AS type, NULL AS other, NULL AS amount, NULL AS nbt, NULL AS data, NULL AS text
            FROM player_events a%s
            JOIN users u ON u.id = a.user
            LEFT JOIN materials t ON t.id = a.type
            WHERE\s""";

    // same as above for chat and command rows, which only have text
    private static final String MESSAGE_SELECT = """
            SELECT a.time, u.uuid, u.name, a.x, a.y, a.z, a.action, NULL AS type, NULL AS other, NULL AS amount, NULL AS nbt, NULL AS data, a.text
            FROM messages a%s
            JOIN users u ON u.id = a.user
            WHERE\s""";

    // what a lookup reads for an action, the table name its indexes start with, and whether its rows have a block or item
    private record Table(String select, String name, boolean hasType) {}
    private static final Table ACTIONS = new Table(SELECT, "actions", true);
    private static final Table PLAYER_EVENTS = new Table(PLAYER_EVENT_SELECT, "player_events", true);
    private static final Table MESSAGES = new Table(MESSAGE_SELECT, "messages", false);

    // a wider area at a busy spawn holds so many rows that walking back in time finds 1000 of them sooner
    private static final int SMALL_RADIUS = 25;

    // item rows get their stack rebuilt here, off the server thread, parsing each distinct nbt row once
    // a row with an action code this build doesn't know (written by a newer build or an import) throws, and the lookups catch it
    private static List<LogRecord> readRows(PreparedStatement statement, String dimension) throws SQLException {
        List<LogRecord> logs = new ArrayList<>();
        Map<Integer, DataComponentPatch> patches = new HashMap<>();

        try (ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                Action action = Action.byCode(rs.getInt("action"));
                String uuid = rs.getString("uuid");
                String type = rs.getString("type");

                ItemStack item = null;
                if (rs.getObject("amount") != null) {
                    int nbt = rs.getInt("nbt");
                    String data = rs.getString("data");
                    DataComponentPatch patch = data == null ? DataComponentPatch.EMPTY : patches.computeIfAbsent(nbt, id -> parsePatch(data));
                    item = new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(BuiltInRegistries.ITEM.get(ResourceLocation.parse(type))), rs.getInt("amount"), patch);
                }

                logs.add(new LogRecord(
                        rs.getLong("time"),
                        uuid == null ? null : UUID.fromString(uuid),
                        rs.getString("name"),
                        dimension,
                        rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                        action,
                        type,
                        rs.getString("other"),
                        item,
                        rs.getString("text")
                ));
            }
        }
        return logs;
    }

    private static DataComponentPatch parsePatch(String snbt) {
        try {
            return DataComponentPatch.CODEC.parse(ops, TagParser.parseTag(snbt)).getOrThrow();
        } catch (Exception e) {
            // the item still shows, just without its components
            DebugLogger.log("Item NBT parse failed, showing the plain item:", e);
            return DataComponentPatch.EMPTY;
        }
    }

    // a position to inspect; itemsOnly limits it to item-add / item-remove rows
    public record LookupPos(BlockPos pos, boolean itemsOnly) {}

    public static CompletableFuture<List<LogRecord>> getLogsAt(String dimension, List<LookupPos> positions) {
        return CompletableFuture.supplyAsync(() -> {
            // level inside each term so every term is a full actions_pos lookup (MULTI-INDEX OR)
            String where = positions.stream()
                    .map(lookup -> "(a.level = (SELECT id FROM levels WHERE name = ?) AND a.x = ? AND a.y = ? AND a.z = ?" + (lookup.itemsOnly() ? " AND a.action IN (" + Action.ITEM_ADD.code + ", " + Action.ITEM_REMOVE.code + "))" : ")"))
                    .collect(Collectors.joining(" OR "));

            try (Connection connection = DriverManager.getConnection(url);
                 PreparedStatement pstmt = connection.prepareStatement(SELECT.formatted("") + where + " ORDER BY a.time DESC")) {
                int i = 1;
                for (LookupPos lookup : positions) {
                    BlockPos pos = lookup.pos();
                    pstmt.setString(i++, dimension);
                    pstmt.setInt(i++, pos.getX());
                    pstmt.setInt(i++, pos.getY());
                    pstmt.setInt(i++, pos.getZ());
                }
                return readRows(pstmt, dimension);
            } catch (SQLException | RuntimeException e) {
                DebugLogger.log("Query Failed:", e);
                return List.of();
            }
        });
    }

    // names for user. suggestions, players and non-player actors whose name starts with what was typed, case ignored
    public static CompletableFuture<List<String>> getUserNames(String typed) {
        return CompletableFuture.supplyAsync(() -> {
            List<String> names = new ArrayList<>();
            String lower = typed.toLowerCase();

            try (Connection connection = DriverManager.getConnection(url);
                 PreparedStatement stmt = connection.prepareStatement("SELECT DISTINCT name FROM users");
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString(1);
                    if (name.toLowerCase().startsWith(lower)) names.add(name);
                }
            } catch (SQLException e) {
                DebugLogger.log("User name lookup failed:", e);
            }
            return names;
        });
    }

    public static void shutdown() {
        running = false;
        writeExecutor.shutdown();
        try {
            // processQueue keeps going until the queue is empty so the writer drains it itself
            if (!writeExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                DebugLogger.log("Writer still busy after 10s, dropping " + logQueue.size() + " queued rows");
                logQueue.clear();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        try {
            if (writeConnection != null) writeConnection.close();
        } catch (SQLException e) {
            DebugLogger.log("Failed to close database:", e);
        }
    }

    // the rows found, or the typed users, blocks and items nothing was ever logged under, which stop the lookup
    public record Lookup(List<LogRecord> rows, List<String> unknown) {}

    // since and until are epoch millis with 0 for no limit, radius 0 is the player's own block, skip leaves out the newest rows
    public static CompletableFuture<Lookup> advancedLookup(String dimension, BlockPos pos, List<String> users, List<String> xusers, Integer radius, long since, long until, List<Action> actions, List<String> includes, List<String> excludes, long skip) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = DriverManager.getConnection(url)) {
                List<String> unknown = new ArrayList<>();
                List<Integer> userIds = ids(connection, "users", "name COLLATE NOCASE", users, unknown);
                List<Integer> xuserIds = ids(connection, "users", "name COLLATE NOCASE", xusers, unknown);
                List<Integer> includeIds = ids(connection, "materials", "name", materialNames(includes), unknown);
                List<Integer> excludeIds = ids(connection, "materials", "name", materialNames(excludes), unknown);
                if (!unknown.isEmpty()) return new Lookup(List.of(), unknown);

                // joins, leaves, advancements and chat are only searched when asked for with action.
                Map<Table, List<Integer>> tables = new LinkedHashMap<>();
                if (actions.isEmpty()) tables.put(ACTIONS, List.of());
                for (Action action : actions) {
                    tables.computeIfAbsent(action.isPlayerEvent() ? PLAYER_EVENTS : action.isMessage() ? MESSAGES : ACTIONS, table -> new ArrayList<>()).add(action.code);
                }

                List<String> parts = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                for (Map.Entry<Table, List<Integer>> entry : tables.entrySet()) {
                    Table table = entry.getKey();
                    // chat has no block or item, so an include never matches it and an exclude never removes it
                    if (!table.hasType() && !includeIds.isEmpty()) continue;

                    // Hierarchical ordering of which index to lookup
                    boolean byPos = table == ACTIONS && radius != null && radius <= SMALL_RADIUS;
                    boolean byAction = table == ACTIONS && userIds.isEmpty() && !byPos && !actions.isEmpty();
                    String index = !userIds.isEmpty() ? "_user" : byPos ? "_pos" : byAction ? "_action" : "_time";

                    // a part per action goes straight to the rows of each one, a repeated action would show its rows twice
                    List<List<Integer>> split = byAction ? entry.getValue().stream().distinct().map(List::of).toList() : List.of(entry.getValue());
                    for (List<Integer> codes : split) {
                        StringBuilder sql = new StringBuilder(table.select().formatted(" INDEXED BY " + table.name() + index));
                        sql.append("a.level = (SELECT id FROM levels WHERE name = ?)");
                        args.add(dimension);
                        if (since > 0) {
                            sql.append(" AND a.time >= ?");
                            args.add(since);
                        }
                        if (until > 0) {
                            sql.append(" AND a.time <= ?");
                            args.add(until);
                        }
                        if (radius != null) {
                            sql.append(" AND a.x >= ? AND a.x <= ? AND a.y >= ? AND a.y <= ? AND a.z >= ? AND a.z <= ?");
                            args.addAll(List.of(
                                    pos.getX() - radius, pos.getX() + radius,
                                    pos.getY() - radius, pos.getY() + radius,
                                    pos.getZ() - radius, pos.getZ() + radius
                            ));
                        }
                        in(sql, "a.user", userIds, args);
                        in(sql, "a.user NOT", xuserIds, args);
                        in(sql, "a.action", codes, args);
                        if (table.hasType()) {
                            in(sql, "a.type", includeIds, args);
                            if (!excludeIds.isEmpty()) {
                                // join and leave rows have no type and stay in the results
                                sql.append(" AND (a.type IS NULL OR a.type NOT IN (").append(placeholders(excludeIds.size())).append("))");
                                args.addAll(excludeIds);
                            }
                        }
                        parts.add(sql.toString());
                    }
                }
                if (parts.isEmpty()) return new Lookup(List.of(), List.of());

                try (PreparedStatement stmt = connection.prepareStatement(String.join(" UNION ALL ", parts) + " ORDER BY 1 DESC LIMIT 1000 OFFSET ?")) {
                    args.add(skip);
                    for (int i = 0; i < args.size(); i++) {
                        stmt.setObject(i + 1, args.get(i));
                    }
                    return new Lookup(readRows(stmt, dimension), List.of());
                }
            } catch (SQLException | RuntimeException e) {
                DebugLogger.log("Advanced Lookup Failed:", e);
                return new Lookup(List.of(), List.of());
            }
        });
    }

    // ids of the typed names, a name that matches nothing goes to unknown
    private static List<Integer> ids(Connection connection, String table, String column, List<String> names, List<String> unknown) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        if (names.isEmpty()) return ids;

        Set<String> found = new HashSet<>();
        try (PreparedStatement stmt = connection.prepareStatement("SELECT id, name FROM " + table + " WHERE " + column + " IN (" + placeholders(names.size()) + ")")) {
            for (int i = 0; i < names.size(); i++) {
                stmt.setString(i + 1, names.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                    found.add(rs.getString(2).toLowerCase(Locale.ROOT));
                }
            }
        }
        for (String name : names) {
            if (!found.contains(name.toLowerCase(Locale.ROOT))) unknown.add(name);
        }
        return ids;
    }

    // ids are stored lowercase, typed ones without a namespace mean minecraft
    private static List<String> materialNames(List<String> typed) {
        return typed.stream().map(id -> id.toLowerCase(Locale.ROOT)).map(id -> id.contains(":") ? id : "minecraft:" + id).toList();
    }

    private static void in(StringBuilder sql, String column, List<Integer> values, List<Object> args) {
        if (values.isEmpty()) return;
        sql.append(" AND ").append(column).append(" IN (").append(placeholders(values.size())).append(")");
        args.addAll(values);
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }
}
