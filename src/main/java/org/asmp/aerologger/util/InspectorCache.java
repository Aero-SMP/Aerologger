package org.asmp.aerologger.util;

import org.asmp.aerologger.db.LogRecord;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InspectorCache {
    private static final Set<UUID> inspectingPlayers = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<LogRecord>> inspectionLogs = new ConcurrentHashMap<>();

    public static boolean toggle(UUID uuid) {
        if (inspectingPlayers.contains(uuid)) {
            inspectingPlayers.remove(uuid);
            inspectionLogs.remove(uuid);
            return false;
        } else {
            inspectingPlayers.add(uuid);
            return true;
        }
    }

    public static boolean isInspecting(UUID uuid) {
        return inspectingPlayers.contains(uuid);
    }

    public static void setLogs(UUID uuid, List<LogRecord> logs) {
        inspectionLogs.put(uuid, logs);
    }

    public static LogRecord getLog(UUID uuid, int index) {
        List<LogRecord> logs = inspectionLogs.get(uuid);
        if (logs != null && index >= 0 && index < logs.size()) {
            return logs.get(index);
        }
        return null;
    }

    public static List<LogRecord> getLogs(UUID uuid) {
        return inspectionLogs.get(uuid);
    }
}