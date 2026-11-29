package com.mariana.alarmplayer;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Playlist screen: up to 20 files, drag to reorder, menu with Replace / Delete. */
public class PlaylistActivity extends Activity {
    private static final int MAX = 20;
    private static final int PICK_ADD = 1;
    private static final int PICK_REPLACE = 2;

    /** One slot in the playlist. Compared by identity, so the same file can appear several times. */
    static final class Entry {
        final Uri uri;
        Entry(Uri uri) { this.uri = uri; }
    }

    private final List<Entry> items = new ArrayList<>();
    private LinearLayout listBox;
    private ScrollView scroll;
    private Button addButton;
    private ImageButton playButton, repeatButton;
    private MediaPlayer player;
    private Entry playing; // the exact slot that is playing
    private boolean repeat;
    private int replaceIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.blackWindow(this);
        load();
        repeat = AlarmScheduler.prefs(this).getBoolean("pl_repeat", true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(20), dp(72), dp(20), dp(40));

        TextView title = new TextView(this);
        title.setText("Playlist");
        title.setTextSize(34);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        scroll = new ScrollView(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(0, dp(20), 0, dp(20));

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        inner.addView(listBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        addButton = Ui.outlineButton(this, "");
        addButton.setOnClickListener(v -> {
            if (items.size() >= MAX) showLimitDialog(); else pick(PICK_ADD);
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        addLp.topMargin = dp(20);
        inner.addView(addButton, addLp);

        scroll.addView(inner);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        playButton = Ui.playButton(this);
        playButton.setOnClickListener(v -> togglePlay());
        repeatButton = Ui.repeatButton(this);
        repeatButton.setOnClickListener(v -> {
            repeat = !repeat;
            AlarmScheduler.prefs(this).edit().putBoolean("pl_repeat", repeat).apply();
            Ui.tintRepeat(repeatButton, repeat);
            // Repeat here always means: loop the whole playlist, not a single file
            Toast.makeText(this, repeat ? "Repeat playlist on" : "Repeat playlist off",
                    Toast.LENGTH_SHORT).show();
        });
        Ui.tintRepeat(repeatButton, repeat);
        LinearLayout.LayoutParams ctrlLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctrlLp.topMargin = dp(16);
        root.addView(Ui.controlsRow(this, playButton, repeatButton), ctrlLp);

        // --- Back button in the top-left corner ---
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        frame.addView(root, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        back.setBackground(null);
        back.setScaleType(ImageView.ScaleType.FIT_CENTER);
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        android.widget.FrameLayout.LayoutParams backLp = new android.widget.FrameLayout.LayoutParams(
                dp(52), dp(52), Gravity.TOP | Gravity.START);
        backLp.topMargin = dp(28);
        backLp.leftMargin = dp(8);
        frame.addView(back, backLp);

        setContentView(frame);
        Ui.applyFont(frame);
        rebuild();
        handler.post(ticker);
    }

    // ---------- list ----------

    private void rebuild() {
        listBox.removeAllViews();
        for (int i = 0; i < items.size(); i++) listBox.addView(makeRow());
        Ui.applyFont(listBox);
        refreshRows();
    }

    /** Updates numbers, names, highlight of the playing track and the Add button. */
    private void refreshRows() {
        for (int i = 0; i < listBox.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) listBox.getChildAt(i);
            LinearLayout line = (LinearLayout) item.getChildAt(0);
            ProgressLine bar = (ProgressLine) item.getChildAt(1);
            TextView num = (TextView) line.getChildAt(1);
            TextView name = (TextView) line.getChildAt(2);
            Entry entry = items.get(i);
            Uri u = entry.uri;
            num.setText(String.valueOf(i + 1));
            String n = AlarmScheduler.fileName(this, u);
            name.setText(n == null ? "Unknown file" : n);
            boolean isPlaying = entry == playing;
            name.setTypeface(Ui.font(this, isPlaying));
            name.setTextColor(Color.WHITE);
            bar.setVisibility(isPlaying ? View.VISIBLE : View.INVISIBLE);
            if (!isPlaying) bar.setFraction(0);
        }
        addButton.setText(items.isEmpty() ? "Add file" : "Add one more file");
    }

    /** One playlist item: the row with handle/number/name/menu, and a thin progress line under it. */
    private LinearLayout makeRow() {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(0, dp(6), 0, dp(8));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOnClickListener(v -> {
            int idx = listBox.indexOfChild(item);
            if (idx >= 0) startTrack(idx);
        });
        item.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ProgressLine bar = new ProgressLine(this);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(2));
        barLp.topMargin = dp(2);
        item.addView(bar, barLp);

        ImageView handle = new ImageView(this);
        handle.setImageResource(R.drawable.ic_drag);
        handle.setImageTintList(ColorStateList.valueOf(Ui.GRAY));
        handle.setPadding(dp(6), dp(10), dp(6), dp(10));
        row.addView(handle, new LinearLayout.LayoutParams(dp(30), dp(40)));

        TextView num = new TextView(this);
        num.setTextSize(16);
        num.setTextColor(Ui.GRAY);
        num.setGravity(Gravity.CENTER);
        row.addView(num, new LinearLayout.LayoutParams(dp(32), LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView name = new TextView(this);
        name.setTextSize(17);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(dp(6), 0, dp(6), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton more = new ImageButton(this);
        more.setImageResource(R.drawable.ic_more);
        more.setImageTintList(ColorStateList.valueOf(Ui.GRAY));
        more.setBackground(null);
        more.setScaleType(ImageView.ScaleType.FIT_CENTER);
        more.setPadding(dp(8), dp(8), dp(8), dp(8));
        more.setOnClickListener(v -> showMenu(item, v));
        row.addView(more, new LinearLayout.LayoutParams(dp(40), dp(40)));

        handle.setOnTouchListener((v, e) -> drag(item, e));
        return item;
    }

    /** Moves the progress line of the playing track. */
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (player != null && playing != null) {
                int idx = items.indexOf(playing);
                if (idx >= 0 && idx < listBox.getChildCount()) {
                    try {
                        int dur = player.getDuration();
                        if (dur > 0) {
                            ProgressLine bar = (ProgressLine)
                                    ((LinearLayout) listBox.getChildAt(idx)).getChildAt(1);
                            bar.setFraction(player.getCurrentPosition() / (float) dur);
                        }
                    } catch (IllegalStateException ignored) { }
                }
            }
            handler.postDelayed(this, 250);
        }
    };
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Thin line: 50% white track, solid white fill for the played part. */
    static class ProgressLine extends View {
        private final android.graphics.Paint track = new android.graphics.Paint();
        private final android.graphics.Paint fill = new android.graphics.Paint();
        private float fraction;

        ProgressLine(android.content.Context c) {
            super(c);
            track.setColor(0x80FFFFFF);
            fill.setColor(0xFFFFFFFF);
        }

        void setFraction(float f) {
            fraction = Math.max(0f, Math.min(1f, f));
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            float w = getWidth(), h = getHeight();
            canvas.drawRect(0, 0, w, h, track);
            canvas.drawRect(0, 0, w * fraction, h, fill);
        }
    }

    /** Drag by the 4-dot handle. The dragged row stays attached; neighbours move around it. */
    private boolean drag(View row, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroll.requestDisallowInterceptTouchEvent(true);
                row.setBackgroundColor(0xFF1E1E1E);
                return true;
            case MotionEvent.ACTION_MOVE:
                int[] loc = new int[2];
                listBox.getLocationOnScreen(loc);
                float y = e.getRawY() - loc[1];
                int from = listBox.indexOfChild(row);
                int to = from;
                for (int i = 0; i < listBox.getChildCount(); i++) {
                    View c = listBox.getChildAt(i);
                    if (y >= c.getTop() && y < c.getBottom()) { to = i; break; }
                }
                if (y < 0) to = 0;
                if (y >= listBox.getHeight()) to = listBox.getChildCount() - 1;
                while (from < to) {
                    View n = listBox.getChildAt(from + 1);
                    listBox.removeView(n);
                    listBox.addView(n, from);
                    items.add(from, items.remove(from + 1));
                    from++;
                }
                while (from > to) {
                    View n = listBox.getChildAt(from - 1);
                    listBox.removeView(n);
                    listBox.addView(n, from);
                    items.add(from, items.remove(from - 1));
                    from--;
                }
                refreshRows();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                row.setBackgroundColor(Color.TRANSPARENT);
                scroll.requestDisallowInterceptTouchEvent(false);
                save();
                return true;
        }
        return false;
    }

    private void showMenu(View row, View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, "Replace");
        pm.getMenu().add(0, 2, 1, "Delete");
        pm.setOnMenuItemClickListener(mi -> {
            int idx = listBox.indexOfChild(row);
            if (idx < 0) return true;
            if (mi.getItemId() == 1) {
                replaceIndex = idx;
                pick(PICK_REPLACE);
            } else {
                Entry removed = items.remove(idx);
                if (removed == playing) stopPlayer();
                save();
                rebuild();
            }
            return true;
        });
        pm.show();
    }

    /** Black dialog shown when the user tries to go over 20 files. */
    private void showLimitDialog() {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Playlist limit reached")
                .setMessage("A playlist can hold up to " + MAX + " files.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void pick(int code) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        if (code == PICK_ADD) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, code);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        List<Uri> picked = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) picked.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        for (Uri u : picked) {
            try {
                getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) { }
        }
        if (picked.isEmpty()) return;

        if (requestCode == PICK_REPLACE && replaceIndex >= 0 && replaceIndex < items.size()) {
            Entry old = items.set(replaceIndex, new Entry(picked.get(0)));
            if (old == playing) stopPlayer();
            replaceIndex = -1;
        } else if (requestCode == PICK_ADD) {
            int skipped = 0;
            for (Uri u : picked) {
                if (items.size() < MAX) items.add(new Entry(u)); else skipped++;
            }
            if (skipped > 0) showLimitDialog();
        }
        save();
        rebuild();
    }

    // ---------- playback ----------

    private void togglePlay() {
        if (items.isEmpty()) { pick(PICK_ADD); return; }
        if (player != null && player.isPlaying()) {
            player.pause();
            PlaybackService.stop(this);
        } else if (player != null) {
            player.start();
            PlaybackService.start(this, AlarmScheduler.fileName(this, playing.uri));
        } else {
            int i = playing == null ? -1 : items.indexOf(playing);
            startTrack(i < 0 ? 0 : i);
            return;
        }
        updatePlayIcon();
    }

    private void startTrack(int index) {
        releasePlayer();
        playing = items.get(index);
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setWakeMode(this, android.os.PowerManager.PARTIAL_WAKE_LOCK);
            player.setDataSource(this, playing.uri);
            player.prepare();
            player.setOnCompletionListener(mp -> next());
            player.start();
            PlaybackService.start(this, AlarmScheduler.fileName(this, playing.uri));
        } catch (Exception e) {
            releasePlayer();
            playing = null;
            Toast.makeText(this, "Couldn't open this file", Toast.LENGTH_LONG).show();
        }
        refreshRows();
        updatePlayIcon();
    }

    private void next() {
        int n = items.indexOf(playing) + 1;
        if (n >= items.size()) {
            if (repeat && !items.isEmpty()) n = 0;
            else { stopPlayer(); return; }
        }
        startTrack(n);
    }

    private void stopPlayer() {
        releasePlayer();
        PlaybackService.stop(this);
        playing = null;
        refreshRows();
        updatePlayIcon();
    }

    private void releasePlayer() {
        if (player != null) { player.release(); player = null; }
    }

    private void updatePlayIcon() {
        boolean on = player != null && player.isPlaying();
        playButton.setImageResource(on ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    // ---------- storage ----------

    private void load() {
        items.clear();
        try {
            JSONArray a = new JSONArray(AlarmScheduler.prefs(this).getString("playlist", "[]"));
            for (int i = 0; i < a.length(); i++) items.add(new Entry(Uri.parse(a.getString(i))));
        } catch (Exception ignored) { }
    }

    private void save() {
        JSONArray a = new JSONArray();
        for (Entry e : items) a.put(e.uri.toString());
        AlarmScheduler.prefs(this).edit().putString("playlist", a.toString()).apply();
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
