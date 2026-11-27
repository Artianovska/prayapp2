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

    /** Solid white rounded button with black text. */
    static Button solidButton(Context c, String text) {
        Button b = outlineButton(c, text);
        b.setTextColor(Color.BLACK);
        b.setTextSize(18);
        b.setBackground(pill(c, WHITE, 0));
        return b;
    }
}
