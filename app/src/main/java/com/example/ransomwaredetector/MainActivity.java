package com.example.ransomwaredetector;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    public static final String ACTION_USER_INTERACTION = "com.example.ransomwaredetector.USER_INTERACTION";
    private static final int PERMISSION_REQUEST_CODE = 100;

    private BottomNavigationView bottomNavigation;
    private boolean isMonitoring = false;
    private boolean honeyDialogShown = false;
    private boolean criticalDialogShown = false;

    private DashboardFragment dashboardFragment;
    private MonitorFragment monitorFragment;
    private HoneypotFragment honeypotFragment;
    private AnalysisFragment analysisFragment;
    private ResponseFragment responseFragment;
    private Fragment activeFragment;

    private final BroadcastReceiver detectionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateFragments(intent);
            
            int score = intent.getIntExtra("score", 0);
            if (score >= 300 && !criticalDialogShown) {
                showCriticalThreatDialog();
                criticalDialogShown = true;
            }

            boolean honeyBreached = intent.getBooleanExtra("honeyfile_triggered", false);
            if (honeyBreached && !honeyDialogShown) {
                showHoneyfileBreachDialog();
                honeyDialogShown = true;
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        NotificationHelper.createNotificationChannel(this);
        bottomNavigation = findViewById(R.id.bottom_navigation);

        dashboardFragment = new DashboardFragment();
        monitorFragment   = new MonitorFragment();
        honeypotFragment  = new HoneypotFragment();
        analysisFragment  = new AnalysisFragment();
        responseFragment  = new ResponseFragment();

        getSupportFragmentManager().beginTransaction()
            .add(R.id.nav_host_fragment, responseFragment,  "response").hide(responseFragment)
            .add(R.id.nav_host_fragment, analysisFragment,  "analysis").hide(analysisFragment)
            .add(R.id.nav_host_fragment, honeypotFragment,  "honeypot").hide(honeypotFragment)
            .add(R.id.nav_host_fragment, monitorFragment,   "monitor").hide(monitorFragment)
            .add(R.id.nav_host_fragment, dashboardFragment, "dashboard")
            .commit();
        activeFragment = dashboardFragment;

        bottomNavigation.setOnItemSelectedListener(item -> {
            Fragment target = null;
            int id = item.getItemId();
            if      (id == R.id.nav_dashboard) target = dashboardFragment;
            else if (id == R.id.nav_monitor)   target = monitorFragment;
            else if (id == R.id.nav_honeypot)  target = honeypotFragment;
            else if (id == R.id.nav_analysis)  target = analysisFragment;
            else if (id == R.id.nav_response)  target = responseFragment;

            if (target != null && target != activeFragment) {
                getSupportFragmentManager().beginTransaction()
                    .hide(activeFragment)
                    .show(target)
                    .commit();
                activeFragment = target;
            }
            return true;
        });

        checkAndRequestPermissions();
        LocalBroadcastManager.getInstance(this).registerReceiver(detectionReceiver, 
                new IntentFilter(FileMonitorService.ACTION_DETECTION));
    }

    public void navigateToTab(int itemId) {
        bottomNavigation.setSelectedItemId(itemId);
    }

    private void updateFragments(Intent intent) {
        if (dashboardFragment != null && dashboardFragment.isAdded())
            dashboardFragment.onUpdate(intent);
        if (monitorFragment != null && monitorFragment.isAdded())
            monitorFragment.onUpdate(intent);
        if (honeypotFragment != null && honeypotFragment.isAdded())
            honeypotFragment.onUpdate(intent);
        if (analysisFragment != null && analysisFragment.isAdded())
            analysisFragment.onUpdate(intent);
        if (responseFragment != null && responseFragment.isAdded())
            responseFragment.onUpdate(intent);
    }

    public interface UpdatableFragment {
        void onUpdate(Intent intent);
    }

    // --- ACTIONS ---

    public void toggleMonitoring() {
        if (!isMonitoring) {
            Intent serviceIntent = new Intent(this, FileMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
            else startService(serviceIntent);
            isMonitoring = true;
        } else {
            stopService(new Intent(this, FileMonitorService.class));
            isMonitoring = false;
        }
        Intent intent = new Intent(FileMonitorService.ACTION_DETECTION);
        intent.putExtra("is_monitoring", isMonitoring);
        updateFragments(intent);
    }

    public void resetSystem() {
        EventLogger.clear();
        NotificationHelper.clearAllAlerts(this);
        LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent("com.example.ransomwaredetector.RESET"));
        honeyDialogShown = false;
        criticalDialogShown = false;
        
        Intent intent = new Intent(FileMonitorService.ACTION_DETECTION);
        intent.putExtra("is_monitoring", isMonitoring);
        intent.putExtra("is_reset", true);
        intent.putExtra("score", 0);
        intent.putExtra("response_level", 0);
        updateFragments(intent);
        Toast.makeText(this, "System Reset", Toast.LENGTH_SHORT).show();
    }

    public void runAttackTest() {
        if (!isMonitoring) {
            Toast.makeText(this, "Start monitoring first!", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Attack simulation starting...", Toast.LENGTH_SHORT).show();
        Handler handler = new Handler(Looper.getMainLooper());

        // Phase 1: Writes
        handler.postDelayed(() -> {
            new Thread(() -> {
                try {
                    String dir = "/sdcard/Download";
                    File downloadDir = new File(dir);
                    if (!downloadDir.exists()) downloadDir.mkdirs();
                    for (int i = 1; i <= 8; i++) {
                        String fileName = "ransom_test_" + i + ".txt";
                        File f = new File(downloadDir, fileName);
                        FileWriter fw = new FileWriter(f); fw.write("Sim " + i); fw.close();
                        FileMonitorService.injectSimulatedEvent("w", dir, fileName);
                        Thread.sleep(800);
                    }
                } catch (Exception e) { Log.e("Attack", "Phase1", e); }
            }).start();
        }, 500);

        // Phase 2: Renames
        handler.postDelayed(() -> {
            new Thread(() -> {
                try {
                    String dir = "/sdcard/Download";
                    File downloadDir = new File(dir);
                    for (int i = 1; i <= 8; i++) {
                        String oldName = "ransom_test_" + i + ".txt";
                        String newName = "ransom_test_" + i + ".encrypted";
                        File oldFile = new File(downloadDir, oldName);
                        oldFile.renameTo(new File(downloadDir, newName));
                        FileMonitorService.injectSimulatedEvent("m", dir, oldName);
                        FileMonitorService.injectSimulatedEvent("m", dir, newName);
                        Thread.sleep(700);
                    }
                } catch (Exception e) { Log.e("Attack", "Phase2", e); }
            }).start();
        }, 8000);

        // Phase 3: DCIM writes
        handler.postDelayed(() -> {
            new Thread(() -> {
                try {
                    String dir = "/sdcard/DCIM";
                    File dcim = new File(dir);
                    if (!dcim.exists()) dcim.mkdirs();
                    for (int i = 1; i <= 5; i++) {
                        String fileName = "photo_" + i + ".jpg";
                        File f = new File(dcim, fileName);
                        FileWriter fw = new FileWriter(f); fw.write("IMG"); fw.close();
                        FileMonitorService.injectSimulatedEvent("w", dir, fileName);
                        Thread.sleep(600);
                    }
                } catch (Exception e) { Log.e("Attack", "Phase3", e); }
            }).start();
        }, 15000);

        // Phase 4: Honeyfile access
        handler.postDelayed(() -> {
            new Thread(() -> {
                try {
                    String dir = "/sdcard/Downloads";
                    String fileName = "bank_details.pdf";
                    File honey = new File(dir, fileName);
                    if (honey.exists()) {
                        FileWriter fw = new FileWriter(honey, true);
                        fw.write(" accessed");
                        fw.close();
                    }
                    FileMonitorService.injectSimulatedEvent("r", dir, fileName);
                } catch (Exception e) { Log.e("Attack", "Phase4", e); }
            }).start();
        }, 19000);

        // Phase 5: Burst writes
        handler.postDelayed(() -> {
            new Thread(() -> {
                try {
                    String dir = "/sdcard/Download";
                    File downloadDir = new File(dir);
                    for (int i = 9; i <= 20; i++) {
                        String fileName = "burst_" + i + ".txt";
                        File f = new File(downloadDir, fileName);
                        FileWriter fw = new FileWriter(f); fw.write("B" + i); fw.close();
                        FileMonitorService.injectSimulatedEvent("w", dir, fileName);
                        Thread.sleep(200);
                    }
                } catch (Exception e) { Log.e("Attack", "Phase5", e); }
            }).start();
        }, 20500);
    }

    private void showHoneyfileBreachDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.honey_breached_title)
                .setMessage(R.string.honey_breached_msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showCriticalThreatDialog() {
        new AlertDialog.Builder(this)
                .setTitle("🚨 CRITICAL THREAT")
                .setMessage("Ransomware activity confirmed. Malicious process terminated.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void checkAndRequestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                            .setData(Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) {}
            }
        }
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
        }, PERMISSION_REQUEST_CODE);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent(ACTION_USER_INTERACTION));
        return super.dispatchTouchEvent(ev);
    }

    // --- FRAGMENT CLASSES ---

    public static class DashboardFragment extends Fragment implements UpdatableFragment {
        private TextView tvScoreBig, tvThreatBadge, tvPipelineOverview, tvHoneypotOverview, tvResponseOverview, tvProcessOverview;
        private TextView tvCtxScreen, tvCtxActivity, tvCtxTime, tvCtxBonus, tvRansomwareType;
        private ProgressBar pbThreatScore;
        private RecyclerView rvAttackFeed;
        private AttackFeedAdapter feedAdapter;
        private final List<String> feedEntries = new ArrayList<>();
        private Button btnToggle, btnRunTest, btnReset;
        private int lastScore = 0;
        private ValueAnimator scoreAnimator;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            View v = inflater.inflate(R.layout.fragment_dashboard, container, false);
            tvScoreBig = v.findViewById(R.id.tvScoreBig);
            tvThreatBadge = v.findViewById(R.id.tvThreatBadge);
            pbThreatScore = v.findViewById(R.id.pbThreatScore);
            tvPipelineOverview = v.findViewById(R.id.tvPipelineOverview);
            tvHoneypotOverview = v.findViewById(R.id.tvHoneypotOverview);
            tvProcessOverview = v.findViewById(R.id.tvProcessOverview);
            tvResponseOverview = v.findViewById(R.id.tvResponseOverview);
            
            tvCtxScreen = v.findViewById(R.id.tvCtxScreen);
            tvCtxActivity = v.findViewById(R.id.tvCtxActivity);
            tvCtxTime = v.findViewById(R.id.tvCtxTime);
            tvCtxBonus = v.findViewById(R.id.tvCtxBonus);
            tvRansomwareType = v.findViewById(R.id.tvRansomwareType);

            rvAttackFeed = v.findViewById(R.id.rvAttackFeed);
            rvAttackFeed.setLayoutManager(new LinearLayoutManager(getContext()));
            feedAdapter = new AttackFeedAdapter(feedEntries);
            rvAttackFeed.setAdapter(feedAdapter);

            btnToggle = v.findViewById(R.id.btnToggle);
            btnRunTest = v.findViewById(R.id.btnRunTest);
            btnReset = v.findViewById(R.id.btnReset);

            v.findViewById(R.id.cvPipeline).setOnClickListener(view -> {
                if (getActivity() != null) ((MainActivity) getActivity()).navigateToTab(R.id.nav_monitor);
            });
            v.findViewById(R.id.cvHoneypot).setOnClickListener(view -> {
                if (getActivity() != null) ((MainActivity) getActivity()).navigateToTab(R.id.nav_honeypot);
            });
            v.findViewById(R.id.cvProcesses).setOnClickListener(view -> {
                if (getActivity() != null) ((MainActivity) getActivity()).navigateToTab(R.id.nav_analysis);
            });
            v.findViewById(R.id.cvResponse).setOnClickListener(view -> {
                if (getActivity() != null) ((MainActivity) getActivity()).navigateToTab(R.id.nav_response);
            });

            MainActivity activity = (MainActivity) getActivity();
            if (activity != null) {
                btnToggle.setOnClickListener(view -> activity.toggleMonitoring());
                btnRunTest.setOnClickListener(view -> activity.runAttackTest());
                btnReset.setOnClickListener(view -> activity.resetSystem());
                updateMonitorButton(activity.isMonitoring);
            }
            populateInitialFeed();
            return v;
        }

        private void populateInitialFeed() {
            feedEntries.clear();
            try {
                List<EventLogger.LogEntry> entries = EventLogger.getEntries();
                for (int i = 0; i < Math.min(entries.size(), 8); i++) {
                    EventLogger.LogEntry entry = entries.get(i);
                    String time = new java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new java.util.Date(entry.timestamp));
                    feedEntries.add("[" + time + "] " + entry.typeString + " | " + entry.fileName + " | " + entry.threatType);
                }
            } catch (Exception ignored) {}
            if (feedAdapter != null) feedAdapter.notifyDataSetChanged();
        }

        @Override
        public void onResume() {
            super.onResume();
            populateInitialFeed();
        }

        private void updateMonitorButton(boolean isMonitoring) {
            if (getContext() == null || btnToggle == null) return;
            if (isMonitoring) {
                btnToggle.setText("⏹ STOP");
                btnToggle.setBackgroundTintList(ContextCompat.getColorStateList(getContext(), R.color.accent_dangerous));
            } else {
                btnToggle.setText("▶ START");
                btnToggle.setBackgroundTintList(ContextCompat.getColorStateList(getContext(), R.color.accent_safe));
            }
        }

        @Override
        public void onUpdate(Intent intent) {
            if (!isAdded() || getActivity() == null || getView() == null || isDetached() || isRemoving()) return;

            if (intent.getBooleanExtra("is_reset", false)) {
                feedEntries.clear();
                if (feedAdapter != null) feedAdapter.notifyDataSetChanged();
                animateScore(0);
                if (tvRansomwareType != null) tvRansomwareType.setVisibility(View.GONE);
                return;
            }

            int score = intent.getIntExtra("score", 0);
            animateScore(score);
            
            MainActivity act = (MainActivity) getActivity();
            if (act != null) {
                boolean monitoring = intent.getBooleanExtra("is_monitoring", act.isMonitoring);
                if (tvPipelineOverview != null) {
                    tvPipelineOverview.setText(monitoring ? "4/4 Threads Active" : "0/4 Threads Active");
                    tvPipelineOverview.setTextColor(monitoring ? ContextCompat.getColor(getContext(), R.color.text_primary) : 0xFF7E9AB8);
                }
                updateMonitorButton(monitoring);
            }
            
            if (tvProcessOverview != null) {
                tvProcessOverview.setText(intent.getIntExtra("process_count", 0) + " Tracked");
            }

            String threatType = intent.getStringExtra("threat_type");
            if (tvRansomwareType != null) {
                if (threatType != null && !threatType.isEmpty() && score > 50) {
                    tvRansomwareType.setVisibility(View.VISIBLE);
                    tvRansomwareType.setText(threatType);
                } else {
                    tvRansomwareType.setVisibility(View.GONE);
                }
            }

            boolean breached = intent.getBooleanExtra("honeyfile_triggered", false);
            if (tvHoneypotOverview != null) {
                tvHoneypotOverview.setText(breached ? "BREACH DETECTED!" : "ALL SAFE");
                tvHoneypotOverview.setTextColor(breached ? 0xFFFF1744 : ContextCompat.getColor(getContext(), R.color.accent_safe));
            }
            
            int responseLevel = intent.getIntExtra("response_level", 0);
            String[] levels = {"MONITORING", "THROTTLED", "I/O BLOCKED", "ROLLING BACK"};
            if (tvResponseOverview != null && responseLevel < levels.length) {
                tvResponseOverview.setText(levels[responseLevel]);
            }

            boolean screenOn = intent.getBooleanExtra("screen_on", true);
            boolean userInactive = intent.getBooleanExtra("user_inactive", false);
            boolean unusualTime = intent.getBooleanExtra("unusual_time", false);
            int bonus = intent.getIntExtra("context_bonus", 0);

            if (tvCtxScreen != null) {
                tvCtxScreen.setText(screenOn ? "Screen ON" : "Screen OFF");
                tvCtxScreen.setTextColor(screenOn ? 0xFF00E676 : 0xFFFF1744);
            }
            if (tvCtxActivity != null) {
                tvCtxActivity.setText(userInactive ? "Inactive" : "Active");
                tvCtxActivity.setTextColor(userInactive ? 0xFFFF1744 : 0xFF00E676);
            }
            if (tvCtxTime != null) {
                tvCtxTime.setText(unusualTime ? "Unusual Hr" : "Normal Hr");
                tvCtxTime.setTextColor(unusualTime ? 0xFFFF1744 : 0xFF00E676);
            }
            if (tvCtxBonus != null) tvCtxBonus.setText("Context Bonus: +" + bonus + " pts");

            int eventsParsed = intent.getIntExtra("events_parsed", 0);
            if (eventsParsed > 0) {
                populateInitialFeed();
            }
        }

        private void animateScore(int targetScore) {
            if (scoreAnimator != null) scoreAnimator.cancel();
            scoreAnimator = ValueAnimator.ofInt(lastScore, targetScore);
            scoreAnimator.setDuration(500);
            scoreAnimator.addUpdateListener(animation -> {
                if (!isAdded() || getContext() == null) return;
                int val = (int) animation.getAnimatedValue();
                if (tvScoreBig == null) return;
                tvScoreBig.setText(String.valueOf(val));
                if (pbThreatScore != null) pbThreatScore.setProgress(val);
                int colorId = R.color.accent_safe;
                String level = "SAFE";
                if (val >= 300) { colorId = R.color.accent_critical; level = "CRITICAL"; }
                else if (val >= 200) { colorId = R.color.accent_dangerous; level = "DANGEROUS"; }
                else if (val >= 100) { colorId = R.color.accent_suspicious; level = "SUSPICIOUS"; }
                
                int color = ContextCompat.getColor(getContext(), colorId);
                tvScoreBig.setTextColor(color);
                if (tvThreatBadge != null) {
                    tvThreatBadge.setText(level);
                    tvThreatBadge.setTextColor(color);
                }
                if (pbThreatScore != null) pbThreatScore.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
            });
            scoreAnimator.start();
            lastScore = targetScore;
        }
    }

    public static class MonitorFragment extends Fragment implements UpdatableFragment {
        private TextView tvMonitorState, tvMonitorStats, tvAnalysisState, tvAnalysisStats;
        private TextView tvDetectionState, tvDetectionStats, tvResponseState, tvResponseStats;
        private ProgressBar pbEventQueue;
        private DetectionAdapter liveFeedAdapter;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            View v = inflater.inflate(R.layout.fragment_monitor, container, false);
            
            View monitorView = v.findViewById(R.id.threadMonitor);
            ((TextView)monitorView.findViewById(R.id.tvThreadName)).setText("Monitor Thread");
            ((TextView)monitorView.findViewById(R.id.tvThreadRole)).setText("OS: File I/O · Event Producer");
            tvMonitorState = monitorView.findViewById(R.id.tvThreadState);
            tvMonitorStats = monitorView.findViewById(R.id.tvThreadStats);

            View analysisView = v.findViewById(R.id.threadAnalysis);
            ((TextView)analysisView.findViewById(R.id.tvThreadName)).setText("Analysis Thread");
            ((TextView)analysisView.findViewById(R.id.tvThreadRole)).setText("OS: Consumer · Process Management");
            tvAnalysisState = analysisView.findViewById(R.id.tvThreadState);
            tvAnalysisStats = analysisView.findViewById(R.id.tvThreadStats);

            View detectionView = v.findViewById(R.id.threadDetection);
            ((TextView)detectionView.findViewById(R.id.tvThreadName)).setText("Detection Thread");
            ((TextView)detectionView.findViewById(R.id.tvThreadRole)).setText("OS: Thread Scheduling · Evaluator");
            tvDetectionState = detectionView.findViewById(R.id.tvThreadState);
            tvDetectionStats = detectionView.findViewById(R.id.tvThreadStats);

            View responseView = v.findViewById(R.id.threadResponse);
            ((TextView)responseView.findViewById(R.id.tvThreadName)).setText("Response Thread");
            ((TextView)responseView.findViewById(R.id.tvThreadRole)).setText("OS: CPU Sched · I/O Mgmt · Rollback");
            tvResponseState = responseView.findViewById(R.id.tvThreadState);
            tvResponseStats = responseView.findViewById(R.id.tvThreadStats);

            pbEventQueue = v.findViewById(R.id.pbEventQueue);
            RecyclerView rvLiveFeed = v.findViewById(R.id.rvLiveFeed);
            rvLiveFeed.setLayoutManager(new LinearLayoutManager(getContext()));
            liveFeedAdapter = new DetectionAdapter(EventLogger.getEntries());
            rvLiveFeed.setAdapter(liveFeedAdapter);
            return v;
        }

        @Override
        public void onResume() {
            super.onResume();
            if (liveFeedAdapter != null) liveFeedAdapter.updateEntries(EventLogger.getEntries());
        }

        private int stateColor(String state, boolean monitoring) {
            if (!monitoring || state == null) return 0xFF3A4E63;
            switch (state) {
                case "RUNNING":      return 0xFF29B6F6;  // sky blue
                case "PROCESSING":   return 0xFF00E676;  // green
                case "THREAT_FOUND": return 0xFFFF1744;  // red
                case "RESPONDING":   return 0xFFFF6D00;  // orange
                case "ROLLING_BACK": return 0xFFE040FB;  // purple
                case "BLOCKED":      return 0xFFFF1744;  // red
                case "IDLE":         return 0xFF3A4E63;  // dark grey
                default:             return 0xFF3A4E63;
            }
        }

        private void setDotColor(View dotView, int color) {
            if (dotView == null) return;
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(color);
            dotView.setBackground(circle);
        }

        @Override
        public void onUpdate(Intent intent) {
            if (!isAdded() || getActivity() == null || getView() == null || isDetached() || isRemoving()) return;
            
            boolean monitoring = intent.getBooleanExtra("is_monitoring", true);

            if (intent.getBooleanExtra("is_reset", false)) {
                if (pbEventQueue != null) pbEventQueue.setProgress(0);
                if (liveFeedAdapter != null) liveFeedAdapter.updateEntries(new ArrayList<>());
            }

            String monitorState = intent.getStringExtra("monitor_state");
            if (!monitoring) monitorState = "IDLE";
            String analysisState = intent.getStringExtra("analysis_state");
            if (!monitoring) analysisState = "IDLE";
            String detectionState = intent.getStringExtra("detection_state");
            if (!monitoring) detectionState = "IDLE";
            String responseState = intent.getStringExtra("response_state");
            if (!monitoring) responseState = "IDLE";

            View vM = getView().findViewById(R.id.threadMonitor);
            if (vM != null) {
                int mColor = stateColor(monitorState, monitoring);
                setDotColor(vM.findViewById(R.id.vThreadStatusDot), mColor);
                if (tvMonitorState != null) {
                    tvMonitorState.setText(monitorState != null ? monitorState : "IDLE");
                    tvMonitorState.setTextColor(mColor);
                }
                if (tvMonitorStats != null) tvMonitorStats.setText(intent.getIntExtra("events_parsed", 0) + " events");
            }

            View vA = getView().findViewById(R.id.threadAnalysis);
            if (vA != null) {
                int aColor = stateColor(analysisState, monitoring);
                setDotColor(vA.findViewById(R.id.vThreadStatusDot), aColor);
                if (tvAnalysisState != null) {
                    tvAnalysisState.setText(analysisState != null ? analysisState : "IDLE");
                    tvAnalysisState.setTextColor(aColor);
                }
                if (tvAnalysisStats != null) tvAnalysisStats.setText(intent.getIntExtra("ops_analyzed", 0) + " ops");
            }

            View vD = getView().findViewById(R.id.threadDetection);
            if (vD != null) {
                int dColor = stateColor(detectionState, monitoring);
                setDotColor(vD.findViewById(R.id.vThreadStatusDot), dColor);
                if (tvDetectionState != null) {
                    tvDetectionState.setText(detectionState != null ? detectionState : "IDLE");
                    tvDetectionState.setTextColor(dColor);
                }
                if (tvDetectionStats != null) tvDetectionStats.setText(intent.getIntExtra("threats_found", 0) + " threats");
            }

            View vR = getView().findViewById(R.id.threadResponse);
            if (vR != null) {
                int rColor = stateColor(responseState, monitoring);
                setDotColor(vR.findViewById(R.id.vThreadStatusDot), rColor);
                if (tvResponseState != null) {
                    tvResponseState.setText(responseState != null ? responseState : "IDLE");
                    tvResponseState.setTextColor(rColor);
                }
                if (tvResponseStats != null) tvResponseStats.setText(intent.getIntExtra("actions_taken", 0) + " actions");
            }

            if (pbEventQueue != null) {
                int queueSize = intent.getIntExtra("event_queue_size", 0);
                pbEventQueue.setProgress(queueSize);
                int qColor = queueSize < 10 ? 0xFF00E676 : (queueSize < 30 ? 0xFFFFD600 : 0xFFFF1744);
                pbEventQueue.setProgressTintList(android.content.res.ColorStateList.valueOf(qColor));
            }
            if (liveFeedAdapter != null) liveFeedAdapter.updateEntries(EventLogger.getEntries());
        }
    }

    public static class HoneypotFragment extends Fragment implements UpdatableFragment {
        private TextView tvHoneypotBanner;
        private LinearLayout llHoneyfileListDetail;
        private RollbackAdapter honeyLogAdapter;
        private RecyclerView rvHoneyLog;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            View v = inflater.inflate(R.layout.fragment_honeypot, container, false);
            tvHoneypotBanner = v.findViewById(R.id.tvHoneypotBanner);
            llHoneyfileListDetail = v.findViewById(R.id.llHoneyfileListDetail);
            
            rvHoneyLog = v.findViewById(R.id.rvHoneyLog);
            rvHoneyLog.setLayoutManager(new LinearLayoutManager(getContext()));
            honeyLogAdapter = new RollbackAdapter(new ArrayList<>());
            rvHoneyLog.setAdapter(honeyLogAdapter);

            v.findViewById(R.id.btnCreateHoneypots).setOnClickListener(view -> {
                LocalBroadcastManager.getInstance(getContext()).sendBroadcast(new Intent("com.example.ransomwaredetector.RESET"));
                Toast.makeText(getContext(), "Honeypots Re-deployed", Toast.LENGTH_SHORT).show();
            });
            
            if (llHoneyfileListDetail.getChildCount() == 0) {
                String[] honeyPaths = {"/sdcard/Documents/important_passwords.txt", "/sdcard/Downloads/bank_details.pdf", "/sdcard/DCIM/private_photos_backup.txt"};
                for (String path : honeyPaths) {
                    View row = LayoutInflater.from(getContext()).inflate(android.R.layout.simple_list_item_2, llHoneyfileListDetail, false);
                    ((TextView) row.findViewById(android.R.id.text1)).setText(path.substring(path.lastIndexOf("/") + 1));
                    ((TextView) row.findViewById(android.R.id.text1)).setTextColor(0xFFEAF0FA);
                    ((TextView) row.findViewById(android.R.id.text2)).setText(path);
                    ((TextView) row.findViewById(android.R.id.text2)).setTextColor(0xFF7E9AB8);
                    row.setOnClickListener(v2 -> Toast.makeText(getContext(), "Honeyfile: " + path + "\nOS: File System Trap — decoy to detect unauthorized access", Toast.LENGTH_LONG).show());
                    llHoneyfileListDetail.addView(row);
                }
            }
            return v;
        }

        @Override
        public void onUpdate(Intent intent) {
            if (!isAdded() || getActivity() == null || getView() == null || isDetached() || isRemoving()) return;
            
            if (intent.getBooleanExtra("is_reset", false)) {
                if (honeyLogAdapter != null) honeyLogAdapter.update(new ArrayList<>());
            }

            boolean breached = intent.getBooleanExtra("honeyfile_triggered", false);
            boolean monitoring = intent.getBooleanExtra("is_monitoring", true);

            if (tvHoneypotBanner != null) {
                if (!monitoring && !breached) {
                    tvHoneypotBanner.setText("MONITORING INACTIVE");
                    tvHoneypotBanner.setTextColor(Color.GRAY);
                } else {
                    tvHoneypotBanner.setText(breached ? "🚨 HONEYFILE BREACH DETECTED!" : "🛡️ ALL DECOY FILES INTACT");
                    tvHoneypotBanner.setTextColor(breached ? 0xFFFF1744 : ContextCompat.getColor(getContext(), R.color.accent_safe));
                }
            }

            if (honeyLogAdapter != null) {
                List<String> logs = new ArrayList<>();
                for (EventLogger.LogEntry entry : EventLogger.getEntries()) {
                    if (entry.threatType != null && (entry.threatType.contains("Honeyfile") || entry.threatType.contains("Honeypot"))) {
                        logs.add("[" + entry.typeString + "] " + entry.fileName);
                    }
                }
                if (logs.isEmpty()) {
                    logs.add("No honeyfile access detected");
                }
                honeyLogAdapter.update(logs);
            }
        }
    }

    public static class AnalysisFragment extends Fragment implements UpdatableFragment {
        private TextView tvTotalEvents, tvThreatsFound, tvPeakScore, tvWriteCount, tvRenameCount, tvSensitiveRatio, tvOpRate;
        private RecyclerView rvDetectionHistory, rvProcesses;
        private DetectionAdapter detectionAdapter;
        private ProcessAdapter processAdapter;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            View v = inflater.inflate(R.layout.fragment_analysis, container, false);
            tvTotalEvents = v.findViewById(R.id.tvTotalEvents);
            tvThreatsFound = v.findViewById(R.id.tvThreatsFound);
            tvPeakScore = v.findViewById(R.id.tvPeakScore);
            tvWriteCount = v.findViewById(R.id.tvWriteCount);
            tvRenameCount = v.findViewById(R.id.tvRenameCount);
            tvSensitiveRatio = v.findViewById(R.id.tvSensitiveRatio);
            tvOpRate = v.findViewById(R.id.tvOpRate);
            
            rvProcesses = v.findViewById(R.id.rvProcesses);
            rvProcesses.setLayoutManager(new LinearLayoutManager(getContext()));
            processAdapter = new ProcessAdapter(new ArrayList<>());
            rvProcesses.setAdapter(processAdapter);

            rvDetectionHistory = v.findViewById(R.id.rvDetectionHistory);
            rvDetectionHistory.setLayoutManager(new LinearLayoutManager(getContext()));
            detectionAdapter = new DetectionAdapter(EventLogger.getEntries());
            rvDetectionHistory.setAdapter(detectionAdapter);
            return v;
        }

        @Override
        public void onUpdate(Intent intent) {
            if (!isAdded() || getActivity() == null || getView() == null || isDetached() || isRemoving()) return;

            if (intent.getBooleanExtra("is_reset", false)) {
                if (tvTotalEvents != null) tvTotalEvents.setText("—");
                if (tvThreatsFound != null) tvThreatsFound.setText("—");
                if (tvPeakScore != null) tvPeakScore.setText("—");
                if (tvWriteCount != null) tvWriteCount.setText("—");
                if (tvRenameCount != null) tvRenameCount.setText("—");
                if (tvSensitiveRatio != null) tvSensitiveRatio.setText("—");
                if (tvOpRate != null) tvOpRate.setText("—");
                if (processAdapter != null) processAdapter.update(new ArrayList<>());
                if (detectionAdapter != null) detectionAdapter.updateEntries(new ArrayList<>());
                return;
            }

            boolean monitoring = intent.getBooleanExtra("is_monitoring", true);
            if (!monitoring && intent.getIntExtra("events_parsed", 0) == 0) {
                if (tvTotalEvents != null) tvTotalEvents.setText("—");
            } else {
                if (tvTotalEvents != null) tvTotalEvents.setText(String.valueOf(intent.getIntExtra("events_parsed", 0)));
                if (tvThreatsFound != null) tvThreatsFound.setText(String.valueOf(intent.getIntExtra("threats_found", 0)));
                if (tvPeakScore != null) tvPeakScore.setText(String.valueOf(intent.getIntExtra("score", 0)));
                if (tvWriteCount != null) tvWriteCount.setText(String.valueOf(intent.getIntExtra("write_count", 0)));
                if (tvRenameCount != null) tvRenameCount.setText(String.valueOf(intent.getIntExtra("rename_count", 0)));
                float ratio = intent.getFloatExtra("sensitive_ratio", 0f);
                if (tvSensitiveRatio != null) tvSensitiveRatio.setText(String.format(Locale.getDefault(), "%.0f%%", ratio * 100));
                if (tvOpRate != null) tvOpRate.setText(String.format(Locale.getDefault(), "%.1f/s", intent.getDoubleExtra("op_rate", 0.0)));
            }
            
            List<ProcessProfile> procs = FileMonitorService.getLatestProcessProfiles();
            if (procs != null && processAdapter != null) processAdapter.update(procs);
            if (detectionAdapter != null) detectionAdapter.updateEntries(EventLogger.getEntries());
        }
    }

    public static class ResponseFragment extends Fragment implements UpdatableFragment {
        private TextView tvCurrentResponseLevel, tvResponseTimeline;
        private RecyclerView rvRollbackLog;
        private RollbackAdapter rollbackAdapter;

        @Nullable
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
            View v = inflater.inflate(R.layout.fragment_response, container, false);
            tvCurrentResponseLevel = v.findViewById(R.id.tvCurrentResponseLevel);
            tvResponseTimeline = v.findViewById(R.id.tvResponseTimeline);
            rvRollbackLog = v.findViewById(R.id.rvRollbackLog);
            rvRollbackLog.setLayoutManager(new LinearLayoutManager(getContext()));
            rollbackAdapter = new RollbackAdapter(new ArrayList<>());
            rvRollbackLog.setAdapter(rollbackAdapter);
            return v;
        }

        @Override
        public void onUpdate(Intent intent) {
            if (!isAdded() || getActivity() == null || getView() == null || isDetached() || isRemoving()) return;
            
            if (intent.getBooleanExtra("is_reset", false)) {
                if (tvResponseTimeline != null) tvResponseTimeline.setText("> System Ready\n");
                if (rollbackAdapter != null) rollbackAdapter.update(new ArrayList<>());
                return;
            }

            ArrayList<String> log = intent.getStringArrayListExtra("response_log");
            
            if (tvResponseTimeline != null) {
                StringBuilder sb = new StringBuilder("> System Ready\n");
                if (log != null) {
                    for (int i = log.size() - 1; i >= 0; i--) sb.insert(0, "> " + log.get(i) + "\n");
                }
                tvResponseTimeline.setText(sb.toString());
            }

            if (log != null && rollbackAdapter != null) rollbackAdapter.update(log);
            
            int level = intent.getIntExtra("response_level", 0);
            String[] levelNames = {"MONITORING", "CPU THROTTLE", "I/O BLOCK", "KILL + ROLLBACK"};
            int[] levelColors = {0xFF00E676, 0xFFFFD600, 0xFFFF6D00, 0xFFFF1744};
            if (tvCurrentResponseLevel != null && level < levelNames.length) {
                tvCurrentResponseLevel.setText(levelNames[level]);
                tvCurrentResponseLevel.setTextColor(levelColors[level]);
            }
        }
    }
}
