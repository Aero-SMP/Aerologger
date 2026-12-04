package org.asmp.aerologger.db;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.asmp.aerologger.util.DebugLogger;

import java.io.File;
import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class DatabaseManager {
    private static Connection writeConnection;
    private static Connection readConnection;

    private static final BlockingQueue<Supplier<LogRecord>> logQueue = new LinkedBlockingQueue<>();
    private static final ExecutorService writeExecutor = Executors.newSingleThreadExecutor();
    private static volatile boolean running = true;

    public static void init(File serverDir) {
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

            String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();

            writeConnection = DriverManager.getConnection(url);
            readConnection = DriverManager.getConnection(url);

            try (Statement stmt = writeConnection.createStatement()) {
                stmt.execute("PRAGMA journal_mode = WAL;");
                stmt.execute("PRAGMA synchronous = NORMAL;");

                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS block_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        timestamp INTEGER,
                        player_uuid TEXT,
                        player_name TEXT,
                        action TEXT,
                        dimension TEXT,
                        x INTEGER, y INTEGER, z INTEGER,
                        block_id TEXT
                    );
                """);

                try {
                    stmt.execute("ALTER TABLE block_logs ADD COLUMN block_data TEXT;");
                    DebugLogger.log("Successfully migrated database: added block_data column.");
                } catch (SQLException ignored) {}

                stmt.execute("CREATE INDEX IF NOT EXISTS idx_block_coords ON block_logs(dimension, x, y, z);");
            }

            writeExecutor.submit(DatabaseManager::processQueue);
            DebugLogger.log("Database initialized successfully.");
        } catch (Exception e) {
            DebugLogger.log("EXCEPTION during database initialization:", e);
        }
    }

    public static void queueLog(LogRecord record) {
        if (writeConnection != null) logQueue.offer(() -> record);
    }

    // writer thread appends the item's snbt to block_data later, so pass a copy (stack.copy()) nothing else touches
    public static void queueItemLog(Player player, BlockPos pos, String holderId, ItemStack copy, String action, long time) {
        LogRecord record = new LogRecord(
                time,
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                action,
                player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ(),
                BuiltInRegistries.ITEM.getKey(copy.getItem()).toString(),
                holderId
        );
        HolderLookup.Provider registries = player.registryAccess();
        if (writeConnection != null) logQueue.offer(() -> withItemNbt(record, copy, registries));
    }

    private static LogRecord withItemNbt(LogRecord record, ItemStack item, HolderLookup.Provider registries) {
        String nbt;
        try {
            nbt = item.save(registries).toString();
        } catch (RuntimeException e) {
            // Caught per row so failing encode wouldn't toss the whole batch out
            DebugLogger.log("Item NBT encode failed, logging without NBT:", e);
            return record;
        }
        return new LogRecord(
                record.timestamp(),
                record.playerUuid(),
                record.playerName(),
                record.action(),
                record.dimension(),
                record.x(), record.y(), record.z(),
                record.blockId(),
                record.blockData() + " | ITEM_NBT: " + nbt
        );
    }

    private static void processQueue() {
        while (running || !logQueue.isEmpty()) {
            try {
                List<Supplier<LogRecord>> batch = new ArrayList<>();
                Supplier<LogRecord> first = logQueue.poll(1000, TimeUnit.MILLISECONDS);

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

    private static void writeBatchToDatabase(List<Supplier<LogRecord>> batch) {
        String sql = "INSERT INTO block_logs(timestamp, player_uuid, player_name, action, dimension, x, y, z, block_id, block_data) VALUES(?,?,?,?,?,?,?,?,?,?)";

        try (PreparedStatement pstmt = writeConnection.prepareStatement(sql)) {
            writeConnection.setAutoCommit(false);

            for (Supplier<LogRecord> row : batch) {
                LogRecord record = row.get();
                pstmt.setLong(1, record.timestamp());
                pstmt.setString(2, record.playerUuid());
                pstmt.setString(3, record.playerName());
                pstmt.setString(4, record.action());
                pstmt.setString(5, record.dimension());
                pstmt.setInt(6, record.x());
                pstmt.setInt(7, record.y());
                pstmt.setInt(8, record.z());
                pstmt.setString(9, record.blockId());
                pstmt.setString(10, record.blockData());
                pstmt.addBatch();
            }

            pstmt.executeBatch();
            writeConnection.commit();
            writeConnection.setAutoCommit(true);
        } catch (SQLException e) {
            DebugLogger.log("Failed to write batch:", e);
            try {
                writeConnection.rollback();
                writeConnection.setAutoCommit(true);
            } catch (SQLException ignored) {}
        }
    }

    // a position to inspect; itemsOnly limits it to item-add / item-remove rows
    public record LookupPos(BlockPos pos, boolean itemsOnly) {}

    public static CompletableFuture<List<LogRecord>> getLogsAt(String dimension, List<LookupPos> positions) {
        return CompletableFuture.supplyAsync(() -> {
            List<LogRecord> logs = new ArrayList<>();
            if (readConnection == null) return logs;

            // dimension inside each term so every term is a full idx_block_coords lookup (MULTI-INDEX OR)
            String where = positions.stream()
                    .map(lookup -> lookup.itemsOnly() ? "(dimension = ? AND x = ? AND y = ? AND z = ? AND action IN ('item-add', 'item-remove'))" : "(dimension = ? AND x = ? AND y = ? AND z = ?)")
                    .collect(Collectors.joining(" OR "));
            String sql = "SELECT timestamp, player_uuid, player_name, action, x, y, z, block_id, block_data FROM block_logs WHERE " + where + " ORDER BY timestamp DESC LIMIT 15";

            try (PreparedStatement pstmt = readConnection.prepareStatement(sql)) {
                int i = 1;
                for (LookupPos lookup : positions) {
                    BlockPos pos = lookup.pos();
                    pstmt.setString(i++, dimension);
                    pstmt.setInt(i++, pos.getX());
                    pstmt.setInt(i++, pos.getY());
                    pstmt.setInt(i++, pos.getZ());
                }

                ResultSet rs = pstmt.executeQuery();
                while (rs.next()) {
                    logs.add(new LogRecord(
                            rs.getLong("timestamp"),
                            rs.getString("player_uuid"),
                            rs.getString("player_name"),
                            rs.getString("action"),
                            dimension,
                            rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                            rs.getString("block_id"),
                            rs.getString("block_data")
                    ));
                }
            } catch (SQLException e) {
                DebugLogger.log("Query Failed:", e);
            }
            return logs;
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
            if (readConnection != null) readConnection.close();
        } catch (SQLException e) {
            DebugLogger.log("Failed to close database:", e);
        }
    }

    public static CompletableFuture<List<LogRecord>> advancedLookup(String dimension, BlockPos pos, String user, Integer radius, String timeMin, String timeMax, String action, List<String> includes, List<String> excludes) {
        return CompletableFuture.supplyAsync(() -> {
            List<LogRecord> results = new ArrayList<>();
            if (readConnection == null) return results;

            long minLimit = 0;
            long maxLimit = 0;
            long now = System.currentTimeMillis();

            if (timeMin != null) {
                minLimit = now - parseTimeOffset(timeMin);
            }
            if (timeMax != null) {
                maxLimit = now - parseTimeOffset(timeMax);
            }

            StringBuilder sql = new StringBuilder("SELECT * FROM block_logs WHERE dimension = ?");
            List<Object> args = new ArrayList<>();
            args.add(dimension);

            if (minLimit > 0) {
                sql.append(" AND timestamp >= ?");
                args.add(minLimit);
            }
            if (maxLimit > 0) {
                sql.append(" AND timestamp <= ?");
                args.add(maxLimit);
            }
            if (radius != null && radius > 0) {
                sql.append(" AND x >= ? AND x <= ? AND y >= ? AND y <= ? AND z >= ? AND z <= ?");
                args.addAll(java.util.Arrays.asList(
                        pos.getX() - radius, pos.getX() + radius,
                        pos.getY() - radius, pos.getY() + radius,
                        pos.getZ() - radius, pos.getZ() + radius
                ));
            }
            if (user != null && !user.isEmpty()) {
                sql.append(" AND LOWER(player_name) = ?");
                args.add(user.toLowerCase());
            }
            if (action != null && !action.isEmpty()) {
                sql.append(" AND LOWER(action) = ?");
                args.add(action.toLowerCase());
            }
            if (includes != null && !includes.isEmpty()) {
                sql.append(" AND LOWER(block_id) IN (").append(String.join(",", Collections.nCopies(includes.size(), "?"))).append(")");
                for (String include : includes) {
                    args.add(include.contains(":") ? include.toLowerCase() : "minecraft:" + include.toLowerCase());
                }
            }
            if (excludes != null && !excludes.isEmpty()) {
                sql.append(" AND LOWER(block_id) NOT IN (").append(String.join(",", Collections.nCopies(excludes.size(), "?"))).append(")");
                for (String exclude : excludes) {
                    args.add(exclude.contains(":") ? exclude.toLowerCase() : "minecraft:" + exclude.toLowerCase());
                }
            }

            sql.append(" ORDER BY timestamp DESC LIMIT 200");

            try (PreparedStatement stmt = readConnection.prepareStatement(sql.toString())) {
                for (int i = 0; i < args.size(); i++) {
                    stmt.setObject(i + 1, args.get(i));
                }

                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        results.add(new LogRecord(
                                rs.getLong("timestamp"),
                                rs.getString("player_uuid"),
                                rs.getString("player_name"),
                                rs.getString("action"),
                                rs.getString("dimension"),
                                rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                                rs.getString("block_id"),
                                rs.getString("block_data")
                        ));
                    }
                }
            } catch (SQLException e) {
                DebugLogger.log("Advanced Lookup Failed:", e);
            }

            return results;
        });
    }

    private static long parseTimeOffset(String t) {
        long multiplier = 1000L;
        if (t.endsWith("yr")) multiplier = 31536000000L;
        else if (t.endsWith("mo")) multiplier = 2592000000L;
        else if (t.endsWith("w")) multiplier = 604800000L;
        else if (t.endsWith("d")) multiplier = 86400000L;
        else if (t.endsWith("h")) multiplier = 3600000L;
        else if (t.endsWith("m")) multiplier = 60000L;

        try {
            long amount = Long.parseLong(t.replaceAll("[^0-9]", ""));
            return amount * multiplier;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}