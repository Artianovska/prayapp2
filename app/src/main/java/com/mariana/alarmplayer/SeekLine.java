package com.mariana.alarmplayer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Thin seek line: 50% white track, white fill, small dot. Drag or tap to seek. */
class SeekLine extends View {
    interface Listener {
        void onSeeking(float fraction); // while the finger moves
        void onSeek(float fraction);    // when the finger is lifted
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float fraction;
    private boolean dragging;
    private Listener listener;

    SeekLine(Context c) {
        super(c);
        track.setColor(0x80FFFFFF);
        fill.setColor(0xFFFFFFFF);
    }

    void setListener(Listener l) { listener = l; }
    boolean isDragging() { return dragging; }

    void setFraction(float f) {
        fraction = Math.max(0f, Math.min(1f, f));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float dot = Ui.dp(getContext(), 5);
        float line = Ui.dp(getContext(), 2);
        float left = dot, right = getWidth() - dot;
        float cy = getHeight() / 2f;
        float x = left + (right - left) * fraction;
        canvas.drawRect(left, cy - line / 2, right, cy + line / 2, track);
        canvas.drawRect(left, cy - line / 2, x, cy + line / 2, fill);
        canvas.drawCircle(x, cy, dragging ? dot * 1.4f : dot, fill);
    }

    private float fractionAt(float x) {
        float dot = Ui.dp(getContext(), 5);
        float w = getWidth() - 2 * dot;
        return w <= 0 ? 0 : Math.max(0f, Math.min(1f, (x - dot) / w));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                setFraction(fractionAt(e.getX()));
                if (listener != null) listener.onSeeking(fraction);
                return true;
            case MotionEvent.ACTION_UP:
                dragging = false;
                setFraction(fractionAt(e.getX()));
                if (listener != null) listener.onSeek(fraction);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }
}
