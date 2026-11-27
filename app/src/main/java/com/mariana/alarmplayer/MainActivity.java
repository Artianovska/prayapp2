package com.mariana.alarmplayer;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Main screen: black player. */
public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;

    private TextView trackName, alarmTime;
    private Button loadButton;
    private ImageButton playButton, repeatButton;
    private ImageView alarmIcon;
    private MediaPlayer player;
    private Uri fileUri;
    private boolean repeat;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.blackWindow(this);
        AlarmScheduler.ensureChannel(this);

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
        }

        SharedPreferences p = AlarmScheduler.prefs(this);
        repeat = p.getBoolean("repeat", true);
        String saved = p.getString("file", null);
        if (saved != null) fileUri = Uri.parse(saved);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        // --- Alarm icon in the top-right corner ---