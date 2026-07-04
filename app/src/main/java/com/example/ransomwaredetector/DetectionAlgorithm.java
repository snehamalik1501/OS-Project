package com.example.ransomwaredetector;

import android.os.Environment;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class DetectionAlgorithm {
    private static final String TAG = "DetectionAlgorithm";

    // Threshold Constants - PROJECT SPECIFIC (DO NOT CHANGE)
    public static final int W_THRESHOLD = 5;
    public static final int R_THRESHOLD = 3;
    public static final float RATE_THRESHOLD = 5.0f;
    public static final float SENSITIVE_RATIO_THRESHOLD = 0.7f;
    public static final int SCORE_MEDIUM = 100;
    public static final int SCORE_HIGH = 200;
    public static final int SCORE_CRITICAL = 300;

    private int writeCount = 0;
    private int renameCount = 0;
    private int totalOperations = 0;
    private int sensitiveOperations = 0;
    private int extensionChangeCount = 0;
    private int honeyfileAccessCount = 0;
    private boolean honeyfileTriggered = false;
    private long firstOperationTime = -1;
    
    private double mean = 0;
    private double stdDev = 1;
    private final double lambda = 0.3;
    
    private boolean isScreenOn = true;
    private long lastInteractionTime = System.currentTimeMillis();
    
    private final Set<String> SENSITIVE_KEYWORDS = new HashSet<String>() {{
        add("DCIM"); add("Documents"); add("Downloads"); add("Pictures");
        add("Music"); add("WhatsApp"); add("Camera");
    }};
    
    private final Set<String> HONEY_FILES = new HashSet<String>() {{
        add(Environment.getExternalStorageDirectory() + "/Documents/important_passwords.txt");
        add(Environment.getExternalStorageDirectory() + "/Downloads/bank_details.pdf");
        add(Environment.getExternalStorageDirectory() + "/DCIM/private_photos_backup.txt");
    }};

    private final ConcurrentHashMap<Integer, ProcessProfile> processTable = new ConcurrentHashMap<>();
    private final List<String> recentlyWrittenFiles = new ArrayList<>();

    public void setScreenOn(boolean screenOn) { this.isScreenOn = screenOn; }
    public boolean isScreenOnPublic() { return isScreenOn; }
    public void setLastInteractionTime(long time) { this.lastInteractionTime = time; }
    
    public double getThreshold() { return mean + lambda * stdDev; }
    public double getMean() { return mean; }
    public double getStdDev() { return stdDev; }
    public int getHoneyfileAccessCount() { return honeyfileAccessCount; }
    public boolean isHoneyfileTriggered() { return honeyfileTriggered; }
    public boolean isUserInactive() {
        return (System.currentTimeMillis() - lastInteractionTime) > 30000;
    }

    public boolean isHoneyfile(String path) {
        if (path == null) return false;
        String normalizedPath = path.replace("//", "/");
        for (String h : HONEY_FILES) {
            if (normalizedPath.equals(h)) return true;
            String alias = h.replace("/sdcard/", "/storage/emulated/0/");
            if (normalizedPath.equals(alias)) return true;
            String alias2 = h.replace("/storage/emulated/0/", "/sdcard/");
            if (normalizedPath.equals(alias2)) return true;
        }
        return false;
    }

    public boolean isRansomNote(String filename) {
        if (filename == null) return false;
        String upper = filename.toUpperCase();
        String[] notes = {"README_DECRYPT", "HOW_TO_UNLOCK", "YOUR_FILES_ARE_ENCRYPTED", "DECRYPT_INSTRUCTIONS", "RECOVERY_INFO", "READ_ME_NOW", "HOW_TO_RECOVER", "RANSOM_NOTE"};
        for (String note : notes) {
            if (upper.contains(note)) return true;
        }
        return false;
    }

    public boolean isSensitiveDirectory(String path) {
        if (path == null) return false;
        for (String keyword : SENSITIVE_KEYWORDS) {
            if (path.contains(keyword)) return true;
        }
        return false;
    }

    public float getSensitiveRatio() {
        if (totalOperations == 0) return 0;
        return (float) sensitiveOperations / totalOperations;
    }

    public boolean isTargetedRansomware() {
        return getSensitiveRatio() > SENSITIVE_RATIO_THRESHOLD && totalOperations > 5;
    }

    public double getOperationRate() {
        if (firstOperationTime < 0) return 0;
        double elapsed = (System.currentTimeMillis() - firstOperationTime) / 1000.0;
        if (elapsed < 0.1) return 0;
        return (writeCount + renameCount) / elapsed;
    }

    public boolean isFastRansomware() {
        return getOperationRate() > RATE_THRESHOLD && (writeCount + renameCount) > 5;
    }

    public boolean isUnusualTime() {
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        return (hour >= 0 && hour < 5);
    }

    public int getContextBonus() {
        int bonus = 0;
        if (!isScreenOn) bonus += 20;
        if (isUserInactive()) bonus += 15;
        if (isUnusualTime()) bonus += 10;
        return bonus;
    }

    public void updateCounts(FileOperation op, int pid) {
        totalOperations++;
        if (firstOperationTime < 0) firstOperationTime = System.currentTimeMillis();

        if (op.getType() == FileOperation.TYPE_WRITE) {
            writeCount++;
            recentlyWrittenFiles.add(op.getPath());
            if (recentlyWrittenFiles.size() > 20) recentlyWrittenFiles.remove(0);
        } else if (op.getType() == FileOperation.TYPE_RENAME) {
            renameCount++;
        }
        
        if (isSensitiveDirectory(op.getPath())) {
            sensitiveOperations++;
        }

        ProcessProfile profile = processTable.get(pid);
        if (profile == null) {
            profile = new ProcessProfile(pid, "Process_" + pid);
            processTable.put(pid, profile);
        }
        if (op.getType() == FileOperation.TYPE_WRITE) profile.writeCount++;
        else if (op.getType() == FileOperation.TYPE_RENAME) profile.renameCount++;
        if (isSensitiveDirectory(op.getPath())) profile.sensitiveAccess++;
        profile.lastFilePath = op.getPath();
        profile.updateScore();
        
        if (isHoneyfile(op.getPath())) {
            honeyfileTriggered = true;
            honeyfileAccessCount++;
        }
    }

    public int computeScore(FileOperation op) {
        int score = 0;
        score += writeCount * 10;
        score += renameCount * 20;
        score += extensionChangeCount * 25;
        score += (int)(getSensitiveRatio() * 30);
        if (isTargetedRansomware()) score += 30;
        score += getContextBonus();
        if (honeyfileTriggered) score += 100;
        return score;
    }

    public DetectionEvent evaluateScore(FileOperation op) {
        int score = computeScore(op);
        String classification = classifyThreat(op);
        updateStats(score);
        return new DetectionEvent(score, classification, op);
    }

    public String classifyThreat(FileOperation op) {
        if (honeyfileTriggered) return "⚠ Confirmed (Honeyfile)";
        if (op != null && isRansomNote(op.getFileName())) return "Confirmed - Ransom Note";
        if (isFastRansomware()) return "⚡ Fast/Aggressive Ransomware";
        if (writeCount >= W_THRESHOLD && renameCount >= R_THRESHOLD) return "🔐 Encryption Ransomware";
        if (isTargetedRansomware()) return "🎯 Targeted Ransomware";
        if (writeCount > 0 || renameCount > 0) return "⚠ General Suspicious Activity";
        return "";
    }

    public void updateStats(double newScore) {
        double oldMean = mean;
        mean = mean + (newScore - mean) / 10.0;
        stdDev = Math.sqrt(((stdDev * stdDev * 9) + (newScore - oldMean) * (newScore - mean)) / 10.0);
        if (stdDev < 1) stdDev = 1;
    }

    public void reset() {
        writeCount = 0; renameCount = 0; totalOperations = 0;
        sensitiveOperations = 0; extensionChangeCount = 0;
        honeyfileAccessCount = 0; honeyfileTriggered = false;
        firstOperationTime = -1; mean = 0; stdDev = 1;
        processTable.clear();
        recentlyWrittenFiles.clear();
    }

    public void createHoneyfiles() {
        for (String path : HONEY_FILES) {
            try {
                File f = new File(path);
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                if (!f.exists()) {
                    if (f.createNewFile()) {
                        FileWriter fw = new FileWriter(f);
                        fw.write("This is a honeypot file — do not modify. SSN: 000-00-0000");
                        fw.close();
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to create honeyfile: " + path + " - " + e.getMessage());
            }
        }
    }

    public List<ProcessProfile> getSortedProcesses() {
        List<ProcessProfile> list = new ArrayList<>(processTable.values());
        list.sort((a, b) -> Float.compare(b.trustScore, a.trustScore));
        return list;
    }

    public int getWriteCount() { return writeCount; }
    public int getRenameCount() { return renameCount; }
    public int getTotalOperations() { return totalOperations; }
    public int getExtensionChangeCount() { return extensionChangeCount; }
    public double getOperationRatePublic() { return getOperationRate(); }
    public ConcurrentHashMap<Integer, ProcessProfile> getProcessTable() { return processTable; }
    public List<String> getRecentlyWrittenFiles() { return recentlyWrittenFiles; }
}
