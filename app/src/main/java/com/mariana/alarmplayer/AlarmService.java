package com.mariana.alarmplayer;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** Plays the alarm file on loop until Stop is pressed (10 minutes max). */
public class AlarmService extends Service {
    static final String ACTION_STOP = "com.mariana.alarmplayer.STOP";
    static final String BROADCAST_STOPPED = "com.mariana.alarmplayer.STOPPED";
    private static final long MAX_RING_MS = 10 * 60 * 1000;

    private MediaPlayer player;
    private static AlarmService running;

    /** Where the alarm sound is now (ms), so the main screen can continue from there. */
    static int currentPositionMs() {
        AlarmService s = running;
        try {
            return (s != null && s.player != null) ? s.player.getCurrentPosition() : 0;
        } catch (IllegalStateException e) {
            return 0;
        }
    }
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        AlarmScheduler.ensureChannel(this);

        Intent ring = new Intent(this, RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent full = PendingIntent.getActivity(this, 3, ring,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 4,
                new Intent(this, AlarmService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(this, AlarmScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle("Alarm")
                .setContentText(AlarmScheduler.timeText(this))
                .setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(full, true)
                .setContentIntent(PendingIntent.getActivity(this, 5,
                        new Intent(this, MainActivity.class)
                                .setAction(MainActivity.ACTION_FROM_ALARM)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_alarm), "Stop", stop).build())
                .build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1, n);
        }

        running = this;
        startSound();
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::stopSelf, MAX_RING_MS);
        return START_NOT_STICKY;
    }

    private void startSound() {
        if (player != null) return;
        String saved = AlarmScheduler.prefs(this).getString("alarm_file", null);
        Uri fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        Uri uri = saved != null ? Uri.parse(saved) : fallback;
        if (!play(uri) && uri != fallback) play(fallback);
    }

    private boolean play(Uri uri) {
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            player.prepare();
            player.start();
            return true;
        } catch (Exception e) {
            if (player != null) { player.release(); player = null; }
            return false;
        }
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        handler.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        stopForeground(true);
        sendBroadcast(new Intent(BROADCAST_STOPPED).setPackage(getPackageName()));
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
