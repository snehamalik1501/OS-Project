package com.example.ransomwaredetector;

import java.util.ArrayList;
import java.util.List;

public class EventLogger {
    public static class LogEntry {
        public String path;
        public String fileName;
        public int type;
        public long timestamp;
        public long responseTime;
        public String threatType;
        public String typeString;
        public String description;
        
        public boolean hasExtensionChange;
        public String oldExt;
        public String newExt;

        public LogEntry(String path, int type, long timestamp, long responseTime, String threatType) {
            this.path = path;
            this.type = type;
            this.timestamp = timestamp;
            this.responseTime = responseTime;
            this.threatType = threatType != null ? threatType : "Suspicious Activity";
            
            if (path != null && path.contains("/")) {
                this.fileName = path.substring(path.lastIndexOf("/") + 1);
            } else {
                this.fileName = path;
            }
            
            switch (type) {
                case FileOperation.TYPE_WRITE: this.typeString = "WRITE"; break;
                case FileOperation.TYPE_RENAME: this.typeString = "RENAME"; break;
                case FileOperation.TYPE_ACCESS: this.typeString = "ACCESS"; break;
                default: this.typeString = "UNKNOWN";
            }
            this.description = this.typeString + " on " + this.fileName;
        }
    }

    private static final List<LogEntry> entries = new ArrayList<>();
    private static double lastKnownRate = 0.0;

    public static synchronized void log(String path, int type, long responseTime, String threatType) {
        LogEntry entry = new LogEntry(path, type, System.currentTimeMillis(), responseTime, threatType);
        entries.add(0, entry); // newest first
        if (entries.size() > 200) {
            entries.remove(entries.size() - 1); // cap at 200
        }
        android.util.Log.d("EventLogger", "Logged: " + entry.typeString + " | " + entry.fileName + " | " + threatType + " | " + responseTime + "ms");
    }

    public static synchronized void logWithExt(String path, int type, long responseTime, String threatType, String oldExt, String newExt) {
        LogEntry entry = new LogEntry(path, type, System.currentTimeMillis(), responseTime, threatType);
        entry.hasExtensionChange = true;
        entry.oldExt = oldExt;
        entry.newExt = newExt;
        entry.description = entry.typeString + " (EXT CHANGE) on " + entry.fileName + " (." + oldExt + " -> ." + newExt + ")";
        entries.add(0, entry);
        if (entries.size() > 200) entries.remove(entries.size() - 1);
    }

    public static synchronized int getTotalDetections() {
        return entries.size();
    }

    public static synchronized List<LogEntry> getEntries() {
        // Return a copy to avoid ConcurrentModificationException
        return new ArrayList<>(entries);
    }

    public static synchronized void clear() {
        entries.clear();
    }

    public static synchronized void setLastKnownRate(double rate) { lastKnownRate = rate; }
    public static synchronized double getLastKnownRate() { return lastKnownRate; }
}
