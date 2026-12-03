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
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Travel Notes.
 * Trips (projects) hold notes. Record screen: current trip name on top, dictate or type, Save.
 * Archive: list of trips -> notes of a trip grouped by day, with time.
 */
public class MainActivity extends Activity {

    private static final int WHITE = Color.WHITE;
    private static final int GRAY = 0xFF8A8A8A;
    private static final int LINE = 0x33FFFFFF;
    private static final int REQ_MIC = 7, REQ_TXT = 11, REQ_PDF = 12, REQ_SPEECH = 21;

    private static final String[] LANG_CODES = {"en-US", "ru-RU", "uk-UA"};
    private static final String[] LANG_LABELS = {"EN", "RU", "UA"};
    private static final String[] LANG_NAMES = {"English", "Русский", "Українська"};

    private Typeface regular, bold;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // pages
    private View createPage, recordPage, archivePage, tabBar;
    private ImageButton tabRecord, tabArchive;

    // create page
    private EditText tripNameField;
    private Button createCancel;

    // record page
    private TextView tripTitle, statusText, partialText, langToggle;
    private ImageButton micButton;
    private EditText noteField;

    // archive page
    private TextView archiveTitle;
    private ImageButton archiveBack;
    private LinearLayout archiveBox;
    private long openTripId = -1;      // -1: showing the list of trips

    // speech
    private SpeechRecognizer recognizer;
    private boolean recognizerOnDevice = false;  // true: on-device model (RU/UA inside the app)
    private boolean dialogMode = false;          // true: Google's speech window is in use
    private boolean listening = false;
    private int lang = 0;

    // export: which trip to export (-1 = all)
    private long exportTripId = -1;

    // ---------- data ----------

    static class Trip { long id; String name; }
    static class Note { long id; long trip; String text; }

    private final List<Trip> trips = new ArrayList<>();
    private final List<Note> notes = new ArrayList<>();
    private long currentTrip = -1;

    private SharedPreferences prefs() {
        return getSharedPreferences("notes", MODE_PRIVATE);
    }

    private void load() {
        trips.clear();
        notes.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("trips", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Trip t = new Trip();
                t.id = o.getLong("id");
                t.name = o.getString("name");
                trips.add(t);
            }
        } catch (Exception ignored) { }
        try {
            JSONArray a = new JSONArray(prefs().getString("notes", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Note n = new Note();
                n.id = o.getLong("id");
                n.trip = o.optLong("trip", -1);
                n.text = o.getString("text");
                notes.add(n);
            }
        } catch (Exception ignored) { }
        // notes from the older version had no trip: put them into one
        boolean orphans = false;
        for (Note n : notes) if (trip(n.trip) == null) orphans = true;
        if (orphans) {
            Trip t = new Trip();
            t.id = 1;
            t.name = "My notes";
            trips.add(t);
            for (Note n : notes) if (trip(n.trip) == null) n.trip = t.id;
        }
        lang = prefs().getInt("lang2", 0);
        if (lang < 0 || lang >= LANG_CODES.length) lang = 0;
        currentTrip = prefs().getLong("current", -1);
        if (trip(currentTrip) == null) currentTrip = trips.isEmpty() ? -1 : newestTrips().get(0).id;
        if (orphans) save();
    }

    private void save() {
        JSONArray ta = new JSONArray(), na = new JSONArray();
        try {
            for (Trip t : trips) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("name", t.name);
                ta.put(o);
            }
            for (Note n : notes) {
                JSONObject o = new JSONObject();
                o.put("id", n.id);
                o.put("trip", n.trip);
                o.put("text", n.text);
                na.put(o);
            }
        } catch (Exception ignored) { }
        prefs().edit()
                .putString("trips", ta.toString())
                .putString("notes", na.toString())
                .putInt("lang2", lang)
                .putLong("current", currentTrip)
                .apply();
    }

    private Trip trip(long id) {
        for (Trip t : trips) if (t.id == id) return t;
        return null;
    }

    private List<Trip> newestTrips() {
        List<Trip> l = new ArrayList<>(trips);
        Collections.sort(l, (a, b) -> Long.compare(b.id, a.id));
        return l;
    }

    private List<Note> notesOf(long tripId) {
        List<Note> l = new ArrayList<>();
        for (Note n : notes) if (tripId == -1 || n.trip == tripId) l.add(n);
        Collections.sort(l, (a, b) -> Long.compare(b.id, a.id)); // newest first
        return l;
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

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        View hair = new View(this);
        hair.setBackgroundColor(LINE);
        bar.addView(hair, new LinearLayout.LayoutParams(-1, 1));
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabRecord = iconButton(R.drawable.ic_mic);
        tabArchive = iconButton(R.drawable.ic_archive);
        tabs.addView(tabArchive, new LinearLayout.LayoutParams(0, dp(64), 1f));
        tabs.addView(tabRecord, new LinearLayout.LayoutParams(0, dp(64), 1f));
        bar.addView(tabs);
        tabBar = bar;
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        createPage = buildCreatePage();
        recordPage = buildRecordPage();
        archivePage = buildArchivePage();
        content.addView(createPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(recordPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(archivePage, new FrameLayout.LayoutParams(-1, -1));

        tabRecord.setOnClickListener(v -> showRecord());
        tabArchive.setOnClickListener(v -> showArchive());

        setContentView(root);
        if (currentTrip == -1) showCreate(); else showRecord();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!dialogMode) stopListening();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.destroy();
    }

    @Override
    public void onBackPressed() {
        if (archivePage.getVisibility() == View.VISIBLE && openTripId != -1) {
            openTripId = -1;
            renderArchive();
        } else if (createPage.getVisibility() == View.VISIBLE && currentTrip != -1) {
            showRecord();
        } else if (archivePage.getVisibility() == View.VISIBLE) {
            showRecord();
        } else {
            super.onBackPressed();
        }
    }

    private void showOnly(View page) {
        hideKeyboard();
        if (page != recordPage) stopListening();
        createPage.setVisibility(page == createPage ? View.VISIBLE : View.GONE);
        recordPage.setVisibility(page == recordPage ? View.VISIBLE : View.GONE);
        archivePage.setVisibility(page == archivePage ? View.VISIBLE : View.GONE);
        tabBar.setVisibility(page == createPage ? View.GONE : View.VISIBLE);
        tabRecord.setImageTintList(ColorStateList.valueOf(page == recordPage ? WHITE : 0x66FFFFFF));
        tabArchive.setImageTintList(ColorStateList.valueOf(page == archivePage ? WHITE : 0x66FFFFFF));
    }

    private void showCreate() {
        tripNameField.setText("");
        createCancel.setVisibility(currentTrip == -1 ? View.GONE : View.VISIBLE);
        showOnly(createPage);
    }

    private void showRecord() {
        if (currentTrip == -1) { showCreate(); return; }
        Trip t = trip(currentTrip);
        tripTitle.setText(t != null ? t.name : "");
        showOnly(recordPage);
    }

    private void showArchive() {
        openTripId = -1;
        showOnly(archivePage);
        renderArchive();
    }

    // ---------- Create trip page ----------

    private View buildCreatePage() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(56), dp(28), dp(28));

        p.addView(text("New trip", 34, true, WHITE));
        TextView sub = text("Name the journey. Your notes will be kept inside it.", 15, false, GRAY);
        sub.setPadding(0, dp(10), 0, 0);
        sub.setLineSpacing(0, 1.2f);
        p.addView(sub);
        p.addView(space(48));

        p.addView(label("Trip name"));
        tripNameField = new EditText(this);
        tripNameField.setHint("Puerto Rico, December");
        tripNameField.setHintTextColor(0xFF4A4A4A);
        tripNameField.setTextColor(WHITE);
        tripNameField.setTextSize(24);
        tripNameField.setTypeface(bold);
        tripNameField.setBackground(null);
        tripNameField.setSingleLine(true);
        tripNameField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        tripNameField.setPadding(0, dp(8), 0, dp(10));
        p.addView(tripNameField, new LinearLayout.LayoutParams(-1, -2));
        p.addView(underline());

        View grow = new View(this);
        p.addView(grow, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button create = solidButton("Create");
        create.setOnClickListener(v -> createTrip());
        p.addView(create, new LinearLayout.LayoutParams(-1, dp(60)));

        createCancel = outlineButton("Cancel");
        createCancel.setOnClickListener(v -> showRecord());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(56));
        clp.topMargin = dp(12);
        p.addView(createCancel, clp);
        return p;
    }

    private void createTrip() {
        String name = tripNameField.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "Give the trip a name", Toast.LENGTH_SHORT).show();
            return;
        }
        Trip t = new Trip();
        t.id = System.currentTimeMillis();
        t.name = name;
        trips.add(t);
        currentTrip = t.id;
        save();
        showRecord();
    }

    // ---------- Record page ----------

    private View buildRecordPage() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(48), dp(28), dp(24));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        // trip name: tap to switch trip or start a new one
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.HORIZONTAL);
        titleBox.setGravity(Gravity.CENTER_VERTICAL);
        tripTitle = text("", 30, true, WHITE);
        tripTitle.setSingleLine(true);
        tripTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(tripTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_expand);
        chevron.setImageTintList(ColorStateList.valueOf(GRAY));
        titleBox.addView(chevron, new LinearLayout.LayoutParams(dp(28), dp(28)));
        titleBox.setOnClickListener(v -> chooseTrip());
        top.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1f));

        langToggle = text(LANG_LABELS[lang], 14, false, WHITE);
        langToggle.setGravity(Gravity.CENTER);
        langToggle.setBackground(pill(Color.TRANSPARENT, 0x66FFFFFF));
        langToggle.setPadding(dp(14), dp(6), dp(14), dp(6));
        langToggle.setOnClickListener(v -> chooseLanguage());
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.leftMargin = dp(12);
        top.addView(langToggle, llp);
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
        p.addView(underline());

        p.addView(space(20));
        Button saveBtn = solidButton("Save");
        saveBtn.setOnClickListener(v -> saveNote());
        p.addView(saveBtn, new LinearLayout.LayoutParams(-1, dp(60)));

        updateMic();
        return p;
    }

    private void chooseTrip() {
        stopListening();
        List<Trip> list = newestTrips();
        String[] items = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            items[i] = (list.get(i).id == currentTrip ? "●  " : "     ") + list.get(i).name;
        }
        items[list.size()] = "+  New trip";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Trips")
                .setItems(items, (d, which) -> {
                    if (which == list.size()) {
                        showCreate();
                    } else {
                        currentTrip = list.get(which).id;
                        save();
                        showRecord();
                    }
                })
                .show();
    }

    private void chooseLanguage() {
        String[] items = new String[LANG_NAMES.length];
        for (int i = 0; i < items.length; i++) {
            items[i] = (i == lang ? "●  " : "     ") + LANG_NAMES[i];
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Dictation language")
                .setItems(items, (d, which) -> {
                    boolean was = listening;
                    stopListening();
                    lang = which;
                    langToggle.setText(LANG_LABELS[lang]);
                    save();
                    if (was) startListening();
                })
                .show();
    }

    /** Prefer Google's speech service: it knows Russian and Ukrainian, not only English. */
    private SpeechRecognizer makeRecognizer() {
        android.content.ComponentName google = new android.content.ComponentName(
                "com.google.android.googlequicksearchbox",
                "com.google.android.voicesearch.serviceapi.GoogleRecognitionService");
        try {
            getPackageManager().getServiceInfo(google, 0);
            return SpeechRecognizer.createSpeechRecognizer(this, google);
        } catch (Exception ex) {
            return SpeechRecognizer.createSpeechRecognizer(this);
        }
    }

    private void updateMic() {
        if (listening) {
            micButton.setBackground(circle(WHITE, 0));
            micButton.setImageResource(R.drawable.ic_stop);
            micButton.setImageTintList(ColorStateList.valueOf(Color.BLACK));
            statusText.setText((recognizerOnDevice ? "Listening · on phone" : "Listening")
                    + "…  tap to stop");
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
        n.trip = currentTrip;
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
        if (lang == 0) {
            startInApp(false);
        } else {
            boolean device = android.os.Build.VERSION.SDK_INT >= 31
                    && SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
            startInApp(device);
        }
    }

    /** Continuous dictation inside the app, with the network service or the on-device model. */
    private void startInApp(boolean onDevice) {
        dialogMode = false;
        if (recognizer == null || recognizerOnDevice != onDevice) {
            if (recognizer != null) recognizer.destroy();
            recognizer = onDevice && android.os.Build.VERSION.SDK_INT >= 31
                    ? SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                    : makeRecognizer();
            recognizerOnDevice = onDevice;
            recognizer.setRecognitionListener(listener);
        }
        listening = true;
        updateMic();
        listenOnce();
    }

    /**
     * RU / UA: use the phone's own speech model for that language, inside the app.
     * If the model is missing, ask the phone to download it and use Google's window meanwhile.
     */
    private void startOnDeviceOrFallback() {
        if (android.os.Build.VERSION.SDK_INT < 33
                || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            dialogDictation();
            return;
        }
        final String code = LANG_CODES[lang];
        final String prefix = code.substring(0, 2);
        final Intent probe = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        probe.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        probe.putExtra(RecognizerIntent.EXTRA_LANGUAGE, code);
        final SpeechRecognizer checker = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
        statusText.setText("Checking " + LANG_NAMES[lang] + " model…");
        checker.checkRecognitionSupport(probe, getMainExecutor(),
                new android.speech.RecognitionSupportCallback() {
                    @Override
                    public void onSupportResult(android.speech.RecognitionSupport sup) {
                        checker.destroy();
                        if (has(sup.getInstalledOnDeviceLanguages(), prefix)) {
                            startInApp(true);
                        } else if (has(sup.getPendingOnDeviceLanguages(), prefix)) {
                            Toast.makeText(MainActivity.this, LANG_NAMES[lang]
                                    + " model is still downloading. Using Google window for now.",
                                    Toast.LENGTH_LONG).show();
                            dialogDictation();
                        } else if (has(sup.getSupportedOnDeviceLanguages(), prefix)) {
                            try {
                                SpeechRecognizer dl = SpeechRecognizer.createOnDeviceSpeechRecognizer(MainActivity.this);
                                dl.triggerModelDownload(probe);
                                handler.postDelayed(dl::destroy, 5000);
                            } catch (Exception ignored) { }
                            Toast.makeText(MainActivity.this, "Downloading " + LANG_NAMES[lang]
                                    + " model to the phone. After that dictation works inside the app. "
                                    + "Using Google window for now.", Toast.LENGTH_LONG).show();
                            dialogDictation();
                        } else {
                            Toast.makeText(MainActivity.this, "This phone has no built-in "
                                    + LANG_NAMES[lang] + " model. Using Google window.",
                                    Toast.LENGTH_LONG).show();
                            dialogDictation();
                        }
                    }

                    @Override
                    public void onError(int error) {
                        checker.destroy();
                        dialogDictation();
                    }
                });
    }

    private static boolean has(List<String> langs, String prefix) {
        if (langs == null) return false;
        for (String l : langs) {
            if (l != null && l.toLowerCase(Locale.US).startsWith(prefix)) return true;
        }
        return false;
    }

    /** Russian / Ukrainian: Google's own speech window honours the language reliably. */
    private void dialogDictation() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG_CODES[lang]);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANG_CODES[lang]);
        i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, lang == 1 ? "Говорите…" : "Говоріть…");
        try {
            dialogMode = true;
            startActivityForResult(i, REQ_SPEECH);
            listening = true;
            updateMic();
        } catch (Exception ex) {
            listening = false;
            updateMic();
            Toast.makeText(this, "Google speech is not available. Update the Google app.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void listenOnce() {
        if (!listening || recognizer == null) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG_CODES[lang]);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANG_CODES[lang]);
        i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true);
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
                    recognizer = recognizerOnDevice && android.os.Build.VERSION.SDK_INT >= 31
                            ? SpeechRecognizer.createOnDeviceSpeechRecognizer(MainActivity.this)
                            : makeRecognizer();
                    recognizer.setRecognitionListener(this);
                    restartSoon();
                    break;
                case 12: // ERROR_LANGUAGE_NOT_SUPPORTED
                case 13: // ERROR_LANGUAGE_UNAVAILABLE
                    if (recognizerOnDevice) {   // on-device model refused: try Google service in-app
                        Toast.makeText(MainActivity.this, "Phone model said " + error
                                + " for " + LANG_NAMES[lang] + ". Trying Google service…",
                                Toast.LENGTH_LONG).show();
                        try { recognizer.cancel(); } catch (Exception ignored) { }
                        startInApp(false);
                        break;
                    }
                    listening = false;
                    updateMic();
                    Toast.makeText(MainActivity.this,
                            LANG_NAMES[lang] + " speech is not ready on this phone. Connect to the internet, "
                                    + "or download it: Settings → Google → Voice → Offline speech recognition.",
                            Toast.LENGTH_LONG).show();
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
        head.setPadding(dp(16), dp(48), dp(16), dp(16));

        archiveBack = iconButton(R.drawable.ic_back);
        archiveBack.setImageTintList(ColorStateList.valueOf(WHITE));
        archiveBack.setOnClickListener(v -> { openTripId = -1; renderArchive(); });
        head.addView(archiveBack, new LinearLayout.LayoutParams(dp(48), dp(48)));

        archiveTitle = text("Archive", 30, true, WHITE);
        archiveTitle.setSingleLine(true);
        archiveTitle.setEllipsize(TextUtils.TruncateAt.END);
        archiveTitle.setPadding(dp(12), 0, dp(8), 0);
        head.addView(archiveTitle, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageButton export = iconButton(R.drawable.ic_download);
        export.setImageTintList(ColorStateList.valueOf(WHITE));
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
        Trip open = trip(openTripId);
        if (open == null) {
            openTripId = -1;
            archiveBack.setVisibility(View.GONE);
            archiveTitle.setPadding(dp(12), 0, dp(8), 0);
            archiveTitle.setText("Archive");
            renderTrips();
        } else {
            archiveBack.setVisibility(View.VISIBLE);
            archiveTitle.setText(open.name);
            renderNotes(open.id);
        }
    }

    private void renderTrips() {
        List<Trip> list = newestTrips();
        if (list.isEmpty()) {
            TextView empty = text("No trips yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            archiveBox.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        for (Trip t : list) {
            List<Note> ns = notesOf(t.id);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(0, dp(20), 0, dp(20));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(text(t.name, 22, true, WHITE));
            String meta;
            if (ns.isEmpty()) {
                meta = "No notes yet";
            } else {
                String first = fmt.format(new Date(ns.get(ns.size() - 1).id));
                String last = fmt.format(new Date(ns.get(0).id));
                meta = first.equals(last) ? first : first + " – " + last;
            }
            TextView m = text(meta, 13, false, GRAY);
            m.setPadding(0, dp(6), 0, 0);
            left.addView(m);
            item.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            right.setPadding(dp(16), 0, 0, 0);
            right.addView(text(String.valueOf(ns.size()), 22, true, WHITE));
            right.addView(text(ns.size() == 1 ? "note" : "notes", 13, false, GRAY));
            item.addView(right);

            item.setOnClickListener(v -> { openTripId = t.id; renderArchive(); });
            item.setOnLongClickListener(v -> { tripActions(t); return true; });
            archiveBox.addView(item);
            archiveBox.addView(hairline());
        }
    }

    private void tripActions(Trip t) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(t.name)
                .setItems(new String[]{"Rename", "Delete trip and its notes"}, (d, which) -> {
                    if (which == 0) renameTrip(t); else deleteTrip(t);
                })
                .show();
    }

    private void renameTrip(Trip t) {
        EditText e = new EditText(this);
        e.setText(t.name);
        e.setTextColor(WHITE);
        e.setSingleLine(true);
        e.setSelection(e.getText().length());
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(e);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Rename trip")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (!n.isEmpty()) {
                        t.name = n;
                        save();
                        renderArchive();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteTrip(Trip t) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete “" + t.name + "”?")
                .setMessage("All notes of this trip will be deleted too.")
                .setPositiveButton("Delete", (d, w) -> {
                    trips.remove(t);
                    List<Note> keep = new ArrayList<>();
                    for (Note n : notes) if (n.trip != t.id) keep.add(n);
                    notes.clear();
                    notes.addAll(keep);
                    if (currentTrip == t.id) {
                        currentTrip = trips.isEmpty() ? -1 : newestTrips().get(0).id;
                    }
                    save();
                    if (currentTrip == -1) showCreate(); else renderArchive();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renderNotes(long tripId) {
        List<Note> list = notesOf(tripId);
        if (list.isEmpty()) {
            TextView empty = text("No notes in this trip yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            archiveBox.addView(empty);
            return;
        }
        SimpleDateFormat time = new SimpleDateFormat("h:mm a", Locale.US);
        String lastDay = null;
        for (Note n : list) {
            String day = dayTitle(n.id);
            if (!day.equals(lastDay)) {
                TextView h = text(day, 15, true, WHITE);
                h.setPadding(0, dp(lastDay == null ? 8 : 32), 0, dp(10));
                archiveBox.addView(h);
                View hl = new View(this);
                hl.setBackgroundColor(0x66FFFFFF);
                archiveBox.addView(hl, new LinearLayout.LayoutParams(-1, 1));
                lastDay = day;
            }

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(16), 0, dp(16));

            item.addView(text(time.format(new Date(n.id)), 13, false, GRAY));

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
            item.setOnLongClickListener(v -> { noteActions(n); return true; });
            archiveBox.addView(item);
            archiveBox.addView(hairline());
        }
    }

    private void noteActions(Note n) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setItems(new String[]{"Edit", "Delete"}, (d, which) -> {
                    if (which == 0) editNote(n); else deleteNote(n);
                })
                .show();
    }

    private void editNote(Note n) {
        EditText e = new EditText(this);
        e.setText(n.text);
        e.setTextColor(WHITE);
        e.setTextSize(17);
        e.setTypeface(regular);
        e.setLineSpacing(0, 1.2f);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setSingleLine(false);
        e.setMinLines(4);
        e.setMaxLines(14);
        e.setVerticalScrollBarEnabled(true);
        e.setSelection(e.getText().length());
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Edit note")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String t = e.getText().toString().trim();
                    if (t.isEmpty()) {
                        Toast.makeText(this, "Note is empty — not saved", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    n.text = t;
                    save();
                    renderArchive();
                })
                .setNegativeButton("Cancel", null)
                .create();
        dlg.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
        e.requestFocus();
    }

    private void deleteNote(Note n) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete this note?")
                .setPositiveButton("Delete", (d, w) -> {
                    notes.remove(n);
                    save();
                    renderArchive();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String dayTitle(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        Calendar now = Calendar.getInstance();
        if (same(c, now)) return "Today";
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (same(c, now)) return "Yesterday";
        boolean sameYear = Calendar.getInstance().get(Calendar.YEAR) == c.get(Calendar.YEAR);
        return new SimpleDateFormat(sameYear ? "EEEE, MMM d" : "EEEE, MMM d, yyyy", Locale.US)
                .format(c.getTime());
    }

    private static boolean same(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    // ---------- export ----------

    private void chooseExport() {
        exportTripId = openTripId;   // inside a trip: that trip; on the list: everything
        if (notesOf(exportTripId).isEmpty()) {
            Toast.makeText(this, "No notes to export", Toast.LENGTH_SHORT).show();
            return;
        }
        Trip t = trip(exportTripId);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(t == null ? "Export all trips" : "Export “" + t.name + "”")
                .setItems(new String[]{"Text (.txt)", "PDF"}, (d, which) -> {
                    boolean pdf = which == 1;
                    String base = t == null
                            ? "Travel Notes " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date())
                            : t.name.replaceAll("[\\\\/:*?\"<>|]", " ").trim();
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType(pdf ? "application/pdf" : "text/plain");
                    i.putExtra(Intent.EXTRA_TITLE, base + (pdf ? ".pdf" : ".txt"));
                    startActivityForResult(i, pdf ? REQ_PDF : REQ_TXT);
                })
                .show();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_SPEECH) {
            ArrayList<String> l = data == null ? null
                    : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            boolean got = result == RESULT_OK && l != null && !l.isEmpty();
            if (got) append(l.get(0));
            if (got && listening && lang != 0) {
                handler.postDelayed(this::dialogDictation, 250);  // next phrase
            } else {
                listening = false;
                dialogMode = false;
                updateMic();
            }
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (code != REQ_TXT && code != REQ_PDF) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            if (code == REQ_TXT) writeTxt(out); else writePdf(out);
            Toast.makeText(this, "Exported", Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            Toast.makeText(this, "Export failed", Toast.LENGTH_LONG).show();
        }
    }

    /** Trips to export, newest first. */
    private List<Trip> exportTrips() {
        List<Trip> l = new ArrayList<>();
        Trip one = trip(exportTripId);
        if (one != null) l.add(one); else l.addAll(newestTrips());
        return l;
    }

    private void writeTxt(java.io.OutputStream out) throws java.io.IOException {
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.US);
        StringBuilder sb = new StringBuilder();
        for (Trip t : exportTrips()) {
            List<Note> ns = notesOf(t.id);
            if (ns.isEmpty()) continue;
            sb.append(t.name.toUpperCase(Locale.getDefault())).append("\n\n");
            for (Note n : ns) {
                sb.append(fmt.format(new Date(n.id))).append('\n').append(n.text).append("\n\n");
            }
            sb.append("————————\n\n");
        }
        out.write(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void writePdf(java.io.OutputStream out) throws java.io.IOException {
        final int pageW = 595, pageH = 842, margin = 56;   // A4 in points
        final int width = pageW - 2 * margin, height = pageH - 2 * margin;
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.US);

        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (Trip t : exportTrips()) {
            List<Note> ns = notesOf(t.id);
            if (ns.isEmpty()) continue;
            int s = sb.length();
            sb.append(t.name).append("\n\n");
            sb.setSpan(new android.text.style.AbsoluteSizeSpan(22), s, sb.length(), 0);
            sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), s, sb.length(), 0);
            for (Note n : ns) {
                s = sb.length();
                sb.append(fmt.format(new Date(n.id))).append('\n');
                sb.setSpan(new android.text.style.AbsoluteSizeSpan(9), s, sb.length(), 0);
                sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF777777), s, sb.length(), 0);
                sb.append(n.text).append("\n\n");
            }
            sb.append("\n");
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

    private ImageButton iconButton(int res) {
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

    private View underline() {
        View v = new View(this);
        v.setBackgroundColor(0x55FFFFFF);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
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

    private Button outlineButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(WHITE);
        b.setTypeface(regular);
        b.setStateListAnimator(null);
        b.setBackground(pill(Color.TRANSPARENT, 0x99FFFFFF));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private Button solidButton(String s) {
        Button b = outlineButton(s);
        b.setTextColor(Color.BLACK);
        b.setTextSize(18);
        b.setTypeface(bold);
        b.setBackground(pill(WHITE, 0));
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
