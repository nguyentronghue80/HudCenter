package com.example.gpsspeedoverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

public final class Prefs {
    private static final String FILE = "gps_speed_settings";
    private static final String KEY_SIZE = "bubble_size_dp";
    private static final String KEY_AUTO_START = "auto_start";
    private static final String KEY_TRANSPARENT = "transparent_bg";
    private static final String KEY_OVERLAY_ENABLED = "overlay_enabled";
    private static final String KEY_CALIBRATION = "calibration_permille";
    private static final String KEY_X = "bubble_x";
    private static final String KEY_Y = "bubble_y";
    private static final String KEY_LAST_BOOT_ACTION = "last_boot_action";
    private static final String KEY_LAST_BOOT_TIME = "last_boot_time";
    private static final String KEY_LAST_BOOT_RESULT = "last_boot_result";

    // Hieu chinh toi da +/-20%, luu theo phan nghin (50 = +5,0%).
    public static final int MAX_CALIBRATION = 200;

    private Prefs() {}

    // Dung Device Protected Storage tren Android 7+ de BootReceiver co the doc
    // cau hinh ngay ca khi LOCKED_BOOT_COMPLETED den truoc luc mo khoa thiet bi.
    private static Context storageContext(Context c) {
        return c.getApplicationContext().createDeviceProtectedStorageContext();
    }

    public static void initializeStorage(Context c) {
        Context app = c.getApplicationContext();
        Context device = app.createDeviceProtectedStorageContext();
        try {
            device.moveSharedPreferencesFrom(app, FILE);
        } catch (Exception ignored) {}
    }

    private static SharedPreferences sp(Context c) {
        return storageContext(c).getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static int getSizeDp(Context c) { return sp(c).getInt(KEY_SIZE, 120); }
    public static void setSizeDp(Context c, int value) { sp(c).edit().putInt(KEY_SIZE, value).apply(); }

    public static boolean isAutoStart(Context c) { return sp(c).getBoolean(KEY_AUTO_START, true); }
    public static void setAutoStart(Context c, boolean value) { sp(c).edit().putBoolean(KEY_AUTO_START, value).apply(); }

    public static boolean showClock(Context c) { return sp(c).getBoolean("show_clock", true); }
    public static void setShowClock(Context c, boolean value) {
        sp(c).edit().putBoolean("show_clock", value).apply();
    }

    public static boolean isTransparent(Context c) { return sp(c).getBoolean(KEY_TRANSPARENT, true); }
    public static void setTransparent(Context c, boolean value) { sp(c).edit().putBoolean(KEY_TRANSPARENT, value).apply(); }

    public static boolean isOverlayEnabled(Context c) { return sp(c).getBoolean(KEY_OVERLAY_ENABLED, true); }
    public static void setOverlayEnabled(Context c, boolean value) { sp(c).edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply(); }

    public static int getCalibration(Context c) { return sp(c).getInt(KEY_CALIBRATION, 0); }
    public static void setCalibration(Context c, int permille) {
        int value = Math.max(-MAX_CALIBRATION, Math.min(permille, MAX_CALIBRATION));
        sp(c).edit().putInt(KEY_CALIBRATION, value).apply();
    }

    public static int getX(Context c) { return sp(c).getInt(KEY_X, 20); }
    public static int getY(Context c) { return sp(c).getInt(KEY_Y, 180); }
    public static void setPosition(Context c, int x, int y) {
        sp(c).edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply();
    }

    public static void saveBootStatus(Context c, String action, String result) {
        // commit() de trang thai duoc ghi xong truoc khi BroadcastReceiver ket thuc.
        sp(c).edit()
                .putString(KEY_LAST_BOOT_ACTION, action == null ? "(khong ro)" : action)
                .putLong(KEY_LAST_BOOT_TIME, System.currentTimeMillis())
                .putString(KEY_LAST_BOOT_RESULT, result == null ? "" : result)
                .commit();
    }

    public static String getLastBootAction(Context c) { return sp(c).getString(KEY_LAST_BOOT_ACTION, ""); }
    public static long getLastBootTime(Context c) { return sp(c).getLong(KEY_LAST_BOOT_TIME, 0L); }
    public static String getLastBootResult(Context c) { return sp(c).getString(KEY_LAST_BOOT_RESULT, ""); }
}
