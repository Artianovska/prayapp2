package com.mariana.alarmplayer;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;

/** Shared styling: black background, rounded buttons. */
class Ui {
    static final int WHITE = Color.WHITE;
    static final int GRAY = 0xFF8A8A8A;
    static final int DIM = 0x55FFFFFF;

    private static android.graphics.Typeface regular, bold;

    /** Plus Jakarta Sans (regular or bold), loaded from assets; falls back to the system font. */
    static android.graphics.Typeface font(Context c, boolean isBold) {
        if (isBold && bold != null) return bold;
        if (!isBold && regular != null) return regular;
        android.graphics.Typeface t = null;
        try {
            t = new android.graphics.Typeface.Builder(c.getAssets(), "fonts/PlusJakartaSans.ttf")
                    .setFontVariationSettings("'wght' " + (isBold ? 700 : 400))
                    .setWeight(isBold ? 700 : 400)
                    .build();
        } catch (Exception ignored) { }
        if (t == null) t = isBold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT;
        if (isBold) bold = t; else regular = t;
        return t;
    }

    /** Applies Plus Jakarta Sans to every text in the view tree, keeping bold where it was bold. */
    static void applyFont(android.view.View v) {
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            android.graphics.Typeface cur = tv.getTypeface();
            tv.setTypeface(font(v.getContext(), cur != null && cur.isBold()));
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyFont(g.getChildAt(i));
        }
    }

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    static void blackWindow(Activity a) {
        a.getWindow().setStatusBarColor(Color.BLACK);
        a.getWindow().setNavigationBarColor(Color.BLACK);
        a.getWindow().getDecorView().setBackgroundColor(Color.BLACK);
    }

    static GradientDrawable pill(Context c, int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 100));
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(c, 1), stroke);
        return d;
    }

    static GradientDrawable circle(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        return d;
    }

    /** Rounded outline button with white text. */
    static Button outlineButton(Context c, String text) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(WHITE);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        b.setBackground(pill(c, Color.TRANSPARENT, 0x99FFFFFF));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(c, 28), dp(c, 14), dp(c, 28), dp(c, 14));
        return b;
    }

    /** Big white round Play/Pause button. */
    static android.widget.ImageButton playButton(Context c) {
        android.widget.ImageButton b = new android.widget.ImageButton(c);
        b.setBackground(circle(WHITE));
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setPadding(dp(c, 30), dp(c, 30), dp(c, 30), dp(c, 30));
        b.setImageTintList(android.content.res.ColorStateList.valueOf(Color.BLACK));
        b.setImageResource(R.drawable.ic_play);
        return b;
    }

    /** Small repeat toggle icon. */
    static android.widget.ImageButton repeatButton(Context c) {
        android.widget.ImageButton b = new android.widget.ImageButton(c);
        b.setImageResource(R.drawable.ic_repeat);
        b.setBackground(null);
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        return b;
    }

    static void tintRepeat(android.widget.ImageButton b, boolean on) {
        b.setImageTintList(android.content.res.ColorStateList.valueOf(on ? WHITE : DIM));
    }

    /** Bottom row: Play in the center, Repeat right next to it on the right. */
    static android.widget.LinearLayout controlsRow(Context c,
            android.widget.ImageButton play, android.widget.ImageButton repeat) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        android.view.View balance = new android.view.View(c); // keeps Play centered
        android.widget.LinearLayout.LayoutParams side =
                new android.widget.LinearLayout.LayoutParams(dp(c, 52), dp(c, 52));
        side.leftMargin = dp(c, 16);
        side.rightMargin = dp(c, 16);
        row.addView(balance, new android.widget.LinearLayout.LayoutParams(side));
        row.addView(play, new android.widget.LinearLayout.LayoutParams(dp(c, 112), dp(c, 112)));
        row.addView(repeat, side);
        return row;
    }

    /** Solid white rounded button with black text. */
    static Button solidButton(Context c, String text) {
        Button b = outlineButton(c, text);
        b.setTextColor(Color.BLACK);
        b.setTextSize(18);
        b.setBackground(pill(c, WHITE, 0));
        return b;
    }
}
