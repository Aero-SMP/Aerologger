package org.asmp.aerologger.util;

import org.asmp.aerologger.db.LogRecord;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class InspectorCache {
    private static final Set<UUID> inspectingPlayers = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Result> inspectionLogs = new ConcurrentHashMap<>();

    // pagemin is how many pages the lookup skipped, 0 when it started at the newest row
    public record Result(List<LogRecord> logs, int pagemin) {}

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

    public static void clear(UUID uuid) {
        inspectingPlayers.remove(uuid);
        inspectionLogs.remove(uuid);
    }

    public static boolean isInspecting(UUID uuid) {
        return inspectingPlayers.contains(uuid);
    }

    public static void setResult(UUID uuid, Result result) {
        inspectionLogs.put(uuid, result);
    }

    public static LogRecord getLog(UUID uuid, int index) {
        Result result = inspectionLogs.get(uuid);
        if (result != null && index >= 0 && index < result.logs().size()) {
            return result.logs().get(index);
        }
        return null;
    }

    public static Result getResult(UUID uuid) {
        return inspectionLogs.get(uuid);
    }
}