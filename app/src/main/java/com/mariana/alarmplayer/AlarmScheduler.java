package com.mariana.alarmplayer;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.util.Calendar;
import java.util.Locale;

/** Stores alarm settings and schedules a daily alarm with AlarmManager. */
public class AlarmScheduler {
    static final String PREFS = "alarm_prefs";
    static final String CHANNEL_ID = "alarm_ring_v2";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isOn(Context c) { return prefs(c).getBoolean("on", false); }
    static int hour(Context c) { return prefs(c).getInt("h", 7); }
    static int minute(Context c) { return prefs(c).getInt("m", 0); }

    static String timeText(Context c) {
        return String.format(Locale.US, "%02d:%02d", hour(c), minute(c));
    }

    static void save(Context c, int h, int m, boolean on) {
        prefs(c).edit().putInt("h", h).putInt("m", m).putBoolean("on", on).apply();
        if (on) schedule(c); else cancelSystemAlarm(c);
    }

    static void cancelSystemAlarm(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pending(c));
    }

    /** Next trigger: today if the time hasn't passed yet, otherwise tomorrow. */
    static void schedule(Context c) {
        if (!isOn(c)) return;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, hour(c));
        cal.set(Calendar.MINUTE, minute(c));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent show = PendingIntent.getActivity(c, 1,
                new Intent(c, AlarmSettingsActivity.class), PendingIntent.FLAG_IMMUTABLE);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(cal.getTimeInMillis(), show), pending(c));
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pending(c));
        }
    }

    static PendingIntent pending(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Alarm",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null); // the service plays the chosen file itself
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    /** File name without extension, for display. */
    static String fileName(Context c, Uri uri) {
        if (uri == null) return null;
        String name = uri.getLastPathSegment();
        try (Cursor cur = c.getContentResolver().query(uri, null, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                int idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = cur.getString(idx);
            }
        } catch (Exception ignored) { }
        if (name != null) {
            int dot = name.lastIndexOf('.');
            if (dot > 0) name = name.substring(0, dot);
        }
        return name;
    }
}
