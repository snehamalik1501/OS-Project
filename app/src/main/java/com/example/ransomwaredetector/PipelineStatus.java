package com.example.ransomwaredetector;

public class PipelineStatus {
    public enum ThreadState { IDLE, RUNNING, PROCESSING, BLOCKED, THREAT_FOUND, RESPONDING, ROLLING_BACK }
    
    public volatile ThreadState monitorState = ThreadState.IDLE;
    public volatile ThreadState analysisState = ThreadState.IDLE;
    public volatile ThreadState detectionState = ThreadState.IDLE;
    public volatile ThreadState responseState = ThreadState.IDLE;
    
    public volatile int eventQueueSize = 0;
    public volatile int analysisQueueSize = 0;
    public volatile int responseQueueSize = 0;

    public volatile int eventsParsed = 0;
    public volatile int opsAnalyzed = 0;
    public volatile int threatsFound = 0;
    public volatile int actionsTaken = 0;
}
