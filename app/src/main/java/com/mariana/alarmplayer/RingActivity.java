package com.mariana.alarmplayer;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Full-screen ringing: current time and a big Stop button. */
public class RingActivity extends Activity {
    private final BroadcastReceiver stopped = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { finish(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.blackWindow(this);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setBackgroundColor(Color.BLACK);
        col.setPadding(0, Ui.dp(this, 140), 0, Ui.dp(this, 80));

        TextView time = new TextView(this);
        time.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
        time.setTextSize(80);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        time.setTextColor(Color.WHITE);
        col.addView(time);

        TextView label = new TextView(this);
        label.setText("Alarm");
        label.setTextSize(18);
        label.setTextColor(Ui.GRAY);
        col.addView(label);

        col.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));

        Button stop = Ui.solidButton(this, "Stop");
        stop.setTextSize(24);
        stop.setBackground(Ui.circle(Color.WHITE));
        stop.setOnClickListener(v -> {
            startService(new Intent(this, AlarmService.class).setAction(AlarmService.ACTION_STOP));
            finish();
        });
        int size = Ui.dp(this, 150);
        col.addView(stop, new LinearLayout.LayoutParams(size, size));

        setContentView(col);
        Ui.applyFont(col);

        IntentFilter f = new IntentFilter(AlarmService.BROADCAST_STOPPED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stopped, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopped, f);
        }
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(stopped);
        super.onDestroy();
    }
}
