package com.hudswitch.test;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shows a live copy of VietMap Live's floating windows on the HUD. Android will not let us move
 * another app's window to a different display, so we find it, screenshot it and redraw that part.
 * Runs inside the app's only accessibility service. Main thread only.
 */
public final class VietmapMirror {
    static VietmapMirror instance;
    /** Android 13 allows a screenshot every 333 ms; stay clear of that to keep the box cool. */
    private static final long INTERVAL_MS = 500;
    /** Anything larger is the app itself, not a floating window. */
    private static final float MAX_AREA = 0.6f;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Set<String> packages = new HashSet<>();
    private final AccessibilityService service;
    private final Hud hud;
    private CopyView view;
    private final WindowManager carWm;
    private WindowManager hudWm;
    private int shownOn = -1;
    private boolean active;
    /** A screenshot was asked for and has not come back: never queue a second one. */
    private boolean pending;
    private long askedAt;
    private static final long PENDING_LIMIT_MS = 5000;
    private String lastFound = "";

    public VietmapMirror(AccessibilityService s) {
        service = s;
        hud = Hud.get(s);
        carWm = s.getSystemService(WindowManager.class);
        instance = this;
        hud.log("Quyền Trợ năng: đã bật");
        sync();
    }

    /** The accessibility service is going away. */
    public void close() {
        if (instance == this) instance = null;
        stop();
        hud.log("Quyền Trợ năng: đã tắt");
    }

    /** Starts or stops copying to match the current mode and settings. */
    void sync() {
        Display d = hud.isExtend() && hud.vietmapOnHud ? hud.hudDisplay() : null;
        if (d == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) { stop(); return; }
        if (active && shownOn == d.getDisplayId()) return;
        stop();
        findPackages();
        Context c = service.createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        hudWm = c.getSystemService(WindowManager.class);
        view = new CopyView(c);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        lp.setFitInsetsTypes(0);
        try {
            hudWm.addView(view, lp);
        } catch (RuntimeException e) {
            view = null;
            hud.log("LỖI chiếu cửa sổ nổi: " + e);
            return;
        }
        shownOn = d.getDisplayId();
        active = true;
        lastFound = "";
        main.post(tick);
    }

    private void stop() {
        active = false;
        shownOn = -1;
        main.removeCallbacks(tick);
        if (view != null) {
            try { hudWm.removeViewImmediate(view); } catch (RuntimeException ignored) { } // HUD already gone
            view.show(null, null, null);
            view = null;
        }
    }

    private static boolean isVietmap(CharSequence s) {
        return s != null && s.toString().toLowerCase(Locale.ROOT).replace(" ", "").contains("vietmap");
    }

    private void findPackages() {
        packages.clear();
        PackageManager pm = service.getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (isVietmap(r.activityInfo.packageName) || isVietmap(r.loadLabel(pm)))
                packages.add(r.activityInfo.packageName);
    }

    private void tick() {
        if (!active) return;
        main.postDelayed(tick, INTERVAL_MS);
        Rect screen = carWm.getMaximumWindowMetrics().getBounds();
        List<Rect> found = new ArrayList<>();
        for (AccessibilityWindowInfo w : service.getWindows()) { // default display only
            AccessibilityNodeInfo root = w.getRoot();
            CharSequence pkg = root == null ? null : root.getPackageName();
            if (pkg == null ? !isVietmap(w.getTitle()) : !packages.contains(pkg.toString()) && !isVietmap(pkg)) continue;
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            if (r.intersect(screen) && r.width() * (float) r.height() < MAX_AREA * screen.width() * screen.height()) found.add(r);
        }
        report(found);
        if (found.isEmpty()) { view.show(null, null, null); return; }
        long now = android.os.SystemClock.uptimeMillis();
        if (pending && now - askedAt < PENDING_LIMIT_MS) return;
        pending = true;
        askedAt = now;
        CopyView target = view;
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.getMainExecutor(), new AccessibilityService.TakeScreenshotCallback() {
            @Override public void onSuccess(AccessibilityService.ScreenshotResult s) {
                pending = false;
                try (HardwareBuffer b = s.getHardwareBuffer()) {
                    if (active && target == view) target.show(Bitmap.wrapHardwareBuffer(b, s.getColorSpace()), found, screen);
                }
            }
            @Override public void onFailure(int code) { pending = false; } // too soon after the previous one: the next tick retries
        });
    }

    private void report(List<Rect> found) {
        StringBuilder s = new StringBuilder();
        for (Rect r : found) s.append(' ').append(r.width()).append('x').append(r.height());
        String now = found.isEmpty() ? "chưa thấy cửa sổ nổi" + (packages.isEmpty() ? " (không tìm thấy app VietMap)" : "")
                : "đang chiếu " + found.size() + " cửa sổ lên HUD:" + s;
        if (!now.equals(lastFound)) hud.log("VietMap: " + now);
        lastFound = now;
    }

    /** Draws each copied window at the same relative place and proportion as on the car screen. */
    private static final class CopyView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap shot;
        private List<Rect> parts;
        private Rect car;

        CopyView(Context c) { super(c); }

        void show(Bitmap b, List<Rect> r, Rect screen) {
            if (b == null && shot == null) return;
            Bitmap old = shot;
            shot = b;
            parts = r;
            car = screen;
            invalidate();
            // Each full-screen shot holds about 8 MB of graphics memory. Left to the garbage
            // collector they pile up, which can bring down the whole box.
            if (old != null) old.recycle();
        }

        @Override protected void onDraw(Canvas c) {
            if (shot == null) return;
            float k = Math.min(getWidth() / (float) car.width(), getHeight() / (float) car.height());
            for (Rect r : parts) {
                float w = r.width() * k, h = r.height() * k;
                float x = Math.max(0, Math.min(r.exactCenterX() / car.width() * getWidth() - w / 2, getWidth() - w));
                float y = Math.max(0, Math.min(r.exactCenterY() / car.height() * getHeight() - h / 2, getHeight() - h));
                c.drawBitmap(shot, r, new RectF(x, y, x + w, y + h), paint);
            }
        }
    }
}
