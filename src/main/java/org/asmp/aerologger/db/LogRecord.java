package org.asmp.aerologger.db;

public record LogRecord(
        long timestamp,
        String playerUuid,
        String playerName,
        String action,
        String dimension,
        int x, int y, int z,
        String blockId,
        String blockData
) {}