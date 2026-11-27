package com.mariana.alarmplayer;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/** Alarm screen: hours, minutes, file, on/off. OK saves and returns. */
public class AlarmSettingsActivity extends Activity {
    private static final int PICK_ALARM_FILE = 2;

    private NumberPicker hourPicker, minutePicker;
    private TextView fileText;
    private Button fileButton;
    private Switch onSwitch;
    private Uri alarmUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.blackWindow(this);

        String saved = AlarmScheduler.prefs(this).getString("alarm_file", null);
        if (saved != null) alarmUri = Uri.parse(saved);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setBackgroundColor(Color.BLACK);
        col.setPadding(dp(28), dp(72), dp(28), dp(48));

        TextView title = new TextView(this);
        title.setText("Alarm");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        col.addView(title);

        // --- Hours : minutes ---
        LinearLayout time = new LinearLayout(this);
        time.setOrientation(LinearLayout.HORIZONTAL);
        time.setGravity(Gravity.CENTER);
        time.setPadding(0, dp(36), 0, dp(24));
        hourPicker = picker(23, AlarmScheduler.hour(this));
        minutePicker = picker(59, AlarmScheduler.minute(this));
        TextView colon = new TextView(this);
        colon.setText(":");
        colon.setTextSize(40);
        colon.setTextColor(Color.WHITE);
        colon.setPadding(dp(16), 0, dp(16), 0);
        time.addView(hourPicker);
        time.addView(colon);
        time.addView(minutePicker);
        col.addView(time);

        // --- Alarm sound file ---
        TextView label = new TextView(this);
        label.setText("Sound");
        label.setTextSize(14);
        label.setTextColor(Ui.GRAY);
        col.addView(label);

        fileText = new TextView(this);
        fileText.setTextSize(18);
        fileText.setTextColor(Color.WHITE);
        fileText.setGravity(Gravity.CENTER);
        fileText.setPadding(0, dp(6), 0, dp(14));
        col.addView(fileText);

        fileButton = Ui.outlineButton(this, "");
        fileButton.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
            startActivityForResult(i, PICK_ALARM_FILE);
        });
        col.addView(fileButton, wrap());

        // --- On / every day ---
        onSwitch = new Switch(this);
        onSwitch.setText("Every day");
        onSwitch.setTextSize(18);
        onSwitch.setTextColor(Color.WHITE);
        onSwitch.setChecked(true);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.topMargin = dp(32);
        col.addView(onSwitch, swLp);

        // Android 14+: permission to show the alarm full screen