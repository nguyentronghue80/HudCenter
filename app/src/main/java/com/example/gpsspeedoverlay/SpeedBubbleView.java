package com.example.gpsspeedoverlay;

import android.content.Context;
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

    public SpeedBubbleView(Context context) {
        super(context);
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
        float r = Math.min(w, h) / 2f - dp(2f);
        float cx = w / 2f;
        float cy = h / 2f;

        fillPaint.setColor(transparent ? Color.argb(55, 0, 0, 0) : Color.argb(225, 0, 0, 0));
        canvas.drawCircle(cx, cy, r, fillPaint);
        canvas.drawCircle(cx, cy, r, strokePaint);

        float speedTextSize = Math.min(w, h) * 0.41f;
        float unitTextSize = Math.min(w, h) * 0.105f;
        speedPaint.setTextSize(speedTextSize);
        unitPaint.setTextSize(unitTextSize);

        Paint.FontMetrics sfm = speedPaint.getFontMetrics();
        float speedBaseline = cy - (sfm.ascent + sfm.descent) / 2f - h * 0.055f;
        canvas.drawText(speedKmh == NO_SIGNAL ? "--" : String.valueOf(speedKmh), cx, speedBaseline, speedPaint);

        Paint.FontMetrics ufm = unitPaint.getFontMetrics();
        float unitBaseline = cy + h * 0.27f - (ufm.ascent + ufm.descent) / 2f;
        canvas.drawText("km/h", cx, unitBaseline, unitPaint);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
