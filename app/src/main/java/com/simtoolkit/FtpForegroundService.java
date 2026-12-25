package com.simtoolkit;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;

public class FtpForegroundService extends Service {
    public static final String ACTION_START = "com.simtoolkit.START";
    public static final String ACTION_STOP = "com.simtoolkit.STOP";
    public static final String ACTION_STATE = "com.simtoolkit.STATE";
    private static final String CHANNEL = "sim_tool_kit_server";
    private static volatile boolean running = false;
    private FtpServerWrapper ftp;

    public static boolean isRunning() { return running; }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "File server", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            if (ftp != null) ftp.stop();
            running = false;
            sendBroadcast(new Intent(ACTION_STATE));
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(1, notification("Starting file server…"));
        try {
            ftp = new FtpServerWrapper();
            ftp.start(Environment.getExternalStorageDirectory());
            running = true;
            String ip = NetworkUtils.ipv4();
            getSystemService(NotificationManager.class).notify(1, notification("Sharing phone storage" + (ip == null ? "" : " · " + ip + ":2221")));
        } catch (Exception error) {
            running = false;
            getSystemService(NotificationManager.class).notify(1, notification("Could not start server. Check storage and Wi-Fi."));
        }
        sendBroadcast(new Intent(ACTION_STATE));
        return START_STICKY;
    }

    private Notification notification(String text) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return builder.setContentTitle("Sim Tool Kit is running").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_upload).setOngoing(true).build();
    }

    @Override public void onDestroy() {
        if (ftp != null) ftp.stop();
        running = false;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
