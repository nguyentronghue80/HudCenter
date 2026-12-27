package com.example.autocast

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Chuyen tiep tu trang thai HUD sang thao tac Bluetooth.
 *
 * Chi duoc goi sau khi Android xac nhan HUD da ket noi hoac da ngat.
 */
object BluetoothSyncManager {

    fun startForHudState(
        context: Context,
        hudConnected: Boolean,
        hudName: String?
    ): Boolean {
        val appContext = context.applicationContext
        val enabled = AppPreferences.isBluetoothSyncEnabled(appContext)
        DiagnosticLog.log(
            appContext,
            "BT_MANAGER_START requested hudConnected=$hudConnected enabled=$enabled " +
                "accessibility=${AccessibilityHelper.isHudServiceEnabled(appContext)}"
        )

        if (!enabled) {
            DiagnosticLog.log(appContext, "BT_MANAGER_SKIP reason=feature_disabled")
            return false
        }

        val target = AppPreferences.getBluetoothDeviceName(appContext)

        if (!AccessibilityHelper.isHudServiceEnabled(appContext)) {
            DiagnosticLog.log(appContext, "BT_MANAGER_SKIP reason=accessibility_disabled")
            Toast.makeText(
                appContext,
                R.string.bluetooth_accessibility_required,
                Toast.LENGTH_LONG
            ).show()
            return false
        }

        // Neu session Bluetooth da duoc tao boi duong xac nhan khac, khong tao lai.
        val wantedMode = if (hudConnected) {
            BluetoothSyncSession.Mode.CONNECT
        } else {
            BluetoothSyncSession.Mode.DISCONNECT
        }
        if (BluetoothSyncSession.isActive(appContext) &&
            BluetoothSyncSession.mode(appContext) == wantedMode
        ) {
            DiagnosticLog.log(appContext, "BT_MANAGER_REUSE active_session=true")
            scheduleSettingsOpen(appContext, hudConnected)
            return true
        }

        if (hudConnected) {
            BluetoothSyncSession.startConnect(appContext, target, hudName)
        } else {
            BluetoothSyncSession.startDisconnect(appContext, target, hudName)
        }
        DiagnosticLog.log(
            appContext,
            "BT_SESSION_STARTED mode=${if (hudConnected) "CONNECT" else "DISCONNECT"} target=$target"
        )

        scheduleSettingsOpen(appContext, hudConnected)
        return true
    }

    private fun scheduleSettingsOpen(context: Context, hudConnected: Boolean) {
        val delay = if (hudConnected) 250L else 350L
        Handler(Looper.getMainLooper()).postDelayed({
            if (!BluetoothSyncSession.isActive(context)) {
                DiagnosticLog.log(context, "BT_SETTINGS_SKIP reason=session_inactive")
                return@postDelayed
            }

            val opened = BluetoothSettingsLauncher.open(context)
            DiagnosticLog.log(context, "BT_SETTINGS_OPEN opened=$opened")
            if (opened) {
                BluetoothSyncSession.markSettingsLaunched(context)
            } else {
                Toast.makeText(
                    context,
                    R.string.bluetooth_settings_unavailable,
                    Toast.LENGTH_LONG
                ).show()
            }
        }, delay)
    }
}
