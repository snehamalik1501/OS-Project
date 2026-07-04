package com.example.ransomwaredetector;

public class ProcessProfile {
    public int pid;
    public String processName;
    public int writeCount;
    public int renameCount;
    public int sensitiveAccess;
    public float trustScore; 
    public long firstSeenTime;
    public long lastEventTime;
    public int totalEvents;
    public String lastFilePath;
    public String riskLevel; 
    public String responseAction = "MONITOR";

    public ProcessProfile(int pid, String processName) {
        this.pid = pid;
        this.processName = processName;
        this.firstSeenTime = System.currentTimeMillis();
        this.lastEventTime = firstSeenTime;
        this.riskLevel = "SAFE";
    }

    public void updateScore() {
        this.totalEvents++;
        this.lastEventTime = System.currentTimeMillis();
        this.trustScore = (writeCount * 10) + (renameCount * 20) + (sensitiveAccess * 15);

        if (trustScore < 50) riskLevel = "SAFE";
        else if (trustScore < 100) riskLevel = "SUSPICIOUS";
        else if (trustScore < 200) riskLevel = "DANGEROUS";
        else riskLevel = "CRITICAL";
    }
}
