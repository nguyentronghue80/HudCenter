package com.example.gpsspeedoverlay;

import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import androidx.core.content.ContextCompat;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

public class SpeedBubbleView extends View {
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint speedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static final int NO_SIGNAL = -1;

    private int speedKmh = NO_SIGNAL;
    private boolean transparent = true;

    private final Paint timePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private boolean clockEnabled;
    private boolean listening;
    private String timeText = "";
    private float timeY, speedY, unitY;
    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshTime(); }
    };

    public void setClockEnabled(boolean enabled) {
        if (clockEnabled == enabled) return;
        clockEnabled = enabled;
        updateListener();
        layoutText();
        invalidate();
    }

    private void refreshTime() {
        if (!clockEnabled) return;
        String value = BubbleClock.now();
        if (!value.equals(timeText)) {
            timeText = value;
            invalidate();
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateListener();
    }

    @Override protected void onDetachedFromWindow() {
        stopListening();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) refreshTime();
    }

    private void updateListener() {
        if (!clockEnabled || !isAttachedToWindow()) {
            stopListening();
            return;
        }
        if (!listening) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            ContextCompat.registerReceiver(getContext().getApplicationContext(), tick, filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            listening = true;
        }
        refreshTime();
    }

    private void stopListening() {
        if (listening) {
            getContext().getApplicationContext().unregisterReceiver(tick);
            listening = false;
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        layoutText();
    }

    private float row(Paint paint, String sample, float center, float size, float maxWidth, float maxHeight) {
        paint.setTextSize(size);
        paint.getTextBounds(sample, 0, sample.length(), bounds);
        float factor = Math.min(maxWidth / Math.max(1f, paint.measureText(sample)),
                maxHeight / Math.max(1, bounds.height()));
        if (factor < 1f) {
            paint.setTextSize(size * factor);
            paint.getTextBounds(sample, 0, sample.length(), bounds);
        }
        return center - bounds.exactCenterY();
    }

    private void layoutText() {
        float side = Math.min(getWidth(), getHeight());
        if (side <= 0) return;
        float cy = getHeight() / 2f;
        if (!clockEnabled) {
            speedPaint.setTextSize(side * .41f);
            unitPaint.setTextSize(side * .105f);
            speedY = cy - (speedPaint.ascent() + speedPaint.descent()) / 2f - side * .055f;
            unitY = cy - (unitPaint.ascent() + unitPaint.descent()) / 2f + side * .27f;
            speedPaint.clearShadowLayer();
            unitPaint.clearShadowLayer();
            return;
        }
        float span = Math.max(1f, side - 2 * Math.min(dp(3), side * .05f));
        timeY = row(timePaint, "88:88", cy - span * .289f, span * .213f, span * .60f, span * .164f);
        speedY = row(speedPaint, "888", cy + span * .018f, span * .432f, span * .813f, span * .326f);
        unitY = row(unitPaint, "km/h", cy + span * .30f, span * .129f, span * .45f, span * .116f);
        float blur = Math.max(1f, span * .026f);
        timePaint.setShadowLayer(blur, 0, 1, Color.BLACK);
        speedPaint.setShadowLayer(blur, 0, 1, Color.BLACK);
        unitPaint.setShadowLayer(blur, 0, 1, Color.BLACK);
    }

    public SpeedBubbleView(Context context) {
        super(context);
        clockEnabled = Prefs.showClock(context);
        timePaint.setTextAlign(Paint.Align.CENTER);
        timePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        timePaint.setColor(Color.rgb(116, 236, 255));
        fillPaint.setStyle(Paint.Style.FILL);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1.5f));
        strokePaint.setColor(Color.argb(170, 255, 255, 255));

        speedPaint.setColor(Color.WHITE);
        speedPaint.setTextAlign(Paint.Align.CENTER);
        speedPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        unitPaint.setColor(Color.argb(220, 255, 255, 255));
        unitPaint.setTextAlign(Paint.Align.CENTER);
        unitPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
    }

    public void setSpeedKmh(int speedKmh) {
        int next = Math.max(0, Math.min(speedKmh, 999));
        if (this.speedKmh == next) return;
        this.speedKmh = next;
        invalidate();
    }

    // Hien "--" thay cho so 0 de khong nham mat GPS voi xe dang dung yen.
    public void setNoSignal() {
        if (this.speedKmh == NO_SIGNAL) return;
        this.speedKmh = NO_SIGNAL;
        invalidate();
    }

    public void setTransparentBackground(boolean transparent) {
        if (this.transparent == transparent) return;
        this.transparent = transparent;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float r = Math.min(w, h) / 2f - Math.min(dp(2f), Math.min(w, h) * .04f);
        float cx = w / 2f;
        float cy = h / 2f;

        fillPaint.setColor(transparent ? Color.argb(55, 0, 0, 0) : Color.argb(225, 0, 0, 0));
        canvas.drawCircle(cx, cy, r, fillPaint);
        canvas.drawCircle(cx, cy, r, strokePaint);

        if (clockEnabled) canvas.drawText(timeText, cx, timeY, timePaint);
        canvas.drawText(speedKmh == NO_SIGNAL ? "--" : String.valueOf(speedKmh), cx, speedY, speedPaint);
        canvas.drawText("km/h", cx, unitY, unitPaint);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
