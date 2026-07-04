package com.example.ransomwaredetector;

public class DetectionEvent {
    public final double score;
    public final String threatType;
    public final FileOperation op;

    public DetectionEvent(double score, String threatType, FileOperation op) {
        this.score = score;
        this.threatType = threatType;
        this.op = op;
    }
}
