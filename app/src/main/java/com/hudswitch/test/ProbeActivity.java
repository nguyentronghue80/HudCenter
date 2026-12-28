package com.hudswitch.test;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Our own window, so we can read which display Android really put it on. */
public class ProbeActivity extends Activity {
    static java.lang.ref.WeakReference<ProbeActivity> current = new java.lang.ref.WeakReference<>(null);
    private TextView text;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        current = new java.lang.ref.WeakReference<>(this);
        text = new TextView(this);
        text.setGravity(Gravity.CENTER);
        text.setTextSize(32);
        text.setTextColor(Color.WHITE);
        text.setBackgroundColor(Color.rgb(0, 110, 60));
        setContentView(text);
    }

    @Override protected void onResume() { super.onResume(); show(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); show(); }

    int displayId() { return getWindowManager().getDefaultDisplay().getDisplayId(); }

    private void show() {
        text.setText(displayId() == Hud.CAR ? "THỬ NGHIỆM\nĐang ở MÀN HÌNH XE" : "THỬ NGHIỆM\nĐang ở HUD (ID " + displayId() + ")");
    }

    @Override protected void onDestroy() {
        if (current.get() == this) current.clear();
        super.onDestroy();
    }
}
