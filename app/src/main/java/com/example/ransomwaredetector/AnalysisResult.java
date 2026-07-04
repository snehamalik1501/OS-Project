package com.example.ransomwaredetector;

public class AnalysisResult {
    public final FileOperation op;
    public final int pid;
    public final int writeCount;
    public final int renameCount;
    public final float sensitiveRatio;

    public AnalysisResult(FileOperation op, int pid, int writeCount, int renameCount, float sensitiveRatio) {
        this.op = op;
        this.pid = pid;
        this.writeCount = writeCount;
        this.renameCount = renameCount;
        this.sensitiveRatio = sensitiveRatio;
    }
}
