package com.example.ransomwaredetector;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import androidx.core.app.NotificationCompat;

public class NotificationHelper {
    private static final String CHANNEL_ID = "ransomware_detector_channel";
    private static final String CHANNEL_NAME = "Ransomware Detector";

    private static long lastHoneyfileNotifTime = 0;
    private static long lastCriticalNotifTime = 0;
    private static long lastEncryptionNotifTime = 0;
    private static final long NOTIF_COOLDOWN_MS = 8000; // 8 seconds between same type

    public static final int NOTIF_ID_HONEYFILE = 2001;
    public static final int NOTIF_ID_CRITICAL = 2002;
    public static final int NOTIF_ID_ENCRYPTION = 2003;
    public static final int NOTIF_ID_FAST = 2004;
    public static final int NOTIF_ID_TARGETED = 2005;

    private static int newPopupCount = 0;
    private static final int MAX_NEW_POPUPS = 2;

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Ransomware detection alerts");
            channel.enableVibration(true);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static Notification buildForegroundNotification(Context context) {
        return new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("Ransomware Detector Active")
                .setContentText("Monitoring OS file system for threats...")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .build();
    }

    public static void showAlert(Context context, String filePath, String threatType) {
        int fixedId = getNotifIdForThreat(threatType);
        long currentTime = System.currentTimeMillis();
        long lastTime = getLastNotifTimeForId(fixedId);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        boolean shouldAlert = false;
        if (currentTime - lastTime > NOTIF_COOLDOWN_MS) {
            shouldAlert = true;
            updateLastNotifTimeForId(fixedId, currentTime);
        }

        String fileName = filePath;
        if (filePath != null && filePath.contains("/")) {
            fileName = filePath.substring(filePath.lastIndexOf("/") + 1);
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("⚠️ " + (threatType != null ? threatType : "Ransomware Detected"))
                .setContentText("File: " + fileName)
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText("Threat: " + threatType + "\nFile: " + filePath))
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setAutoCancel(true);

        if (shouldAlert && newPopupCount < MAX_NEW_POPUPS) {
            builder.setPriority(NotificationCompat.PRIORITY_HIGH);
            newPopupCount++;
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_LOW);
            builder.setOnlyAlertOnce(true);
        }

        manager.notify(fixedId, builder.build());
    }

    private static int getNotifIdForThreat(String threatType) {
        if (threatType == null) return NOTIF_ID_FAST;
        if (threatType.contains("Honeyfile")) return NOTIF_ID_HONEYFILE;
        if (threatType.contains("Confirmed")) return NOTIF_ID_CRITICAL;
        if (threatType.contains("Encryption")) return NOTIF_ID_ENCRYPTION;
        if (threatType.contains("Targeted")) return NOTIF_ID_TARGETED;
        return NOTIF_ID_FAST;
    }

    private static long getLastNotifTimeForId(int id) {
        if (id == NOTIF_ID_HONEYFILE) return lastHoneyfileNotifTime;
        if (id == NOTIF_ID_CRITICAL) return lastCriticalNotifTime;
        if (id == NOTIF_ID_ENCRYPTION) return lastEncryptionNotifTime;
        return 0;
    }

    private static void updateLastNotifTimeForId(int id, long time) {
        if (id == NOTIF_ID_HONEYFILE) lastHoneyfileNotifTime = time;
        else if (id == NOTIF_ID_CRITICAL) lastCriticalNotifTime = time;
        else if (id == NOTIF_ID_ENCRYPTION) lastEncryptionNotifTime = time;
    }

    public static void clearAllAlerts(Context context) {
        NotificationManager m = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (m != null) {
            m.cancel(NOTIF_ID_HONEYFILE);
            m.cancel(NOTIF_ID_CRITICAL);
            m.cancel(NOTIF_ID_ENCRYPTION);
            m.cancel(NOTIF_ID_FAST);
            m.cancel(NOTIF_ID_TARGETED);
        }
        lastHoneyfileNotifTime = 0;
        lastCriticalNotifTime = 0;
        lastEncryptionNotifTime = 0;
        newPopupCount = 0;
    }
}
