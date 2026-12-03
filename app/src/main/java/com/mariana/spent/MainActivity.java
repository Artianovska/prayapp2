package com.mariana.spent;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Spent: one screen to add an expense, one screen to see them by day. */
public class MainActivity extends Activity {

    private static final int WHITE = Color.WHITE;
    private static final int GRAY = 0xFF8A8A8A;
    private static final int LINE = 0x33FFFFFF;

    private Typeface regular, bold;

    private FrameLayout content;
    private View addPage, listPage;
    private TextView tabAdd, tabList;

    private EditText amountField, noteField;
    private Button dateButton;
    private final Calendar picked = Calendar.getInstance();

    private LinearLayout listBox;
    private TextView totalValue;

    // ---------- data ----------

    static class Entry {
        long id;        // creation time, also used for ordering within a day
        long cents;
        String note;
        String day;     // yyyy-MM-dd
    }

    private final List<Entry> entries = new ArrayList<>();

    private SharedPreferences prefs() {
        return getSharedPreferences("spent", MODE_PRIVATE);
    }

    private void load() {
        entries.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("entries", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.id = o.getLong("id");
                e.cents = o.getLong("cents");
                e.note = o.optString("note", "");
                e.day = o.getString("day");
                entries.add(e);
            }
        } catch (Exception ignored) { }
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("cents", e.cents);
                o.put("note", e.note);
                o.put("day", e.day);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs().edit().putString("entries", a.toString()).apply();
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

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        View hair = new View(this);
        hair.setBackgroundColor(LINE);
        root.addView(hair, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabAdd = tab("Add");
        tabList = tab("Spent");
        tabs.addView(tabAdd, new LinearLayout.LayoutParams(0, dp(64), 1f));
        tabs.addView(tabList, new LinearLayout.LayoutParams(0, dp(64), 1f));
        root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));

        addPage = buildAddPage();
        listPage = buildListPage();
        content.addView(addPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(listPage, new FrameLayout.LayoutParams(-1, -1));

        tabAdd.setOnClickListener(v -> show(false));
        tabList.setOnClickListener(v -> show(true));

        setContentView(root);
        show(false);
    }

    private void show(boolean list) {
        hideKeyboard();
        addPage.setVisibility(list ? View.GONE : View.VISIBLE);
        listPage.setVisibility(list ? View.VISIBLE : View.GONE);
        tabAdd.setTextColor(list ? GRAY : WHITE);
        tabList.setTextColor(list ? WHITE : GRAY);
        tabAdd.setTypeface(list ? regular : bold);
        tabList.setTypeface(list ? bold : regular);
        if (list) renderList();
    }

    // ---------- Add page ----------

    private View buildAddPage() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(56), dp(28), dp(28));
        sv.addView(p, new ScrollView.LayoutParams(-1, -2));

        p.addView(title("New expense"));
        p.addView(space(40));

        p.addView(label("Amount"));
        LinearLayout amountRow = new LinearLayout(this);
        amountRow.setOrientation(LinearLayout.HORIZONTAL);
        amountRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView dollar = text("$", 44, true, GRAY);
        amountRow.addView(dollar);
        amountField = field("0", 44, true);
        amountField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountField.setKeyListener(DigitsKeyListener.getInstance("0123456789.,"));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, -2, 1f);
        alp.leftMargin = dp(6);
        amountRow.addView(amountField, alp);
        p.addView(amountRow);
        p.addView(underline());
        p.addView(space(32));

        p.addView(label("What for"));
        noteField = field("Coffee, groceries, gas…", 20, false);
        noteField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        p.addView(noteField, new LinearLayout.LayoutParams(-1, -2));
        p.addView(underline());
        p.addView(space(32));

        p.addView(label("Date"));
        dateButton = outlineButton("");
        updateDateButton();
        dateButton.setOnClickListener(v -> pickDate());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = dp(8);
        p.addView(dateButton, dlp);

        View grow = new View(this);
        p.addView(grow, new LinearLayout.LayoutParams(-1, 0, 1f));
        p.addView(space(40));

        Button add = solidButton("Add");
        add.setOnClickListener(v -> addEntry());
        p.addView(add, new LinearLayout.LayoutParams(-1, dp(60)));
        return sv;
    }

    private void pickDate() {
        hideKeyboard();
        DatePickerDialog d = new DatePickerDialog(this,
                android.R.style.Theme_Material_Dialog_Alert,
                (view, y, m, day) -> {
                    picked.set(y, m, day);
                    updateDateButton();
                },
                picked.get(Calendar.YEAR), picked.get(Calendar.MONTH),
                picked.get(Calendar.DAY_OF_MONTH));
        d.show();
    }

    private void updateDateButton() {
        String d = new SimpleDateFormat("EEE, MMM d", Locale.US).format(picked.getTime());
        dateButton.setText(isToday(picked) ? "Today · " + d : d);
    }

    private static boolean isToday(Calendar c) {
        Calendar t = Calendar.getInstance();
        return t.get(Calendar.YEAR) == c.get(Calendar.YEAR)
                && t.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR);
    }

    private void addEntry() {
        String raw = amountField.getText().toString().trim().replace(',', '.');
        long cents;
        try {
            cents = Math.round(Double.parseDouble(raw) * 100);
        } catch (Exception ex) {
            cents = 0;
        }
        if (cents <= 0) {
            Toast.makeText(this, "Enter an amount", Toast.LENGTH_SHORT).show();
            return;
        }
        Entry e = new Entry();
        e.id = System.currentTimeMillis();
        e.cents = cents;
        e.note = noteField.getText().toString().trim();
        e.day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.getTime());
        entries.add(e);
        save();

        amountField.setText("");
        noteField.setText("");
        hideKeyboard();
        Toast.makeText(this, "Added " + money(cents), Toast.LENGTH_SHORT).show();
    }

    // ---------- Spent page ----------

    private View buildListPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        TextView t = title("Spent");
        t.setPadding(dp(28), dp(56), dp(28), dp(16));
        page.addView(t);

        ScrollView sv = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(28), 0, dp(28), dp(24));
        sv.addView(listBox, new ScrollView.LayoutParams(-1, -2));
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        View hair = new View(this);
        hair.setBackgroundColor(LINE);
        page.addView(hair, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout totalRow = new LinearLayout(this);
        totalRow.setOrientation(LinearLayout.HORIZONTAL);
        totalRow.setGravity(Gravity.CENTER_VERTICAL);
        totalRow.setPadding(dp(28), dp(18), dp(28), dp(18));
        TextView tl = text("Total", 18, false, GRAY);
        totalRow.addView(tl, new LinearLayout.LayoutParams(0, -2, 1f));
        totalValue = text("$0", 30, true, WHITE);
        totalRow.addView(totalValue);
        page.addView(totalRow);
        return page;
    }

    private void renderList() {
        listBox.removeAllViews();

        List<Entry> sorted = new ArrayList<>(entries);
        Collections.sort(sorted, (a, b) -> {
            int c = b.day.compareTo(a.day);          // newest day first
            return c != 0 ? c : Long.compare(b.id, a.id); // newest entry first
        });

        Map<String, List<Entry>> byDay = new LinkedHashMap<>();
        long total = 0;
        for (Entry e : sorted) {
            List<Entry> l = byDay.get(e.day);
            if (l == null) { l = new ArrayList<>(); byDay.put(e.day, l); }
            l.add(e);
            total += e.cents;
        }
        totalValue.setText(money(total));

        if (byDay.isEmpty()) {
            TextView empty = text("Nothing yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            listBox.addView(empty);
            return;
        }

        boolean first = true;
        for (Map.Entry<String, List<Entry>> g : byDay.entrySet()) {
            long dayTotal = 0;
            for (Entry e : g.getValue()) dayTotal += e.cents;

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.BOTTOM);
            head.setPadding(0, dp(first ? 8 : 32), 0, dp(10));
            head.addView(text(dayTitle(g.getKey()), 15, true, WHITE),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(text(money(dayTotal), 15, true, WHITE));
            listBox.addView(head);

            View hl = new View(this);
            hl.setBackgroundColor(0x66FFFFFF);
            listBox.addView(hl, new LinearLayout.LayoutParams(-1, 1));

            for (Entry e : g.getValue()) listBox.addView(row(e));
            first = false;
        }
    }

    private View row(Entry e) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(14), 0, dp(14));
        TextView n = text(e.note.isEmpty() ? "—" : e.note, 17, false,
                e.note.isEmpty() ? GRAY : WHITE);
        r.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView a = text(money(e.cents), 17, false, WHITE);
        a.setPadding(dp(16), 0, 0, 0);
        r.addView(a);
        wrap.addView(r);

        View l = new View(this);
        l.setBackgroundColor(LINE);
        wrap.addView(l, new LinearLayout.LayoutParams(-1, 1));

        wrap.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Delete?")
                    .setMessage((e.note.isEmpty() ? "" : e.note + " · ") + money(e.cents))
                    .setPositiveButton("Delete", (d, w) -> {
                        entries.remove(e);
                        save();
                        renderList();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return true;
        });
        return wrap;
    }

    private static String dayTitle(String day) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Calendar c = Calendar.getInstance();
            c.setTime(in.parse(day));
            Calendar now = Calendar.getInstance();
            if (isToday(c)) return "Today";
            now.add(Calendar.DAY_OF_YEAR, -1);
            if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
                    && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) {
                return "Yesterday";
            }
            boolean sameYear = Calendar.getInstance().get(Calendar.YEAR) == c.get(Calendar.YEAR);
            return new SimpleDateFormat(sameYear ? "EEEE, MMM d" : "EEEE, MMM d, yyyy",
                    Locale.US).format(c.getTime());
        } catch (Exception ex) {
            return day;
        }
    }

    private static String money(long cents) {
        if (cents % 100 == 0) return String.format(Locale.US, "$%,d", cents / 100);
        return String.format(Locale.US, "$%,.2f", cents / 100.0);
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

    private TextView title(String s) {
        TextView t = text(s, 34, true, WHITE);
        t.setLetterSpacing(-0.01f);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s.toUpperCase(Locale.US), 12, false, GRAY);
        t.setLetterSpacing(0.12f);
        return t;
    }

    private TextView tab(String s) {
        TextView t = text(s, 16, false, GRAY);
        t.setGravity(Gravity.CENTER);
        return t;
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

    private EditText field(String hint, float size, boolean isBold) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF4A4A4A);
        e.setTextColor(WHITE);
        e.setTextSize(size);
        e.setTypeface(isBold ? bold : regular);
        e.setBackground(null);
        e.setPadding(0, dp(8), 0, dp(10));
        e.setSingleLine(true);
        return e;
    }

    private GradientDrawable pill(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(100));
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
        b.setPadding(dp(24), dp(12), dp(24), dp(12));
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
