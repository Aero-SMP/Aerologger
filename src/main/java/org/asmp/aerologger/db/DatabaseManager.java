package org.asmp.aerologger.db;

import net.minecraft.core.BlockPos;
import org.asmp.aerologger.util.DebugLogger;

import java.io.File;
import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;

public class DatabaseManager {
    private static Connection writeConnection;
    private static Connection readConnection;

    private static final BlockingQueue<LogRecord> logQueue = new LinkedBlockingQueue<>();
    private static final ExecutorService writeExecutor = Executors.newSingleThreadExecutor();
    private static volatile boolean running = true;

    public static void init(File serverDir) {
        try {
            Path dbPath = serverDir.toPath().resolve("database.db");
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
        if (writeConnection != null) logQueue.offer(record);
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
        String sql = "INSERT INTO block_logs(timestamp, player_uuid, player_name, action, dimension, x, y, z, block_id, block_data) VALUES(?,?,?,?,?,?,?,?,?,?)";

        try (PreparedStatement pstmt = writeConnection.prepareStatement(sql)) {
            writeConnection.setAutoCommit(false);

            for (LogRecord record : batch) {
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

    public static CompletableFuture<List<LogRecord>> getLogsAt(String dimension, int x, int y, int z) {
        return CompletableFuture.supplyAsync(() -> {
            List<LogRecord> logs = new ArrayList<>();
            if (readConnection == null) return logs;

            String sql = "SELECT timestamp, player_uuid, player_name, action, block_id, block_data FROM block_logs WHERE dimension = ? AND x = ? AND y = ? AND z = ? ORDER BY timestamp DESC LIMIT 15";

            try (PreparedStatement pstmt = readConnection.prepareStatement(sql)) {
                pstmt.setString(1, dimension);
                pstmt.setInt(2, x);
                pstmt.setInt(3, y);
                pstmt.setInt(4, z);

                ResultSet rs = pstmt.executeQuery();
                while (rs.next()) {
                    logs.add(new LogRecord(
                            rs.getLong("timestamp"),
                            rs.getString("player_uuid"),
                            rs.getString("player_name"),
                            rs.getString("action"),
                            dimension,
                            x, y, z,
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
        try {
            List<LogRecord> remaining = new ArrayList<>();
            logQueue.drainTo(remaining);
            if (!remaining.isEmpty()) writeBatchToDatabase(remaining);

            writeExecutor.shutdown();
            if (writeConnection != null && !writeConnection.isClosed()) writeConnection.close();
            if (readConnection != null && !readConnection.isClosed()) readConnection.close();
        } catch (Exception ignored) {}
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