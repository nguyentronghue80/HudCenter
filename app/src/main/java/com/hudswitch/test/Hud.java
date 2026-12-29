package com.hudswitch.test;

import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.widget.Toast;
import com.hudcenter.app.BootGuard;
import com.hudcenter.app.Coordinator;
import com.hudcenter.app.HomeActivity;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared state and all cross-display launching. Main thread only. */
public final class Hud implements DisplayManager.DisplayListener {
    static final int CAR = Display.DEFAULT_DISPLAY;
    /** Gap between two launches so the first task move settles before the second. */
    private static final long STEP_MS = 700;

    /** Miracast can drop and return while connecting; wait until it has settled. */
    private static final long RESTORE_MS = 4000;

    /** How often to look again while the connection part is still busy. */
    private static final long WAIT_MS = 1000;
    /** Let the app settle on the HUD before the speed circle and VietMap are drawn over it. */
    private static final long OVERLAY_MS = 1500;

    private static final long RESTORE_WINDOW_MS = 10 * 60_000;
    private static final int MAX_RESTORES = 3;
    private long restoreWindow;
    private int restores;

    private static Hud instance;
    public static Hud get(Context c) {
        if (instance == null) instance = new Hud(c.getApplicationContext());
        return instance;
    }

    final Context ctx;
    final Handler main = new Handler(Looper.getMainLooper());
    final StringBuilder log = new StringBuilder();
    final List<Runnable> listeners = new ArrayList<>();
    /** Component last projected to the HUD, or null. Kept so Extend can reuse it. */
    String hudApp;
    /** False = Duplicate: nothing of ours on the HUD, so Android mirrors the car screen onto it. */
    private boolean extend;
    /** The mode the user last asked for. Unlike extend, it outlives a reboot or a lost HUD. */
    private boolean wantExtend;
    /** Go back to the last mode and app when the HUD connects. */
    boolean restore;
    /** Where the other apps' floating windows go in Extend. */
    int vietMode; // 0 auto, 1 text only, 2 full bubble, 3 limit sign
    final int[] crop = SignCrop.DEFAULTS.clone();
    boolean speedOnHud, vietmapOnHud;
    /** Show the floating button when the box boots. */
    boolean autoStart;
    /** Set once the device details are in the log. */
    boolean described;
    /** Every app sent to the HUD since the last Duplicate, oldest first. Covered ones still block mirroring. */
    private final List<String> onHud = new ArrayList<>();
    /** Components offered when picking the HUD app; empty means offer everything. */
    private final Set<String> listed = new HashSet<>();
    private int chosenDisplay = -1;
    private String preferred;
    private boolean returning;
    boolean needsRetry() { return !extend && !returning && !onHud.isEmpty(); }
    private final Runnable restoreExtend = this::restoreExtend;
    private final SharedPreferences prefs;

    private Hud(Context c) {
        ctx = c;
        prefs = c.getSharedPreferences("hud", Context.MODE_PRIVATE);
        hudApp = prefs.getString("hudApp", null);
        defaultApp = prefs.getString("defaultApp", hudApp);
        listed.addAll(prefs.getStringSet("listed", Collections.emptySet()));
        speedOnHud = prefs.getBoolean("speedOnHud", true);
        autoStart = prefs.getBoolean("autoStart", true);
        vietMode = prefs.getInt("sourceV6", SignCrop.upgrade(prefs.getInt("vietMode", 0)));
        for (int i=0;i<crop.length;i++) crop[i] = prefs.getInt("sign"+i, crop[i]);
        vietmapOnHud = prefs.getBoolean("vietmapOnHud", true);
        restore = prefs.getBoolean("restore", true);
        // Versions before 0.5 only stored "extend".
        wantExtend = prefs.getBoolean("wantExtend", prefs.getBoolean("extend", false));
        // Survives our process being killed, but not a reboot or a lost HUD.
        preferred = prefs.getString("displayKey", null);
        if (prefs.getInt("boot", -1) == bootCount()) {
            chosenDisplay = prefs.getInt("displayId", -1);
            extend = prefs.getBoolean("extend", false) && chosenDisplay >= 0;
            if (extend && hudDisplay() == null) { extend = false; chosenDisplay = -1; }
            String saved = prefs.getString("onHud", "");
            if (!saved.isEmpty()) onHud.addAll(Arrays.asList(saved.split("\n")));
        }
        c.getSystemService(DisplayManager.class).registerDisplayListener(this, main);
        scheduleRestore();
    }

    private void scheduleRestore() {
        main.removeCallbacks(restoreExtend);
        if (restore && wantExtend && !extend && (hudApp != null || defaultApp != null) && hudDisplay() != null) main.postDelayed(restoreExtend, RESTORE_MS);
    }

    private void restoreExtend() {
        if (!restore || !wantExtend || extend || (hudApp == null && defaultApp == null) || hudDisplay() == null) return;
        if (BootGuard.isSafeMode(ctx)) { log("Chế độ an toàn: không tự vào Extend"); return; }
        // HUD, then Bluetooth, then Extend: the connection part may still be tapping through Settings.
        if (Coordinator.isConnecting(ctx)) {
            main.removeCallbacks(restoreExtend);
            main.postDelayed(restoreExtend, WAIT_MS);
            return;
        }
        // A HUD that keeps dropping must not make us move apps back and forth forever.
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - restoreWindow > RESTORE_WINDOW_MS) { restoreWindow = now; restores = 0; }
        if (++restores > MAX_RESTORES) { log("HUD chập chờn: tạm ngừng tự vào Extend"); return; }
        log("Lập lại chế độ lần trước");
        resumeLast(null);
    }

    /** Opens our own screen, always on the touch display. */
    void openController() {
        launch(HomeActivity.intent(ctx, HomeActivity.TAB_DISPLAY), CAR, "HUD Center");
    }

    private int bootCount() { return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT, 0); }

    @Override public void onDisplayAdded(int id) {
        for (Display d : displays()) if (d.getDisplayId() == id) log("Kết nối thêm: " + describe(d));
        scheduleRestore();
    }

    @Override public void onDisplayChanged(int id) {
        if (!extend && id != CAR && wantExtend && !main.hasCallbacks(restoreExtend)) scheduleRestore();
    }

    @Override public void onDisplayRemoved(int id) {
        // Android moves the apps back to the car screen by itself. Keep onHud: newer versions also
        // return them when the HUD reconnects, and Duplicate must still be able to pull them off.
        if (id == chosenDisplay) {
            chosenDisplay = -1;
            if (extend) {
                if (windows != null) windows.reset();
                main.removeCallbacks(homeRetry);
                main.removeCallbacksAndMessages(this);
                extend = false;
            }
            save();
            scheduleRestore();
        }
        log("Đã ngắt màn hình ID " + id);
    }

    void log(String s) {
        log.append(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())).append("  ").append(s).append('\n');
        android.util.Log.i("HudSwitch", s);
        if (log.length() > 24000) log.delete(0, log.indexOf("\n", 6000) + 1);
        changed();
    }

    void changed() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

    /** Log plus a toast, for problems the user must see while another app is in front. */
    private void warn(String s) { log(s); Toast.makeText(ctx, s, Toast.LENGTH_LONG).show(); }

    void save() {
        store();
        syncOverlays();
    }

    private void store() {
        SharedPreferences.Editor editor = prefs.edit();
        for (int i=0;i<crop.length;i++) editor.putInt("sign"+i, crop[i]);
        editor.putInt("sourceV6", vietMode).putBoolean("speedOnHud", speedOnHud).putBoolean("autoStart", autoStart)
                .putInt("vietMode", vietMode).putBoolean("vietmapOnHud", vietmapOnHud).putBoolean("restore", restore).putBoolean("wantExtend", wantExtend)
                .putString("displayKey", preferred).putInt("displayId", chosenDisplay)
                .putString("defaultApp", defaultApp).putString("hudApp", hudApp).putBoolean("extend", extend)
                .putString("onHud", String.join("\n", onHud)).putInt("boot", bootCount()).apply();
        changed();
    }

    /** Tells the speed circle which display to draw on, and starts or stops the VietMap copy. */
    void syncOverlays() {
        Display d = extend && speedOnHud ? hudDisplay() : null;
        ctx.sendBroadcast(new Intent("com.hudswitch.action.OVERLAY_TARGET").setPackage(ctx.getPackageName())
                .putExtra("displayId", d == null ? -1 : d.getDisplayId()));
        if (VietmapMirror.instance != null) VietmapMirror.instance.sync();
    }

    boolean isListed(String component) { return listed.contains(component); }
    int listedCount() { return listed.size(); }
    void clearListed() { listed.clear(); saveListed(); }

    void setListed(String component, boolean on) {
        if (on) listed.add(component); else listed.remove(component);
        saveListed();
    }

    private void saveListed() {
        prefs.edit().putStringSet("listed", new HashSet<>(listed)).apply(); // the editor keeps the set it is given
        changed();
    }

    int buttonX(int fallback) { return prefs.getInt("buttonX", fallback); }
    int buttonY(int fallback) { return prefs.getInt("buttonY", fallback); }
    void saveButton(int x, int y) { prefs.edit().putInt("buttonX", x).putInt("buttonY", y).apply(); }

    public boolean isExtend() { return extend; }
    public boolean isAutoStart() { return autoStart; }
    public void setAutoStart(boolean on) { autoStart = on; save(); }
    public String logText() { return log.toString(); }
    HudWindows windows;
    private String defaultApp;
    int activeDisplay() { return extend ? chosenDisplay : -1; }
    static String packageOf(String app) {
        ComponentName c = app == null ? null : ComponentName.unflattenFromString(app);
        return c == null ? null : c.getPackageName();
    }

    private boolean available(String app) {
        if (packageOf(app) == null) return false;
        try {
            android.content.pm.ActivityInfo info = ctx.getPackageManager().getActivityInfo(
                    ComponentName.unflattenFromString(app), 0);
            return info.enabled && info.exported && info.applicationInfo.enabled;
        } catch (PackageManager.NameNotFoundException | SecurityException e) { return false; }
    }

    String defaultLabel() { return available(defaultApp) ? label(defaultApp) : "Chưa chọn"; }
    void setDefault(String app) {
        defaultApp = app == null ? "" : app;
        store();
        scheduleRestore();
    }

    private List<String> options() {
        return HudFlow.candidates(hudApp, defaultApp, this::available);
    }

    void resumeLast(Runnable pick) {
        if (hudDisplay() == null) { warn("Hãy kết nối HUD trước khi chuyển Extend"); return; }
        for (String app : options()) if (project(app)) return;
        if (pick != null) pick.run();
        else log("Chưa có ứng dụng HUD khả dụng");
    }

    void rememberFront(String component) {
        if (!extend || component == null || component.equals(hudApp) || !available(component)) return;
        hudApp = component;
        onHud.remove(component);
        onHud.add(component);
        store();
    }

    public void homeOnCar() {
        if (extend && windows != null) rememberFront(windows.front(chosenDisplay));
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!launch(home, CAR, "Home")) {
            warn("Box không cho mở Home trên màn hình xe");
            return;
        }
        if (extend && windows != null && android.os.Build.VERSION.SDK_INT >= 30) {
            windows.requestedHome();
        } else if (extend) {
            main.removeCallbacks(homeRetry);
            main.postDelayed(homeRetry, 650);
        }
    }

    private final Runnable homeRetry = this::restoreAfterHome;
    void restoreAfterHome() {
        if (!extend || hudDisplay() == null || !available(hudApp)) return;
        log("Home trên xe • khôi phục " + label(hudApp) + " trên HUD");
        launch(launcherIntent(hudApp), chosenDisplay, label(hudApp));
    }

    @androidx.annotation.Nullable
    public String hudAppLabel() {
        List<String> apps = options();
        return apps.isEmpty() ? null : label(apps.get(0));
    }
    public void toggle(Context activity) { FloatService.toggle(this, () -> Picker.show(activity, false)); }

    Display[] displays() { return ctx.getSystemService(DisplayManager.class).getDisplays(); }

    /** Display type is not in the public SDK: ask getType() by reflection, else parse toString(). */
    static String type(Display d) {
        try {
            int t = (Integer) Display.class.getMethod("getType").invoke(d);
            String[] names = {"UNKNOWN", "INTERNAL", "EXTERNAL", "WIFI", "OVERLAY", "VIRTUAL"};
            return t >= 0 && t < names.length ? names[t] : String.valueOf(t);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Matcher m = Pattern.compile("\\btype ([A-Z_]+)").matcher(d.toString());
            return m.find() ? m.group(1) : "?";
        }
    }

    static String describe(Display d) {
        Display.Mode m = d.getMode();
        return "ID " + d.getDisplayId() + " · " + d.getName() + " · " + m.getPhysicalWidth() + "x" + m.getPhysicalHeight() + " · loại " + type(d);
    }

    private static String key(Display d) { return type(d) + ":" + d.getName(); }

    void choose(int id) {
        if (extend && id != chosenDisplay) { warn("Hãy về Duplicate trước khi đổi HUD"); return; }
        for (Display screen : displays()) {
            if (screen.getDisplayId() != id || id == CAR || !screen.isValid()) continue;
            chosenDisplay = id;
            preferred = key(screen);
            save();
            log("Chọn màn hình ID " + id + " làm HUD");
            scheduleRestore();
            return;
        }
    }

    Display hudDisplay() {
        Display[] all = displays();
        List<DisplayRoute> routes = new ArrayList<>();
        for (Display screen : all) {
            if (screen.getDisplayId() == CAR || !screen.isValid()) continue;
            routes.add(new DisplayRoute(screen.getDisplayId(), key(screen), "WIFI".equals(type(screen))));
        }
        int selected = DisplayRoute.select(routes, chosenDisplay, preferred, extend);
        for (Display screen : all) if (screen.getDisplayId() == selected) return screen;
        return null;
    }

    String label(String component) {
        if (component == null) return "(chưa chọn)";
        try {
            PackageManager pm = ctx.getPackageManager();
            return pm.getActivityInfo(ComponentName.unflattenFromString(component), 0).loadLabel(pm).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return component;
        }
    }

    static Intent launcherIntent(String component) {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName.unflattenFromString(component))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    boolean launch(Intent i, int displayId, String name) {
        String where = displayId == CAR ? "màn hình xe" : "HUD (ID " + displayId + ")";
        try {
            boolean allowed = ctx.getSystemService(ActivityManager.class)
                    .isActivityStartAllowedOnDisplay(ctx, displayId, i);
            if (!allowed) { log("Hệ thống từ chối mở " + name + " trên " + where); return false; }
            ctx.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle());
            log("Gửi lệnh mở " + name + " → " + where);
            return true;
        } catch (RuntimeException e) {
            log("LỖI mở " + name + " → " + where + ": " + e);
            return false;
        }
    }

    /** Shows one app on the HUD; the car screen falls back to whatever was underneath it. */
    void extend(String app) {
        if (!project(app)) warn("Không đưa được " + label(app) + " lên HUD");
    }

    private boolean project(String app) {
        Display d = hudDisplay();
        if (d == null || !available(app)) return false;
        log("— EXTEND: " + label(app) + " lên HUD —");
        BootGuard.mark(ctx, "đưa " + label(app) + " lên HUD (Extend)");
        if (!launch(launcherIntent(app), d.getDisplayId(), label(app))) {
            return false;
        }
        main.removeCallbacksAndMessages(this);
        main.removeCallbacks(homeRetry);
        returning = false;
        chosenDisplay = d.getDisplayId();
        preferred = key(d);
        hudApp = app;
        extend = wantExtend = true;
        if (windows != null) windows.started();
        onHud.remove(app);
        onHud.add(app);
        store();
        Coordinator.note(ctx, "Extend: " + label(app) + " lên HUD");
        main.postDelayed(() -> {
            syncOverlays();
            if (extend && speedOnHud) Coordinator.note(ctx, "Vòng tốc độ sang HUD");
        }, this, OVERLAY_MS);
        return true;
    }

    /** Empties the HUD so Android mirrors again. The current HUD app is moved last, so it ends on top. */
    void duplicate() {
        if (returning) return;
        main.removeCallbacksAndMessages(this);
        main.removeCallbacks(restoreExtend);
        main.removeCallbacks(homeRetry);
        if (windows != null) {
            if (extend) rememberFront(windows.front(chosenDisplay));
            windows.reset();
        }
        String front = extend && available(hudApp) ? hudApp : null;
        List<String> order = HudFlow.returnOrder(onHud, front);
        log("— DUPLICATE —");
        returning = !order.isEmpty();
        extend = wantExtend = false;
        save();
        long delay = 0;
        for (String app : order) {
            main.postDelayed(() -> {
                boolean accepted = !available(app) || launch(launcherIntent(app), CAR, label(app));
                DisplayRoute.recordReturn(onHud, app, accepted);
                store();
            }, this, delay);
            delay += STEP_MS;
        }
        main.postDelayed(() -> {
            // Only retry if an earlier returned task or our own panel still covers it.
            String visible = windows == null ? null : windows.carPackage();
            if (front != null && visible != null && !visible.equals(packageOf(front))
                    && (visible.equals(ctx.getPackageName()) || order.stream().anyMatch(a -> visible.equals(packageOf(a))))) {
                if (launch(launcherIntent(front), CAR, label(front))) onHud.remove(front);
                else if (!onHud.contains(front)) onHud.add(front);
                store();
            }
            returning = false;
            if (!onHud.isEmpty()) warn("Còn " + onHud.size() + " ứng dụng chưa về màn hình xe. Bấm Duplicate để thử lại.");
            changed();
        }, this, delay);
    }

    static List<String> names(Display[] ds) {
        List<String> out = new ArrayList<>();
        for (Display d : ds) out.add(describe(d));
        return out;
    }
}
