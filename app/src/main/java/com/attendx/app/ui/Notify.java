package com.attendx.app.ui;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.attendx.app.R;

/** Notifications (attendance warnings) and Do Not Disturb for focus mode. */
public class Notify {

    private static final String CHANNEL = "attendx_main";

    public static void createChannel(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(ch);
        }
    }

    public static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void show(Context c, int id, String title, String text) {
        if (!canNotify(c)) {
            Log.d("AttendX", "Notification permission not granted");
            return;
        }
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);
        try {
            NotificationManagerCompat.from(c).notify(id, b.build());
        } catch (SecurityException e) {
            Log.d("AttendX", "No notification permission");
        }
    }

    // ---------- Do Not Disturb ----------
    public static boolean hasDndAccess(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    // on = only priority interruptions, off = everything again
    public static void setDnd(Context c, boolean on) {
        if (!hasDndAccess(c)) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        Log.d("AttendX", "Do Not Disturb " + (on ? "on" : "off"));
    }
}
