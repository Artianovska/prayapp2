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
    static final String ACTION_FROM_ALARM = "com.mariana.alarmplayer.FROM_ALARM";

    private TextView trackName, alarmTime;
    private Button loadButton;
    private ImageButton playButton, repeatButton;
    private ImageView alarmIcon;
    private MediaPlayer player;
    private Uri fileUri;
    private boolean repeat;
    private SeekLine seek;
    private TextView curTime, totalTime;
    private LinearLayout progressBlock;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Updates the seek line and the current time while playing. */
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (player != null && !seek.isDragging()) {
                try {
                    int dur = player.getDuration();
                    int pos = player.getCurrentPosition();
                    if (dur > 0) seek.setFraction(pos / (float) dur);
                    curTime.setText(fmt(pos));
                } catch (IllegalStateException ignored) { }
            }
            handler.postDelayed(this, 250);
        }
    };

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
        LinearLayout alarmCorner = new LinearLayout(this);
        alarmCorner.setOrientation(LinearLayout.HORIZONTAL);
        alarmCorner.setGravity(Gravity.CENTER_VERTICAL);
        alarmCorner.setPadding(dp(12), dp(12), dp(12), dp(12));
        alarmTime = new TextView(this);
        alarmTime.setTextSize(14);
        alarmTime.setPadding(0, 0, dp(8), 0);
        alarmCorner.addView(alarmTime);
        alarmIcon = new ImageView(this);
        alarmIcon.setImageResource(R.drawable.ic_alarm);
        alarmCorner.addView(alarmIcon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        alarmCorner.setOnClickListener(v ->
                startActivity(new Intent(this, AlarmSettingsActivity.class)));
        FrameLayout.LayoutParams cornerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        cornerLp.topMargin = dp(28);
        cornerLp.rightMargin = dp(8);

        // --- Playlist icon in the top-left corner ---
        ImageButton playlistIcon = new ImageButton(this);
        playlistIcon.setImageResource(R.drawable.ic_playlist);
        playlistIcon.setBackground(null);
        playlistIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        playlistIcon.setPadding(dp(12), dp(12), dp(12), dp(12));
        playlistIcon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        playlistIcon.setOnClickListener(v -> {
            if (player != null && player.isPlaying()) {
                player.pause();
                updatePlayIcon();
                PlaybackService.stop(this);
            }
            startActivity(new Intent(this, PlaylistActivity.class));
        });
        FrameLayout.LayoutParams plLp = new FrameLayout.LayoutParams(dp(52), dp(52),
                Gravity.TOP | Gravity.START);
        plLp.topMargin = dp(28);
        plLp.leftMargin = dp(8);

        // --- Main column ---
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(28), dp(120), dp(28), dp(40));

        trackName = new TextView(this);
        trackName.setTextSize(34);
        trackName.setTypeface(Typeface.DEFAULT_BOLD);
        trackName.setGravity(Gravity.CENTER);
        trackName.setMaxLines(3);
        trackName.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(trackName, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        loadButton = Ui.outlineButton(this, "");
        loadButton.setOnClickListener(v -> pickFile());
        LinearLayout.LayoutParams loadLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        loadLp.topMargin = dp(28);
        col.addView(loadButton, loadLp);

        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        playButton = Ui.playButton(this);
        playButton.setOnClickListener(v -> togglePlay());

        repeatButton = Ui.repeatButton(this);
        repeatButton.setOnClickListener(v -> {
            repeat = !repeat;
            AlarmScheduler.prefs(this).edit().putBoolean("repeat", repeat).apply();
            updateRepeat();
            Toast.makeText(this, repeat ? "Repeat on" : "Repeat off",
                    Toast.LENGTH_SHORT).show();
        });
        // --- Seek line with current time and total length ---
        progressBlock = new LinearLayout(this);
        progressBlock.setOrientation(LinearLayout.VERTICAL);
        seek = new SeekLine(this);
        seek.setListener(new SeekLine.Listener() {
            @Override public void onSeeking(float f) {
                if (player != null) curTime.setText(fmt((int) (f * player.getDuration())));
            }
            @Override public void onSeek(float f) {
                if (ensurePlayer()) {
                    int ms = (int) (f * player.getDuration());
                    player.seekTo(ms);
                    curTime.setText(fmt(ms));
                }
            }
        });
        progressBlock.addView(seek, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));
        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        curTime = new TextView(this);
        totalTime = new TextView(this);
        for (TextView t : new TextView[]{curTime, totalTime}) {
            t.setTextSize(12);
            t.setTextColor(Color.WHITE);
        }
        times.addView(curTime);
        times.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        times.addView(totalTime);
        progressBlock.addView(times, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.bottomMargin = dp(20);
        col.addView(progressBlock, pbLp);

        col.addView(Ui.controlsRow(this, playButton, repeatButton), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(alarmCorner, cornerLp);
        root.addView(playlistIcon, plLp);
        setContentView(root);
        Ui.applyFont(root);

        // --- Launch screen with the app name ---
        if (savedInstanceState == null && !ACTION_FROM_ALARM.equals(getIntent().getAction())) {
            TextView splash = new TextView(this);
            splash.setText("OratiO");
            splash.setTextSize(46);
            splash.setTextColor(Color.WHITE);
            splash.setGravity(Gravity.CENTER);
            splash.setBackgroundColor(Color.BLACK);
            splash.setClickable(true);
            splash.setTypeface(Ui.font(this, true));
            root.addView(splash, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            splash.animate().alpha(0f).setStartDelay(1000).setDuration(450)
                    .withEndAction(() -> root.removeView(splash));
        }

        updateTrack();
        updatePlayIcon();
        updateRepeat();
        handler.post(ticker);
        if (savedInstanceState == null) handleAlarmTap(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleAlarmTap(intent);
    }

    /** Tapped the alarm notification: stop ringing and keep playing the same file here. */
    private void handleAlarmTap(Intent intent) {
        if (intent == null || !ACTION_FROM_ALARM.equals(intent.getAction())) return;
        intent.setAction(null);
        int pos = AlarmService.currentPositionMs();
        startService(new Intent(this, AlarmService.class).setAction(AlarmService.ACTION_STOP));
        String alarmFile = AlarmScheduler.prefs(this).getString("alarm_file", null);
        if (alarmFile == null) return; // default alarm sound: just stop it
        fileUri = Uri.parse(alarmFile);
        AlarmScheduler.prefs(this).edit().putString("file", alarmFile).apply();
        releasePlayer();
        updateTrack();
        if (player != null) {
            player.seekTo(pos);
            player.start();
            PlaybackService.start(this, trackName.getText().toString());
            updatePlayIcon();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = AlarmScheduler.isOn(this);
        alarmTime.setText(on ? AlarmScheduler.timeText(this) : "");
        alarmTime.setTextColor(Ui.GRAY);
        alarmIcon.setImageTintList(ColorStateList.valueOf(on ? Color.WHITE : Ui.GRAY));
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        startActivityForResult(i, PICK_FILE);
    }

    private void togglePlay() {
        if (fileUri == null) {
            pickFile();
            return;
        }
        if (player != null && player.isPlaying()) {
            player.pause();
            updatePlayIcon();
            PlaybackService.stop(this);
            return;
        }
        if (!ensurePlayer()) return;
        player.start();
        PlaybackService.start(this, trackName.getText().toString());
        updatePlayIcon();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            fileUri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(fileUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) { }
            AlarmScheduler.prefs(this).edit().putString("file", fileUri.toString()).apply();
            releasePlayer();
            updateTrack();
            updatePlayIcon();
        }
    }

    /** Creates and prepares the player for the current file (without starting it). */
    private boolean ensurePlayer() {
        if (player != null) return true;
        if (fileUri == null) return false;
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setWakeMode(this, android.os.PowerManager.PARTIAL_WAKE_LOCK);
            player.setDataSource(this, fileUri);
            player.prepare();
            // Repeat: rebuild the player and start the file from the beginning.
            // seekTo(0)+start() right after completion leaves some MP3s silent
            // (time keeps running, no sound) until the next manual seek.
            player.setOnCompletionListener(mp -> {
                if (repeat) {
                    handler.post(this::restartFromBeginning);
                } else {
                    updatePlayIcon();
                    PlaybackService.stop(this);
                }
            });
            return true;
        } catch (Exception e) {
            releasePlayer();
            Toast.makeText(this, "Couldn't open this file", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    /** Fresh player, position 0, play — used for endless repeat. */
    private void restartFromBeginning() {
        releasePlayer();
        if (!ensurePlayer()) { updatePlayIcon(); PlaybackService.stop(this); return; }
        player.start();
        seek.setFraction(0);
        curTime.setText(fmt(0));
        updatePlayIcon();
    }

    private static String fmt(int ms) {
        int s = Math.max(0, ms) / 1000;
        int h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
                : String.format(java.util.Locale.US, "%d:%02d", m, sec);
    }

    private void updateTrack() {
        String name = AlarmScheduler.fileName(this, fileUri);
        if (name == null) {
            trackName.setText("No track");
            trackName.setTextColor(Ui.GRAY);
            loadButton.setText("Add file");
        } else {
            trackName.setText(name);
            trackName.setTextColor(Color.WHITE);
            loadButton.setText("Load another file");
        }
        // Show the seek line only when a file is chosen and readable
        boolean ready = fileUri != null && ensurePlayer();
        progressBlock.setVisibility(ready ? View.VISIBLE : View.GONE);
        if (ready) {
            seek.setFraction(0);
            curTime.setText(fmt(0));
            totalTime.setText(fmt(player.getDuration()));
        }
    }

    private void updatePlayIcon() {
        boolean playing = player != null && player.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    private void updateRepeat() {
        Ui.tintRepeat(repeatButton, repeat);
    }

    private void releasePlayer() {
        if (player != null) { player.release(); player = null; }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        releasePlayer();
        PlaybackService.stop(this);
        super.onDestroy();
    }

    private int dp(float v) { return Ui.dp(this, v); }
}
