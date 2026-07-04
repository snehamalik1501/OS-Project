package com.example.ransomwaredetector;

public class FileOperation {
    public static final int TYPE_WRITE = 1;
    public static final int TYPE_RENAME = 2;
    public static final int TYPE_ACCESS = 3;

    private int type;
    private String path;
    private String fileName;
    private long timestamp;

    public String oldFileName;  // for rename events only
    public String newFileName;  // same as path's filename for rename events

    public FileOperation(int type, String path, long timestamp) {
        this.type = type;
        this.path = path;
        this.timestamp = timestamp;
        // Extract just the filename from path
        if (path != null && path.contains("/")) {
            this.fileName = path.substring(path.lastIndexOf("/") + 1);
        } else {
            this.fileName = path;
        }
    }

    public int getType() { return type; }
    public String getPath() { return path; }
    public String getFileName() { return fileName; }
    public long getTimestamp() { return timestamp; }

    public static String getExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return (dot >= 0) ? filename.substring(dot + 1).toLowerCase() : "";
    }

    public boolean isExtensionChanged() {
        if (type != TYPE_RENAME || oldFileName == null || newFileName == null) return false;
        return !getExtension(oldFileName).equals(getExtension(newFileName));
    }
}
