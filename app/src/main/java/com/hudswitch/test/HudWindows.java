package com.hudswitch.test;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Event-driven foreground tracking. No screenshots or text inspection. */
public final class HudWindows {
    private final AccessibilityService service;
    private final Hud hud;
    private final Set<String> homes = new HashSet<>();
    private final HudFlow flow = new HudFlow();
    private final Runnable scan = this::inspect;
    private final Runnable settled = this::inspect;
    private long ignoreUntil;
    private boolean wasShowing;
    private boolean carWasHome;
    private boolean redirected;
    private boolean explicitHome;
    private boolean observedCar;
    private boolean enteredHome;
    private long requestedAt;

    public HudWindows(AccessibilityService service) {
        this.service = service;
        hud = Hud.get(service);
        for (String category : new String[]{Intent.CATEGORY_HOME, Intent.CATEGORY_SECONDARY_HOME}) {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo info : service.getPackageManager().queryIntentActivities(home, 0)) {
                if (info.activityInfo != null) homes.add(info.activityInfo.packageName);
            }
        }
        hud.windows = this;
        if (hud.isExtend()) started();
    }

    public void close() {
        reset();
        if (hud.windows == this) hud.windows = null;
    }

    void reset() {
        hud.main.removeCallbacks(scan);
        hud.main.removeCallbacks(settled);
        wasShowing = carWasHome = redirected = false;
        explicitHome = observedCar = enteredHome = false;
        flow.reset();
    }

    void started() {
        reset();
        ignoreUntil = SystemClock.uptimeMillis() + 850;
        hud.main.postDelayed(scan, 900);
    }

    void requestedHome() {
        explicitHome = true;
        requestedAt = SystemClock.uptimeMillis();
        hud.main.removeCallbacks(settled);
        hud.main.postDelayed(settled, Math.max(650, ignoreUntil - requestedAt + 150));
    }

    public void event(AccessibilityEvent e) {
        if (!hud.isExtend() || Build.VERSION.SDK_INT < 30) return;
        int t = e.getEventType();
        if (t != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && t != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        if (!hud.main.hasCallbacks(scan)) hud.main.postDelayed(scan, 140);
    }

    private String top(List<AccessibilityWindowInfo> windows) {
        if (windows == null) return null;
        for (AccessibilityWindowInfo w : windows) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || w.isInPictureInPictureMode()) continue;
            AccessibilityNodeInfo node = w.getRoot();
            if (node == null) continue;
            try {
                CharSequence name = node.getPackageName();
                if (name != null) return name.toString();
            } finally { node.recycle(); }
        }
        return null;
    }

    private String component(String pkg) {
        if (pkg == null || homes.contains(pkg) || pkg.equals(service.getPackageName())
                || pkg.equals("android") || pkg.equals("com.android.systemui")
                || pkg.equals("com.android.settings")) return null;
        if (pkg.equals(Hud.packageOf(hud.hudApp))) return hud.hudApp;
        Intent launcher = service.getPackageManager().getLaunchIntentForPackage(pkg);
        ComponentName c = launcher == null ? null : launcher.getComponent();
        return c == null ? null : c.flattenToString();
    }

    String front(int display) {
        if (Build.VERSION.SDK_INT < 30 || SystemClock.uptimeMillis() < ignoreUntil) return null;
        try { return component(top(service.getWindowsOnAllDisplays().get(display))); }
        catch (RuntimeException ignored) { return null; }
    }

    String carPackage() {
        if (Build.VERSION.SDK_INT < 30) return null;
        try { return top(service.getWindowsOnAllDisplays().get(Hud.CAR)); }
        catch (RuntimeException ignored) { return null; }
    }

    private void inspect() {
        long now = SystemClock.uptimeMillis();
        if (!hud.isExtend() || Build.VERSION.SDK_INT < 30 || now < ignoreUntil) return;
        try {
            int id = hud.activeDisplay();
            if (id < 0) return;
            SparseArray<List<AccessibilityWindowInfo>> all = service.getWindowsOnAllDisplays();
            String car = top(all.get(Hud.CAR));
            String projected = top(all.get(id));
            String app = component(projected);
            boolean carHome = homes.contains(car);
            boolean hudHome = homes.contains(projected);
            if (app != null) {
                wasShowing = true;
                redirected = false;
                hud.rememberFront(app);
            }
            // Some launchers send Home to the focused (secondary) display.
            if (hudHome && !carHome && wasShowing && !redirected) {
                redirected = true;
                hud.homeOnCar();
                return;
            }
            if (explicitHome && now - requestedAt >= 600) {
                explicitHome = false;
                if ((carHome || car == null) && (hudHome || projected == null)) {
                    hud.restoreAfterHome();
                    flow.restored(now);
                    carWasHome = true;
                    return;
                }
            }
            if (car == null) return;
            if (carHome && !carWasHome) {
                enteredHome = observedCar;
                if (!explicitHome) {
                    hud.main.removeCallbacks(settled);
                    hud.main.postDelayed(settled, HudFlow.SETTLE_MS + 80);
                }
            }
            observedCar = true;
            carWasHome = carHome;
            boolean lost = hudHome || ((wasShowing || enteredHome) && projected == null);
            if (flow.recover(now, carHome, !explicitHome && lost)) {
                hud.restoreAfterHome();
            }
        } catch (RuntimeException e) {
            android.util.Log.w("HudWindows", "Không đọc được trạng thái màn hình", e);
        }
    }
}
