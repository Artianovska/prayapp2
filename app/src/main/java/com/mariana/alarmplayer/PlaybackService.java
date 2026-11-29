package com.mariana.alarmplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Keeps OratiO alive while audio is playing.
 * Without a foreground service Android freezes the app in the background
 * (screen off / another app open) and the sound stops after a while.
 */
public class PlaybackService extends Service {
    private static final String CHANNEL_ID = "playback";
    private static final String ACTION_STOP = "com.mariana.alarmplayer.PLAYBACK_STOP";
    private static final String EXTRA_TITLE = "title";

    static void start(Context c, String title) {
        Intent i = new Intent(c, PlaybackService.class).putExtra(EXTRA_TITLE, title);
        try {
            c.startForegroundService(i);
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        try {
            c.startService(new Intent(c, PlaybackService.class).setAction(ACTION_STOP));
        } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        String title = intent != null ? intent.getStringExtra(EXTRA_TITLE) : null;
        PendingIntent open = PendingIntent.getActivity(this, 7,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_play)
                .setContentTitle("OratiO — playing")
                .setContentText(title == null ? "" : title)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(2, n);
            }
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void ensureChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Playback",
                NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
