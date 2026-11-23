package org.asmp.aerologger.util;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.LocalDateTime;

public class DebugLogger {
    private static PrintWriter writer;

    static {
        try {
            File logsDir = new File("logs");
            if (!logsDir.exists()) logsDir.mkdirs();
            File logFile = new File(logsDir, "aerologger-debug.log");
            writer = new PrintWriter(new FileWriter(logFile, true), true);
            log("=== AeroLogger Debug Session Started ===");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static synchronized void log(String message) {
        String entry = "[" + LocalDateTime.now() + "] " + message;
        System.out.println(entry);
        if (writer != null) {
            writer.println(entry);
        }
    }

    public static synchronized void log(String message, Throwable t) {
        log(message);
        if (t != null && writer != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            writer.println(sw);
        }
    }
}