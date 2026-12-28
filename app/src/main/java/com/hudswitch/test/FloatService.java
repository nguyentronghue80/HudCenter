package com.hudswitch.test;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;
import com.example.autocast.R;

/** Draggable button on the car screen: tap switches Duplicate/Extend, long press picks the HUD app. */
public class FloatService extends Service {
    private static final int HOLD_MS = 600;
    static boolean running;
    private WindowManager wm;
    private TextView bubble;
    private Hud hud;
    private final Runnable refresh = this::refresh;
    private WindowManager.LayoutParams lp;

    /** @return false if the overlay permission is missing or Android refused. */
    static boolean start(Context c) {
        if (!Settings.canDrawOverlays(c)) { Hud.get(c).log("Thiếu quyền hiển thị trên ứng dụng khác"); return false; }
        try {
            return c.startForegroundService(new Intent(c, FloatService.class)) != null;
        } catch (RuntimeException e) {
            Hud.get(c).log("LỖI bật nút nổi: " + e);
            return false;
        }
    }

    /** Brings the button back after the box boots or the app is updated. */
    public static void startAtBoot(Context c) {
        Hud hud = Hud.get(c);
        if (!hud.autoStart) hud.log("Nút nổi: tự khởi động đang tắt");
        else hud.log(start(c) ? "Đã bật nút nổi" : "KHÔNG bật được nút nổi");
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("float", "Nút nổi", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "float")
                .setSmallIcon(R.drawable.icon).setContentTitle("Nút nổi HUD đang bật").build());
        running = true;
        com.hudcenter.app.BootGuard.keepAlive(this);
        wm = getSystemService(WindowManager.class);
        hud = Hud.get(this);
        bubble = new TextView(this);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(16);
        bubble.setShadowLayer(dp(3), 0, 0, Color.BLACK);
        bubble.setGravity(Gravity.CENTER);
        bubble.setMinHeight(dp(60));
        bubble.setMinWidth(dp(120));
        bubble.setPadding(dp(16), 0, dp(16), 0);
        refresh();

        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = hud.buttonX(dp(8));
        lp.y = hud.buttonY(dp(300)); // below the speed circle's default place
        bubble.setOnClickListener(v -> toggle(hud, () -> Picker.show(FloatService.this, true)));
        bubble.setOnTouchListener(new Drag());
        try {
            wm.addView(bubble, lp);
            com.hudcenter.app.Welcome.hideDuringWelcome(bubble);
            hud.listeners.add(refresh);
            hud.changed(); // Android may restart us on its own: keep the on/off label right
        } catch (RuntimeException e) {
            bubble = null;
            hud.log("LỖI hiện nút nổi: " + e);
            stopSelf();
        }
    }

    private void refresh() {
        bubble.setText(hud.isExtend() ? "EXTEND" : "DUPLICATE");
        GradientDrawable g = new GradientDrawable();
        // See-through: only a faint tint and a thin outline; the outline colour tells the mode.
        g.setColor(Color.argb(40, 0, 0, 0));
        g.setStroke(dp(2), hud.isExtend() ? Color.argb(200, 255, 167, 38) : Color.argb(200, 77, 208, 225));
        g.setCornerRadius(dp(30));
        bubble.setBackground(g);
    }

    static void toggle(Hud hud, Runnable pick) {
        if (hud.isExtend()) hud.duplicate();
        else if (hud.hudApp == null) pick.run();
        else hud.extend(hud.hudApp);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override public void onDestroy() {
        running = false;
        hud.listeners.remove(refresh);
        Picker.close();
        if (bubble != null) wm.removeView(bubble);
        hud.changed();
        super.onDestroy();
    }

    private final class Drag implements View.OnTouchListener {
        private float downX, downY;
        private int startX, startY;
        private boolean moved;

        @Override public boolean onTouch(View v, MotionEvent e) {
            float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY();
                    startX = lp.x; startY = lp.y; moved = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.hypot(dx, dy) > ViewConfiguration.get(FloatService.this).getScaledTouchSlop()) moved = true;
                    if (moved) {
                        DisplayMetrics m = getResources().getDisplayMetrics();
                        lp.x = Math.max(0, Math.min(startX + (int) dx, m.widthPixels - v.getWidth()));
                        lp.y = Math.max(0, Math.min(startY + (int) dy, m.heightPixels - v.getHeight()));
                        wm.updateViewLayout(bubble, lp);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (moved) { hud.saveButton(lp.x, lp.y); break; }
                    // Use the event's own times: a timer would misread a quick tap as a hold when the box is busy.
                    if (e.getEventTime() - e.getDownTime() >= HOLD_MS) Picker.show(FloatService.this, true);
                    else v.performClick();
                    break;
            }
            return true;
        }
    }
}
