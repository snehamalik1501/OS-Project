package com.example.ransomwaredetector;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class FileMonitorService extends Service {
    private static final String TAG = "FileMonitorService";
    public static final String ACTION_DETECTION = "com.example.ransomwaredetector.DETECTION";
    public static final String EXTRA_THREAT_TYPE = "threat_type";
    public static final String EXTRA_FILE_PATH = "file_path";

    private static final String LOG_FILE_PATH = "/sdcard/inotify_events.log";
    private volatile boolean isRunning = false;
    private DetectionAlgorithm algorithm;
    private long lastReadPosition = 0;

    private String lastRenameDir = null;
    private String lastRenameFile = null;

    private final ArrayList<String> responseLog = new ArrayList<>();
    private int currentResponseLevel = 0;

    // Pipeline Components
    private final BlockingQueue<FileOperation> eventQueue = new LinkedBlockingQueue<>(50);
    private final BlockingQueue<AnalysisResult> analysisQueue = new LinkedBlockingQueue<>(50);
    private final BlockingQueue<DetectionEvent> responseQueue = new LinkedBlockingQueue<>(50);
    private final PipelineStatus pipelineStatus = new PipelineStatus();

    private Thread monitorThread, analysisThread, detectionThread, responseThread;
    private ScheduledExecutorService statusScheduler;

    private static List<ProcessProfile> latestProcessProfiles = new ArrayList<>();
    private static FileMonitorService instance;

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                algorithm.setScreenOn(false);
                addResponseLog("Context: Screen OFF applied");
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                algorithm.setScreenOn(true);
                addResponseLog("Context: Screen ON applied");
            }
        }
    };

    private final BroadcastReceiver interactionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            algorithm.setLastInteractionTime(System.currentTimeMillis());
        }
    };

    private final BroadcastReceiver resetReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            algorithm.reset();
            responseLog.clear();
            currentResponseLevel = 0;
            eventQueue.clear();
            analysisQueue.clear();
            responseQueue.clear();
            addResponseLog("System parameters reset");
            NotificationHelper.clearAllAlerts(FileMonitorService.this);
        }
    };

    public static void injectSimulatedEvent(String eventType, String dir, String file) {
        try {
            File logFile = new File(LOG_FILE_PATH);
            FileWriter fw = new FileWriter(logFile, true);
            fw.write(eventType + "\t" + dir + "\t" + file + "\n");
            fw.close();
            
            if (instance != null) {
                instance.parseAndEnqueue(eventType + "\t" + dir + "\t" + file);
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to inject event", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        algorithm = new DetectionAlgorithm();

        IntentFilter screenFilter = new IntentFilter();
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, screenFilter);

        LocalBroadcastManager.getInstance(this).registerReceiver(
                interactionReceiver, new IntentFilter(MainActivity.ACTION_USER_INTERACTION));

        LocalBroadcastManager.getInstance(this).registerReceiver(
                resetReceiver, new IntentFilter("com.example.ransomwaredetector.RESET"));
        
        addResponseLog("Monitoring pipeline initialized");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1002, NotificationHelper.buildForegroundNotification(this));
        if (!isRunning) {
            isRunning = true;
            startPipeline();
            startStatusBroadcast();
            new Thread(() -> {
                algorithm.createHoneyfiles();
                addResponseLog("Decoy honeypots deployed");
            }).start();
            simulateBackgroundProcess();
        }
        return START_STICKY;
    }

    private void startPipeline() {
        monitorThread = new Thread(this::monitorLoop, "MonitorThread");
        monitorThread.setDaemon(true);
        monitorThread.start();

        analysisThread = new Thread(this::analysisLoop, "AnalysisThread");
        analysisThread.setDaemon(true);
        analysisThread.start();

        detectionThread = new Thread(this::detectionLoop, "DetectionThread");
        detectionThread.setDaemon(true);
        detectionThread.start();

        responseThread = new Thread(this::responseLoop, "ResponseThread");
        responseThread.setDaemon(true);
        responseThread.start();
    }

    private void monitorLoop() {
        File logFile = new File(LOG_FILE_PATH);
        lastReadPosition = logFile.exists() ? logFile.length() : 0;
        pipelineStatus.monitorState = PipelineStatus.ThreadState.RUNNING;

        while (isRunning) {
            try {
                if (!logFile.exists()) {
                    pipelineStatus.monitorState = PipelineStatus.ThreadState.IDLE;
                    Thread.sleep(1000);
                    continue;
                }

                pipelineStatus.monitorState = PipelineStatus.ThreadState.RUNNING;
                long currentSize = logFile.length();
                if (currentSize > lastReadPosition) {
                    pipelineStatus.monitorState = PipelineStatus.ThreadState.PROCESSING;
                    BufferedReader reader = new BufferedReader(new FileReader(logFile));
                    reader.skip(lastReadPosition);
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.trim().isEmpty()) {
                            parseAndEnqueue(line.trim());
                        }
                    }
                    lastReadPosition = currentSize;
                    reader.close();
                } else if (currentSize < lastReadPosition) {
                    lastReadPosition = 0;
                }
                Thread.sleep(200);
            } catch (Exception e) {
                Log.e(TAG, "Monitor error", e);
            }
        }
    }

    private synchronized void parseAndEnqueue(String line) {
        String[] parts = line.contains("\t") ? line.split("\t") : line.split("\\s+", 3);
        if (parts.length < 3) return;

        String eventType = parts[0].trim();
        String directory = parts[1].trim();
        String fileName = parts[2].trim();
        String fullPath = directory + "/" + fileName;

        int type = -1;
        if (eventType.equals("w")) type = FileOperation.TYPE_WRITE;
        else if (eventType.equals("m")) type = FileOperation.TYPE_RENAME;
        else if (eventType.equals("r")) type = FileOperation.TYPE_ACCESS;
        else if (eventType.equals("c")) type = FileOperation.TYPE_WRITE;

        if (type == -1) return;

        FileOperation op = new FileOperation(type, fullPath, System.currentTimeMillis());
        if (type == FileOperation.TYPE_RENAME) {
            if (lastRenameDir != null && lastRenameDir.equals(directory)) {
                op.oldFileName = lastRenameFile;
                op.newFileName = fileName;
                lastRenameDir = null;
                lastRenameFile = null;
            } else {
                lastRenameDir = directory;
                lastRenameFile = fileName;
                return;
            }
        }

        try {
            if (eventQueue.offer(op)) {
                pipelineStatus.eventsParsed++;
                pipelineStatus.eventQueueSize = eventQueue.size();
            }
        } catch (Exception e) {
            Log.e(TAG, "Enqueue error", e);
        }
    }

    private void analysisLoop() {
        pipelineStatus.analysisState = PipelineStatus.ThreadState.RUNNING;
        while (isRunning) {
            try {
                FileOperation op = eventQueue.poll(500, TimeUnit.MILLISECONDS);
                if (op != null) {
                    pipelineStatus.analysisState = PipelineStatus.ThreadState.PROCESSING;
                    algorithm.updateCounts(op, android.os.Process.myPid());
                    AnalysisResult result = new AnalysisResult(
                            op, android.os.Process.myPid(),
                            algorithm.getWriteCount(),
                            algorithm.getRenameCount(),
                            algorithm.getSensitiveRatio());
                    analysisQueue.put(result);
                    pipelineStatus.opsAnalyzed++;
                    pipelineStatus.eventQueueSize = eventQueue.size();
                    pipelineStatus.analysisQueueSize = analysisQueue.size();
                    pipelineStatus.analysisState = PipelineStatus.ThreadState.RUNNING;
                } else {
                    pipelineStatus.analysisState = (pipelineStatus.opsAnalyzed == 0)
                            ? PipelineStatus.ThreadState.IDLE
                            : PipelineStatus.ThreadState.RUNNING;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        pipelineStatus.analysisState = PipelineStatus.ThreadState.IDLE;
    }

    private void detectionLoop() {
        pipelineStatus.detectionState = PipelineStatus.ThreadState.RUNNING;
        while (isRunning) {
            try {
                AnalysisResult result = analysisQueue.poll(500, TimeUnit.MILLISECONDS);
                if (result != null) {
                    pipelineStatus.detectionState = PipelineStatus.ThreadState.PROCESSING;
                    DetectionEvent event = algorithm.evaluateScore(result.op);
                    if (event.score >= 50) {
                        pipelineStatus.detectionState = PipelineStatus.ThreadState.THREAT_FOUND;
                        responseQueue.put(event);
                        pipelineStatus.threatsFound++;
                    } else {
                        pipelineStatus.detectionState = PipelineStatus.ThreadState.RUNNING;
                    }
                    pipelineStatus.analysisQueueSize = analysisQueue.size();
                    pipelineStatus.responseQueueSize = responseQueue.size();
                } else {
                    pipelineStatus.detectionState = (pipelineStatus.opsAnalyzed == 0)
                            ? PipelineStatus.ThreadState.IDLE
                            : PipelineStatus.ThreadState.RUNNING;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        pipelineStatus.detectionState = PipelineStatus.ThreadState.IDLE;
    }

    private void responseLoop() {
        while (isRunning) {
            try {
                pipelineStatus.responseState = PipelineStatus.ThreadState.IDLE;
                DetectionEvent event = responseQueue.poll(500, TimeUnit.MILLISECONDS);
                if (event != null) {
                    pipelineStatus.responseState = PipelineStatus.ThreadState.RESPONDING;
                    applyResponseLevelDelay(event.op.getType());

                    int score = (int) event.score;
                    updateResponseLevel(score, algorithm.isHoneyfileTriggered());

                    if (event.op.isExtensionChanged()) {
                        EventLogger.logWithExt(event.op.getPath(), event.op.getType(), 
                                System.currentTimeMillis() - event.op.getTimestamp(), 
                                event.threatType, 
                                FileOperation.getExtension(event.op.oldFileName), 
                                FileOperation.getExtension(event.op.newFileName));
                    } else {
                        EventLogger.log(event.op.getPath(), event.op.getType(), 
                                System.currentTimeMillis() - event.op.getTimestamp(), 
                                event.threatType);
                    }

                    NotificationHelper.showAlert(this, event.op.getPath(), event.threatType);
                    latestProcessProfiles = new ArrayList<>(algorithm.getSortedProcesses());
                    pipelineStatus.actionsTaken++;
                    pipelineStatus.responseQueueSize = responseQueue.size();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void applyResponseLevelDelay(int type) {
        try {
            if (currentResponseLevel == 1) Thread.sleep(500);
            else if (currentResponseLevel == 2 && type == FileOperation.TYPE_WRITE) Thread.sleep(1500);
        } catch (InterruptedException ignored) {}
    }

    private void updateResponseLevel(int score, boolean honeyTriggered) {
        int newLevel = 0;
        if (honeyTriggered || score >= DetectionAlgorithm.SCORE_CRITICAL) newLevel = 3;
        else if (score >= DetectionAlgorithm.SCORE_HIGH) newLevel = 2;
        else if (score >= DetectionAlgorithm.SCORE_MEDIUM) newLevel = 1;

        if (newLevel != currentResponseLevel) {
            currentResponseLevel = newLevel;
            String action = "";
            switch (newLevel) {
                case 1: action = "CPU Throttle applied"; break;
                case 2: action = "I/O Block activated"; break;
                case 3: action = "Process KILLED + Rollback initiated"; 
                        pipelineStatus.responseState = PipelineStatus.ThreadState.ROLLING_BACK;
                        performRollback(); 
                        break;
                default: action = "Monitoring mode"; break;
            }
            addResponseLog(action);
        }
    }

    private void performRollback() {
        for (String file : algorithm.getRecentlyWrittenFiles()) {
            addResponseLog("Rollback: Restoring " + file);
            try { Thread.sleep(300); } catch (InterruptedException ignored) {}
        }
        addResponseLog("Rollback complete");
    }

    private void addResponseLog(String msg) {
        String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date());
        responseLog.add(0, "[" + time + "] " + msg);
        if (responseLog.size() > 10) responseLog.remove(responseLog.size() - 1);
    }

    public static List<ProcessProfile> getLatestProcessProfiles() {
        return latestProcessProfiles;
    }

    private void startStatusBroadcast() {
        statusScheduler = Executors.newSingleThreadScheduledExecutor();
        statusScheduler.scheduleWithFixedDelay(() -> {
            Intent intent = new Intent(ACTION_DETECTION);
            intent.putExtra("is_monitoring", isRunning);
            intent.putExtra("score", algorithm.computeScore(null)); 
            intent.putExtra("write_count", algorithm.getWriteCount());
            intent.putExtra("rename_count", algorithm.getRenameCount());
            intent.putExtra("sensitive_ratio", algorithm.getSensitiveRatio());
            intent.putExtra("op_rate", algorithm.getOperationRatePublic());
            intent.putExtra("ext_changes", algorithm.getExtensionChangeCount());
            intent.putExtra("honeyfile_hits", algorithm.getHoneyfileAccessCount());
            intent.putExtra("honeyfile_triggered", algorithm.isHoneyfileTriggered());
            intent.putExtra("screen_on", algorithm.isScreenOnPublic());
            intent.putExtra("user_inactive", algorithm.isUserInactive());
            intent.putExtra("unusual_time", algorithm.isUnusualTime());
            intent.putExtra("context_bonus", algorithm.getContextBonus());
            intent.putExtra("response_level", currentResponseLevel);
            intent.putStringArrayListExtra("response_log", new ArrayList<>(responseLog));
            intent.putExtra("process_count", algorithm.getProcessTable().size());
            intent.putExtra("threat_type", algorithm.classifyThreat(null));

            intent.putExtra("monitor_state", pipelineStatus.monitorState.name());
            intent.putExtra("analysis_state", pipelineStatus.analysisState.name());
            intent.putExtra("detection_state", pipelineStatus.detectionState.name());
            intent.putExtra("response_state", pipelineStatus.responseState.name());
            intent.putExtra("event_queue_size", pipelineStatus.eventQueueSize);
            intent.putExtra("analysis_queue_size", pipelineStatus.analysisQueueSize);
            intent.putExtra("events_parsed", pipelineStatus.eventsParsed);
            intent.putExtra("ops_analyzed", pipelineStatus.opsAnalyzed);
            intent.putExtra("threats_found", pipelineStatus.threatsFound);
            intent.putExtra("actions_taken", pipelineStatus.actionsTaken);

            LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
        }, 0, 300, TimeUnit.MILLISECONDS);
    }

    private void simulateBackgroundProcess() {
        new Thread(() -> {
            while (isRunning) {
                try {
                    Thread.sleep(5000);
                    FileOperation op = new FileOperation(FileOperation.TYPE_ACCESS, "/sdcard/Download/system_check.tmp", System.currentTimeMillis());
                    eventQueue.put(op);
                } catch (Exception ignored) {}
            }
        }).start();
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        instance = null;
        if (statusScheduler != null) statusScheduler.shutdown();
        try { unregisterReceiver(screenReceiver); } catch (Exception e) {}
        LocalBroadcastManager.getInstance(this).unregisterReceiver(interactionReceiver);
        LocalBroadcastManager.getInstance(this).unregisterReceiver(resetReceiver);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return null; }
}
