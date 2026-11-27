package com.mariana.alarmplayer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires at the set time: starts ringing with the chosen file and schedules tomorrow's alarm. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        context.startForegroundService(new Intent(context, AlarmService.class));
        AlarmScheduler.schedule(context); // next day
    }
}
