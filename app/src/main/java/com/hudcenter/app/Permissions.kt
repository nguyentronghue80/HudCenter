package com.hudcenter.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.example.autocast.AccessibilityHelper

/** Moi quyen ca app can, xin o mot cho. Tao trong onCreate cua activity. */
class Permissions(private val host: HomeActivity) {

    class Item(val name: String, val why: String, val granted: Boolean, val request: () -> Unit)

    private val launcher = host.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val denied = result.filterValues { !it }.keys
        // Da tu choi han: Android khong hien hop thoai nua, phai mo trang cai dat.
        if (denied.isNotEmpty() && denied.none(host::shouldShowRequestPermissionRationale)) {
            toast("Hãy mở mục Quyền và bật quyền còn thiếu.")
            openAppDetails()
        }
    }

    fun items(): List<Item> = buildList {
        add(Item("Hiển thị trên ứng dụng khác", "nút nổi, vòng tốc độ, lời chào",
            Settings.canDrawOverlays(host), ::requestOverlay))
        add(Item("Trợ năng", "tự nối HUD và Bluetooth, chiếu VietMap",
            AccessibilityHelper.isHudServiceEnabled(host), host::explainAccessibility))
        add(Item("Vị trí chính xác", "tốc độ GPS", has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            launcher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        })
        // Chi xin duoc sau khi da co quyen vi tri thuong.
        if (has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            add(Item("Vị trí: Cho phép mọi lúc", "vòng tốc độ tự chạy cùng box",
                has(Manifest.permission.ACCESS_BACKGROUND_LOCATION), ::requestBackgroundLocation))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Item("Thiết bị ở gần", "đọc trạng thái Bluetooth",
                has(Manifest.permission.BLUETOOTH_CONNECT), ::requestBluetooth))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Item("Thông báo", "giữ app chạy nền", has(Manifest.permission.POST_NOTIFICATIONS)) {
                launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            })
        }
    }

    fun requestBluetooth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            launcher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        }
    }

    fun requestOverlay() = open(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${host.packageName}"))
    )

    fun canRunSpeed(): Boolean =
        Settings.canDrawOverlays(host) && has(Manifest.permission.ACCESS_FINE_LOCATION)

    fun isBatteryOptimized(): Boolean =
        !host.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(host.packageName)

    fun openBattery() = open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    @SuppressLint("InlinedApi")
    private fun requestBackgroundLocation() {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
            return
        }
        toast("Trong Quyền > Vị trí, hãy chọn Cho phép mọi lúc.")
        openAppDetails()
    }

    private fun openAppDetails() = open(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${host.packageName}"))
    )

    private fun open(intent: Intent) {
        try {
            host.startActivity(intent)
        } catch (_: Exception) {
            // Mot so box thieu trang nay.
            runCatching { host.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun has(permission: String) =
        host.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(message: String) = Toast.makeText(host, message, Toast.LENGTH_LONG).show()
}
