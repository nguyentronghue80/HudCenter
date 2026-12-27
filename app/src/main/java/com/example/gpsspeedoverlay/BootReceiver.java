package com.example.gpsspeedoverlay;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? "(null)" : intent.getAction();

        // Ghi lai tung lan receiver thuc su duoc Android/firmware goi.
        // Muc nay rat huu ich de phan biet loi code voi firmware chan BOOT_COMPLETED.
        Prefs.saveBootStatus(context, action, "Đã nhận sự kiện khởi động; đang kiểm tra điều kiện...");

        if (!Prefs.isAutoStart(context)) {
            Prefs.saveBootStatus(context, action, "Bỏ qua: tùy chọn Khởi động cùng thiết bị đang tắt.");
            return;
        }
        if (!Prefs.isOverlayEnabled(context)) {
            Prefs.saveBootStatus(context, action, "Bỏ qua: đồng hồ tốc độ đang bị ẩn.");
            return;
        }
        if (!Settings.canDrawOverlays(context)) {
            Prefs.saveBootStatus(context, action, "Không thể khởi động: chưa có quyền hiển thị trên ứng dụng khác.");
            return;
        }
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Prefs.saveBootStatus(context, action, "Không thể khởi động: chưa có quyền GPS chính xác.");
            return;
        }

        // De GPS co du lieu khi Activity khong hien tren man hinh, Android 10+ can
        // ACCESS_BACKGROUND_LOCATION. Ban cu se return im lang o day, nen nguoi dung
        // de nham la BOOT_COMPLETED khong hoat dong.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Prefs.saveBootStatus(context, action,
                    "Không thể tự khởi động GPS: cần quyền vị trí Cho phép mọi lúc.");
            return;
        }

        Intent service = new Intent(context, SpeedOverlayService.class);
        try {
            // null = he thong khong tim thay dich vu (khong nem exception).
            boolean started = context.startForegroundService(service) != null;
            Prefs.saveBootStatus(context, action, started
                    ? "Thành công: đã yêu cầu khởi động dịch vụ GPS."
                    : "Thất bại: hệ thống không khởi động được dịch vụ GPS.");
        } catch (Exception e) {
            Prefs.saveBootStatus(context, action,
                    "Thất bại khi khởi động dịch vụ: " + e.getClass().getSimpleName());
        }
    }
}
