package com.mariana.spent;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.DigitsKeyListener;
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
import java.util.List;
import java.util.Locale;

/**
 * Spent.
 * Projects hold expenses. Add screen: project name on top, amount, what for, date, Add.
 * Archive: list of projects with totals -> expenses of a project grouped by day.
 */
public class MainActivity extends Activity {

    private static final int WHITE = Color.WHITE;
    private static final int GRAY = 0xFF8A8A8A;
    private static final int LINE = 0x33FFFFFF;

    private Typeface regular, bold;

    // pages
    private View createPage, addPage, archivePage, tabBar;
    private ImageButton tabAdd, tabArchive;

    // create page
    private EditText projectNameField;
    private Button createCancel;

    // add page
    private TextView projectTitle;
    private EditText amountField, noteField;
    private Button dateButton;
    private final Calendar picked = Calendar.getInstance();

    // archive page
    private TextView archiveTitle, totalValue;
    private ImageButton archiveBack;
    private LinearLayout archiveBox;
    private long openProject = -1;     // -1: showing the list of projects

    // ---------- data ----------

    static class Project { long id; String name; }
    static class Entry { long id; long project; long cents; String note; String day; }

    private final List<Project> projects = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private long current = -1;

    private SharedPreferences prefs() {
        return getSharedPreferences("spent", MODE_PRIVATE);
    }

    private void load() {
        projects.clear();
        entries.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("projects", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Project p = new Project();
                p.id = o.getLong("id");
                p.name = o.getString("name");
                projects.add(p);
            }
        } catch (Exception ignored) { }
        try {
            JSONArray a = new JSONArray(prefs().getString("entries", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.id = o.getLong("id");
                e.project = o.optLong("project", -1);
                e.cents = o.getLong("cents");
                e.note = o.optString("note", "");
                e.day = o.getString("day");
                entries.add(e);
            }
        } catch (Exception ignored) { }
        // expenses from the older version had no project: put them into one
        boolean orphans = false;
        for (Entry e : entries) if (project(e.project) == null) orphans = true;
        if (orphans) {
            Project p = new Project();
            p.id = 1;
            p.name = "My expenses";
            projects.add(p);
            for (Entry e : entries) if (project(e.project) == null) e.project = p.id;
        }
        current = prefs().getLong("current", -1);
        if (project(current) == null) current = projects.isEmpty() ? -1 : newestProjects().get(0).id;
        if (orphans) save();
    }

    private void save() {
        JSONArray pa = new JSONArray(), ea = new JSONArray();
        try {
            for (Project p : projects) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                pa.put(o);
            }
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("project", e.project);
                o.put("cents", e.cents);
                o.put("note", e.note);
                o.put("day", e.day);
                ea.put(o);
            }
        } catch (Exception ignored) { }
        prefs().edit()
                .putString("projects", pa.toString())
                .putString("entries", ea.toString())
                .putLong("current", current)
                .apply();
    }

    private Project project(long id) {
        for (Project p : projects) if (p.id == id) return p;
        return null;
    }

    private List<Project> newestProjects() {
        List<Project> l = new ArrayList<>(projects);
        Collections.sort(l, (a, b) -> Long.compare(b.id, a.id));
        return l;
    }

    /** Expenses of a project (-1 = all), newest day first, newest entry first. */
    private List<Entry> entriesOf(long projectId) {
        List<Entry> l = new ArrayList<>();
        for (Entry e : entries) if (projectId == -1 || e.project == projectId) l.add(e);
        Collections.sort(l, (a, b) -> {
            int c = b.day.compareTo(a.day);
            return c != 0 ? c : Long.compare(b.id, a.id);
        });
        return l;
    }

    private long sum(List<Entry> l) {
        long s = 0;
        for (Entry e : l) s += e.cents;
        return s;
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
        tabAdd = iconButton(R.drawable.ic_add);
        tabArchive = iconButton(R.drawable.ic_archive);
        tabs.addView(tabArchive, new LinearLayout.LayoutParams(0, dp(64), 1f));
        tabs.addView(tabAdd, new LinearLayout.LayoutParams(0, dp(64), 1f));
        bar.addView(tabs);
        tabBar = bar;
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        createPage = buildCreatePage();
        addPage = buildAddPage();
        archivePage = buildArchivePage();
        content.addView(createPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(addPage, new FrameLayout.LayoutParams(-1, -1));
        content.addView(archivePage, new FrameLayout.LayoutParams(-1, -1));

        tabAdd.setOnClickListener(v -> showAdd());
        tabArchive.setOnClickListener(v -> showArchive());

        setContentView(root);
        if (current == -1) showCreate(); else showAdd();
    }

    @Override
    public void onBackPressed() {
        if (archivePage.getVisibility() == View.VISIBLE && openProject != -1) {
            openProject = -1;
            renderArchive();
        } else if (createPage.getVisibility() == View.VISIBLE && current != -1) {
            showAdd();
        } else if (archivePage.getVisibility() == View.VISIBLE) {
            showAdd();
        } else {
            super.onBackPressed();
        }
    }

    private void showOnly(View page) {
        hideKeyboard();
        createPage.setVisibility(page == createPage ? View.VISIBLE : View.GONE);
        addPage.setVisibility(page == addPage ? View.VISIBLE : View.GONE);
        archivePage.setVisibility(page == archivePage ? View.VISIBLE : View.GONE);
        tabBar.setVisibility(page == createPage ? View.GONE : View.VISIBLE);
        tabAdd.setImageTintList(ColorStateList.valueOf(page == addPage ? WHITE : 0x66FFFFFF));
        tabArchive.setImageTintList(ColorStateList.valueOf(page == archivePage ? WHITE : 0x66FFFFFF));
    }

    private void showCreate() {
        projectNameField.setText("");
        createCancel.setVisibility(current == -1 ? View.GONE : View.VISIBLE);
        showOnly(createPage);
    }

    private void showAdd() {
        if (current == -1) { showCreate(); return; }
        Project p = project(current);
        projectTitle.setText(p != null ? p.name : "");
        showOnly(addPage);
    }

    private void showArchive() {
        openProject = -1;
        showOnly(archivePage);
        renderArchive();
    }

    // ---------- Create project page ----------

    private View buildCreatePage() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(56), dp(28), dp(28));

        p.addView(text("New project", 34, true, WHITE));
        TextView sub = text("A trip, a month, a renovation. Expenses will be kept inside it.", 15, false, GRAY);
        sub.setPadding(0, dp(10), 0, 0);
        sub.setLineSpacing(0, 1.2f);
        p.addView(sub);
        p.addView(space(48));

        p.addView(label("Project name"));
        projectNameField = new EditText(this);
        projectNameField.setHint("Puerto Rico, December");
        projectNameField.setHintTextColor(0xFF4A4A4A);
        projectNameField.setTextColor(WHITE);
        projectNameField.setTextSize(24);
        projectNameField.setTypeface(bold);
        projectNameField.setBackground(null);
        projectNameField.setSingleLine(true);
        projectNameField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        projectNameField.setPadding(0, dp(8), 0, dp(10));
        p.addView(projectNameField, new LinearLayout.LayoutParams(-1, -2));
        p.addView(underline());

        View grow = new View(this);
        p.addView(grow, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button create = solidButton("Create");
        create.setOnClickListener(v -> createProject());
        p.addView(create, new LinearLayout.LayoutParams(-1, dp(60)));

        createCancel = outlineButton("Cancel");
        createCancel.setOnClickListener(v -> showAdd());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, dp(56));
        clp.topMargin = dp(12);
        p.addView(createCancel, clp);
        return p;
    }

    private void createProject() {
        String name = projectNameField.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "Give the project a name", Toast.LENGTH_SHORT).show();
            return;
        }
        Project p = new Project();
        p.id = System.currentTimeMillis();
        p.name = name;
        projects.add(p);
        current = p.id;
        save();
        showAdd();
    }

    // ---------- Add page ----------

    private View buildAddPage() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(28), dp(48), dp(28), dp(24));
        sv.addView(p, new ScrollView.LayoutParams(-1, -2));

        // project name: tap to switch project or start a new one
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.HORIZONTAL);
        titleBox.setGravity(Gravity.CENTER_VERTICAL);
        projectTitle = text("", 30, true, WHITE);
        projectTitle.setSingleLine(true);
        projectTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(projectTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_expand);
        chevron.setImageTintList(ColorStateList.valueOf(GRAY));
        titleBox.addView(chevron, new LinearLayout.LayoutParams(dp(28), dp(28)));
        titleBox.setOnClickListener(v -> chooseProject());
        p.addView(titleBox);

        p.addView(space(40));

        p.addView(label("Amount"));
        LinearLayout amountRow = new LinearLayout(this);
        amountRow.setOrientation(LinearLayout.HORIZONTAL);
        amountRow.setGravity(Gravity.CENTER_VERTICAL);
        amountRow.addView(text("$", 44, true, GRAY));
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
        dateButton.setPadding(dp(24), dp(12), dp(24), dp(12));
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

    private void chooseProject() {
        hideKeyboard();
        List<Project> list = newestProjects();
        String[] items = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            items[i] = (list.get(i).id == current ? "●  " : "     ") + list.get(i).name;
        }
        items[list.size()] = "+  New project";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Projects")
                .setItems(items, (d, which) -> {
                    if (which == list.size()) {
                        showCreate();
                    } else {
                        current = list.get(which).id;
                        save();
                        showAdd();
                    }
                })
                .show();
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
        dateButton.setText(same(picked, Calendar.getInstance()) ? "Today · " + d : d);
    }

    private static boolean same(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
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
        e.project = current;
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
        archiveBack.setOnClickListener(v -> { openProject = -1; renderArchive(); });
        head.addView(archiveBack, new LinearLayout.LayoutParams(dp(48), dp(48)));

        archiveTitle = text("Archive", 30, true, WHITE);
        archiveTitle.setSingleLine(true);
        archiveTitle.setEllipsize(TextUtils.TruncateAt.END);
        archiveTitle.setPadding(dp(12), 0, dp(8), 0);
        head.addView(archiveTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        page.addView(head);

        ScrollView sv = new ScrollView(this);
        archiveBox = new LinearLayout(this);
        archiveBox.setOrientation(LinearLayout.VERTICAL);
        archiveBox.setPadding(dp(28), 0, dp(28), dp(24));
        sv.addView(archiveBox, new ScrollView.LayoutParams(-1, -2));
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        page.addView(hairline());
        LinearLayout totalRow = new LinearLayout(this);
        totalRow.setOrientation(LinearLayout.HORIZONTAL);
        totalRow.setGravity(Gravity.CENTER_VERTICAL);
        totalRow.setPadding(dp(28), dp(18), dp(28), dp(18));
        totalRow.addView(text("Total", 18, false, GRAY), new LinearLayout.LayoutParams(0, -2, 1f));
        totalValue = text("$0", 30, true, WHITE);
        totalRow.addView(totalValue);
        page.addView(totalRow);
        return page;
    }

    private void renderArchive() {
        archiveBox.removeAllViews();
        Project open = project(openProject);
        if (open == null) {
            openProject = -1;
            archiveBack.setVisibility(View.GONE);
            archiveTitle.setText("Archive");
            totalValue.setText(money(sum(entries)));
            renderProjects();
        } else {
            archiveBack.setVisibility(View.VISIBLE);
            archiveTitle.setText(open.name);
            List<Entry> l = entriesOf(open.id);
            totalValue.setText(money(sum(l)));
            renderEntries(l);
        }
    }

    private void renderProjects() {
        List<Project> list = newestProjects();
        if (list.isEmpty()) {
            TextView empty = text("No projects yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            archiveBox.addView(empty);
            return;
        }
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        for (Project pr : list) {
            List<Entry> es = entriesOf(pr.id);

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(0, dp(20), 0, dp(20));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(pr.name, 22, true, WHITE);
            left.addView(name);
            String meta = es.size() + (es.size() == 1 ? " expense" : " expenses");
            if (!es.isEmpty()) {
                try {
                    String first = out.format(in.parse(es.get(es.size() - 1).day));
                    String last = out.format(in.parse(es.get(0).day));
                    meta += "  ·  " + (first.equals(last) ? first : first + " – " + last);
                } catch (Exception ignored) { }
            }
            TextView m = text(meta, 13, false, GRAY);
            m.setPadding(0, dp(6), 0, 0);
            left.addView(m);
            item.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView total = text(money(sum(es)), 22, true, WHITE);
            total.setPadding(dp(16), 0, 0, 0);
            item.addView(total);

            item.setOnClickListener(v -> { openProject = pr.id; renderArchive(); });
            item.setOnLongClickListener(v -> { projectActions(pr); return true; });
            archiveBox.addView(item);
            archiveBox.addView(hairline());
        }
    }

    private void projectActions(Project pr) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(pr.name)
                .setItems(new String[]{"Rename", "Delete project and its expenses"}, (d, which) -> {
                    if (which == 0) renameProject(pr); else deleteProject(pr);
                })
                .show();
    }

    private void renameProject(Project pr) {
        EditText e = new EditText(this);
        e.setText(pr.name);
        e.setTextColor(WHITE);
        e.setSingleLine(true);
        e.setSelection(e.getText().length());
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(e);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Rename project")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (!n.isEmpty()) {
                        pr.name = n;
                        save();
                        renderArchive();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteProject(Project pr) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete “" + pr.name + "”?")
                .setMessage("All expenses of this project will be deleted too.")
                .setPositiveButton("Delete", (d, w) -> {
                    projects.remove(pr);
                    List<Entry> keep = new ArrayList<>();
                    for (Entry x : entries) if (x.project != pr.id) keep.add(x);
                    entries.clear();
                    entries.addAll(keep);
                    if (current == pr.id) {
                        current = projects.isEmpty() ? -1 : newestProjects().get(0).id;
                    }
                    save();
                    if (current == -1) showCreate(); else renderArchive();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renderEntries(List<Entry> list) {
        if (list.isEmpty()) {
            TextView empty = text("No expenses in this project yet", 18, false, GRAY);
            empty.setPadding(0, dp(24), 0, 0);
            archiveBox.addView(empty);
            return;
        }
        String lastDay = null;
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            if (!e.day.equals(lastDay)) {
                long dayTotal = 0;
                for (Entry x : list) if (x.day.equals(e.day)) dayTotal += x.cents;

                LinearLayout head = new LinearLayout(this);
                head.setOrientation(LinearLayout.HORIZONTAL);
                head.setGravity(Gravity.BOTTOM);
                head.setPadding(0, dp(lastDay == null ? 8 : 32), 0, dp(10));
                head.addView(text(dayTitle(e.day), 15, true, WHITE),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                head.addView(text(money(dayTotal), 15, true, WHITE));
                archiveBox.addView(head);
                View hl = new View(this);
                hl.setBackgroundColor(0x66FFFFFF);
                archiveBox.addView(hl, new LinearLayout.LayoutParams(-1, 1));
                lastDay = e.day;
            }
            archiveBox.addView(row(e));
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
        wrap.addView(hairline());

        wrap.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Delete?")
                    .setMessage((e.note.isEmpty() ? "" : e.note + " · ") + money(e.cents))
                    .setPositiveButton("Delete", (d, w) -> {
                        entries.remove(e);
                        save();
                        renderArchive();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return true;
        });
        return wrap;
    }

    private static String dayTitle(String day) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day));
            Calendar now = Calendar.getInstance();
            if (same(c, now)) return "Today";
            now.add(Calendar.DAY_OF_YEAR, -1);
            if (same(c, now)) return "Yesterday";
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
