package com.mariana.travelnotes;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Travel Notes: dictate or type an impression, save it, read it later in the archive. */
public class MainActivity extends Activity {

    private static final int WHITE = Color.WHITE;
    private static final int GRAY = 0xFF8A8A8A;
    private static final int LINE = 0x33FFFFFF;
    private static final int REQ_MIC = 7;

    private static final String[] LANG_CODES = {"", "en-US", "ru-RU"};
    private static final String[] LANG_LABELS = {"Auto", "EN", "RU"};

    private Typeface regular, bold;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View recordPage, archivePage;
    private ImageButton tabRecord, tabArchive;

    private ImageButton micButton;
    private TextView statusText, partialText, langToggle;
    private EditText noteField;

    private LinearLayout archiveBox;

    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private int lang = 0;

    // ---------- data ----------

    static class Note {
        long id;     // creation time in millis
        String text;
    }

    private final List<Note> notes = new ArrayList<>();

    private SharedPreferences prefs() {
        return getSharedPreferences("notes", MODE_PRIVATE);
    }

    private void load() {
        notes.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("notes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Note n = new Note();
                n.id = o.getLong("id");
                n.text = o.getString("text");
                notes.add(n);
            }
        } catch (Exception ignored) { }
        lang = prefs().getInt("lang", 0);
        if (lang < 0 || lang >= LANG_CODES.length) lang = 0;
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Note n : notes) {
                JSONObject o = new JSONObject();
                o.put("id", n.id);
                o.put("text", n.text);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs().edit().putString("notes", a.toString()).putInt("lang", lang).apply();
    }

    // ---------- lifecycle ----------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().getDecorView().setBackgroundColor(Color.BLACK);
        loadFonts();
        load();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        View hair = new View(this);
        hair.setBackgroundColor(LINE);
        root.addView(hair, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabRecord = tabIcon(R.drawable.ic_mic);
        tabArchive = tabIcon(R.drawable.ic_archive);
        tabs.addView(tabRecord, new LinearLayout.LayoutParams(0, dp(64), 1f));
        tabs.addView(tabArchive, new LinearLayout.LayoutParams(0, dp(64), 1f));
        root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));

        recordPage = buildRecordPage();
        archivePage = buildArchivePage();
        content.addView(recordPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(archivePage, new FrameLayout.LayoutParams(-1, -1));

        tabRecord.setOnClickListener(v -> show(false));
        tabArchive.setOnClickListener(v -> show(true));

        setContentView(root);
        show(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopListening();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.destroy();
    }

    private void show(boolean archive) {
        hideKeyboard();
        if (archive) stopListening();
        recordPage.setVisibility(archive ? View.GONE : View.VISIBLE);
        archivePage.setVisibility(archive ? View.VISIBLE : View.GONE);
        tabRecord.setImageTintList(ColorStateList.valueOf(archive ? 0x66FFFFFF : WHITE));
        tabArchive.setImageTintList(ColorStateList.valueOf(archive ? WHITE : 0x66FFFFFF));
        if (archive) renderArchive();
    }

    // ---------- Record page ----------

    private View buildRecordPage() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(56), dp(28), dp(24));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text("New note", 34, true, WHITE), new LinearLayout.LayoutParams(0, -2, 1f));
        langToggle = text(LANG_LABELS[lang], 14, false, WHITE);
        langToggle.setGravity(Gravity.CENTER);
        langToggle.setBackground(pill(Color.TRANSPARENT, 0x66FFFFFF));
        langToggle.setPadding(dp(14), dp(6), dp(14), dp(6));
        langToggle.setOnClickListener(v -> {
            lang = (lang + 1) % LANG_CODES.length;
            langToggle.setText(LANG_LABELS[lang]);
            save();
            if (listening) { stopListening(); startListening(); }
        });
        top.addView(langToggle);
        p.addView(top);

        p.addView(space(36));

        micButton = new ImageButton(this);
        micButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        micButton.setPadding(dp(30), dp(30), dp(30), dp(30));
        micButton.setOnClickListener(v -> {
            if (listening) stopListening(); else startListening();
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(104), dp(104));
        mlp.gravity = Gravity.CENTER_HORIZONTAL;
        p.addView(micButton, mlp);

        statusText = text("Tap to dictate", 14, false, GRAY);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(14), 0, 0);
        p.addView(statusText, new LinearLayout.LayoutParams(-1, -2));

        partialText = text("", 15, false, GRAY);
        partialText.setGravity(Gravity.CENTER);
        partialText.setMaxLines(2);
        partialText.setEllipsize(TextUtils.TruncateAt.START);
        partialText.setPadding(0, dp(6), 0, dp(12));
        p.addView(partialText, new LinearLayout.LayoutParams(-1, -2));

        p.addView(label("Your note"));
        noteField = new EditText(this);
        noteField.setHint("Speak or type your impressions…");
        noteField.setHintTextColor(0xFF4A4A4A);
        noteField.setTextColor(WHITE);
        noteField.setTextSize(18);
        noteField.setTypeface(regular);
        noteField.setGravity(Gravity.TOP | Gravity.START);
        noteField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteField.setSingleLine(false);
        noteField.setLineSpacing(0, 1.2f);
        noteField.setBackground(null);
        noteField.setPadding(0, dp(10), 0, dp(10));
        noteField.setVerticalScrollBarEnabled(true);
        p.addView(noteField, new LinearLayout.LayoutParams(-1, 0, 1f));
        View ul = new View(this);
        ul.setBackgroundColor(0x55FFFFFF);
        p.addView(ul, new LinearLayout.LayoutParams(-1, 1));

        p.addView(space(20));
        Button saveBtn = solidButton("Save");
        saveBtn.setOnClickListener(v -> saveNote());
        p.addView(saveBtn, new LinearLayout.LayoutParams(-1, dp(60)));

        updateMic();
        return p;
    }

    private void updateMic() {
        if (listening) {
            micButton.setBackground(circle(WHITE, 0));
            micButton.setImageResource(R.drawable.ic_stop);
            micButton.setImageTintList(ColorStateList.valueOf(Color.BLACK));
            statusText.setText("Listening…  tap to stop");
            statusText.setTextColor(WHITE);
        } else {
            micButton.setBackground(circle(Color.TRANSPARENT, 0x99FFFFFF));
            micButton.setImageResource(R.drawable.ic_mic);
            micButton.setImageTintList(ColorStateList.valueOf(WHITE));
            statusText.setText("Tap to dictate");
            statusText.setTextColor(GRAY);
            partialText.setText("");
        }
    }

    private void saveNote() {
        stopListening();
        String t = noteField.getText().toString().trim();
        if (t.isEmpty()) {
            Toast.makeText(this, "Nothing to save", Toast.LENGTH_SHORT).show();
            return;
        }
        Note n = new Note();
        n.id = System.currentTimeMillis();
        n.text = t;
        notes.add(n);
        save();
        noteField.setText("");
        hideKeyboard();
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
    }

    // ---------- speech ----------

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is not available on this phone", Toast.LENGTH_LONG).show();
            return;
        }
        hideKeyboard();
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(listener);
        }
        listening = true;
        updateMic();
        listenOnce();
    }

    private void listenOnce() {
        if (!listening || recognizer == null) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        if (!LANG_CODES[lang].isEmpty()) {
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG_CODES[lang]);
        }
        try {
            recognizer.startListening(i);
        } catch (Exception ex) {
            listening = false;
            updateMic();
        }
    }

    private void stopListening() {
        if (!listening) return;
        listening = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
        }
        updateMic();
    }

    private void restartSoon() {
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::listenOnce, 200);
    }

    private void append(String s) {
        if (s == null) return;
        s = s.trim();
        if (s.isEmpty()) return;
        String cur = noteField.getText().toString();
        String tail = cur.trim();
        boolean newSentence = tail.isEmpty() || tail.endsWith(".") || tail.endsWith("!")
                || tail.endsWith("?");
        if (newSentence) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        String sep = cur.isEmpty() || cur.endsWith(" ") || cur.endsWith("\n") ? "" : " ";
        noteField.append(sep + s);
        noteField.setSelection(noteField.getText().length());
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int eventType, Bundle params) { }

        @Override
        public void onPartialResults(Bundle r) {
            ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l != null && !l.isEmpty()) partialText.setText(l.get(0));
        }

        @Override
        public void onResults(Bundle r) {
            ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l != null && !l.isEmpty()) append(l.get(0));
            partialText.setText("");
            if (listening) restartSoon();   // keep dictating until she taps stop
        }

        @Override
        public void onError(int error) {
            if (!listening) return;
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                case SpeechRecognizer.ERROR_CLIENT:
                    restartSoon();
                    break;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    if (recognizer != null) recognizer.destroy();
                    recognizer = SpeechRecognizer.createSpeechRecognizer(MainActivity.this);
                    recognizer.setRecognitionListener(this);
                    restartSoon();
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    listening = false;
                    updateMic();
                    Toast.makeText(MainActivity.this,
                            "No connection for speech. Type the note, or download offline speech in Google settings.",
                            Toast.LENGTH_LONG).show();
                    break;
                default:
                    listening = false;
                    updateMic();
                    Toast.makeText(MainActivity.this, "Speech stopped (" + error + ")",
                            Toast.LENGTH_SHORT).show();
            }
        }
    };

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_MIC) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                startListening();
            } else {
                Toast.makeText(this, "Microphone permission is needed to dictate", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------- Archive page ----------

    private View buildArchivePage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(28), dp(56), dp(16), dp(16));
        head.addView(text("Archive", 34, true, WHITE), new LinearLayout.LayoutParams(0, -2, 1f));
        ImageButton export = new ImageButton(this);
        export.setImageResource(R.drawable.ic_download);
        export.setImageTintList(ColorStateList.valueOf(WHITE));
        export.setBackground(null);
        export.setScaleType(ImageView.ScaleType.CENTER);
        export.setOnClickListener(v -> chooseExport());
        head.addView(export, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.addView(head);

        ScrollView sv = new ScrollView(this);
        archiveBox = new LinearLayout(this);
        archiveBox.setOrientation(LinearLayout.VERTICAL);
        archiveBox.setPadding(dp(28), 0, dp(28), dp(24));
        sv.addView(archiveBox, new ScrollView.LayoutParams(-1, -2));
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return page;
    }

    private void renderArchive() {
        archiveBox.removeAllViews();
        List<Note> sorted = new ArrayList<>(notes);
        Collections.sort(sorted, (a, b) -> Long.compare(b.id, a.id)); // newest on top

        if (sorted.isEmpty()) {
            TextView empty = text("No notes yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            archiveBox.addView(empty);
            return;
        }

        SimpleDateFormat fmt = new SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.US);
        for (Note n : sorted) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(18), 0, dp(18));

            TextView date = text(fmt.format(new Date(n.id)), 13, false, GRAY);
            item.addView(date);

            TextView body = text(n.text, 17, false, WHITE);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setLineSpacing(0, 1.2f);
            body.setPadding(0, dp(6), 0, 0);
            item.addView(body);

            // tap: show the whole note / collapse back to two lines
            item.setOnClickListener(v -> {
                boolean collapsed = body.getMaxLines() == 2;
                body.setMaxLines(collapsed ? Integer.MAX_VALUE : 2);
                body.setEllipsize(collapsed ? null : TextUtils.TruncateAt.END);
            });
            item.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Delete this note?")
                        .setPositiveButton("Delete", (d, w) -> {
                            notes.remove(n);
                            save();
                            renderArchive();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                return true;
            });
            archiveBox.addView(item);

            View l = new View(this);
            l.setBackgroundColor(LINE);
            archiveBox.addView(l, new LinearLayout.LayoutParams(-1, 1));
        }
    }

    // ---------- export ----------

    private static final int REQ_TXT = 11, REQ_PDF = 12;

    private void chooseExport() {
        if (notes.isEmpty()) {
            Toast.makeText(this, "No notes to export", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Export archive")
                .setItems(new String[]{"Text (.txt)", "PDF"}, (d, which) -> {
                    boolean pdf = which == 1;
                    String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType(pdf ? "application/pdf" : "text/plain");
                    i.putExtra(Intent.EXTRA_TITLE, "Travel Notes " + day + (pdf ? ".pdf" : ".txt"));
                    startActivityForResult(i, pdf ? REQ_PDF : REQ_TXT);
                })
                .show();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (code != REQ_TXT && code != REQ_PDF) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            if (code == REQ_TXT) writeTxt(out); else writePdf(out);
            Toast.makeText(this, "Exported", Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            Toast.makeText(this, "Export failed", Toast.LENGTH_LONG).show();
        }
    }

    private List<Note> newestFirst() {
        List<Note> sorted = new ArrayList<>(notes);
        Collections.sort(sorted, (a, b) -> Long.compare(b.id, a.id));
        return sorted;
    }

    private void writeTxt(java.io.OutputStream out) throws java.io.IOException {
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.US);
        StringBuilder sb = new StringBuilder("TRAVEL NOTES\n\n");
        for (Note n : newestFirst()) {
            sb.append(fmt.format(new Date(n.id))).append('\n')
              .append(n.text).append("\n\n—\n\n");
        }
        out.write(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void writePdf(java.io.OutputStream out) throws java.io.IOException {
        final int pageW = 595, pageH = 842, margin = 56;   // A4 in points
        final int width = pageW - 2 * margin, height = pageH - 2 * margin;
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.US);

        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        int s = sb.length();
        sb.append("Travel Notes\n\n");
        sb.setSpan(new android.text.style.AbsoluteSizeSpan(24), s, sb.length(), 0);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), s, sb.length(), 0);
        for (Note n : newestFirst()) {
            s = sb.length();
            sb.append(fmt.format(new Date(n.id))).append('\n');
            sb.setSpan(new android.text.style.AbsoluteSizeSpan(9), s, sb.length(), 0);
            sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF777777), s, sb.length(), 0);
            sb.append(n.text).append("\n\n");
        }

        android.text.TextPaint paint = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(11);
        paint.setTypeface(regular);
        android.text.StaticLayout layout = android.text.StaticLayout.Builder
                .obtain(sb, 0, sb.length(), paint, width)
                .setLineSpacing(0, 1.3f)
                .build();

        android.graphics.pdf.PdfDocument doc = new android.graphics.pdf.PdfDocument();
        int lines = layout.getLineCount(), start = 0, pageNo = 1;
        while (start < lines) {
            int top = layout.getLineTop(start);
            int end = start;
            while (end < lines && layout.getLineBottom(end) - top <= height) end++;
            if (end == start) end = start + 1;
            android.graphics.pdf.PdfDocument.Page page = doc.startPage(
                    new android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNo++).create());
            android.graphics.Canvas c = page.getCanvas();
            c.save();
            c.translate(margin, margin - top);
            c.clipRect(0, top, width, layout.getLineBottom(end - 1));
            layout.draw(c);
            c.restore();
            doc.finishPage(page);
            start = end;
        }
        doc.writeTo(out);
        doc.close();
    }

    // ---------- small UI helpers ----------

    private void loadFonts() {
        try {
            regular = Typeface.createFromAsset(getAssets(), "fonts/Syne-Regular.ttf");
            bold = Typeface.createFromAsset(getAssets(), "fonts/Syne-Bold.ttf");
        } catch (Exception ex) {
            regular = Typeface.DEFAULT;
            bold = Typeface.DEFAULT_BOLD;
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float size, boolean isBold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(isBold ? bold : regular);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s.toUpperCase(Locale.US), 12, false, GRAY);
        t.setLetterSpacing(0.12f);
        return t;
    }

    private ImageButton tabIcon(int res) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(res);
        b.setBackground(null);
        b.setScaleType(ImageView.ScaleType.CENTER);
        return b;
    }

    private View space(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    private GradientDrawable pill(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(100));
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private GradientDrawable circle(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private Button solidButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setTextColor(Color.BLACK);
        b.setTypeface(bold);
        b.setStateListAnimator(null);
        b.setBackground(pill(WHITE, 0));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
            f.clearFocus();
        }
    }
}
