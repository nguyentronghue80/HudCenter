package com.example.autocast

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hudcenter.app.BootGuard

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        BootGuard.keepAlive(context)
        DiagnosticRecorder.snapshot(context, "boot_completed")

        // Ket noi trinh chieu thuong bi huy khi thiet bi khoi dong lai.
        AppPreferences.updateKnownConnectionState(context, false, null)
        AutoConnectSession.clear(context)
        BluetoothSyncSession.clear(context)
        if (!AppPreferences.isAutoStartEnabled(context)) return
        if (BootGuard.isSafeMode(context)) return

        val promptIntent = PromptActivity.createIntent(
            context = context,
            source = PromptActivity.Source.BOOT,
            applyConfiguredDelay = true
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }

        try {
            context.startActivity(promptIntent)
        } catch (error: Exception) {
            Log.e(TAG, "Khong the khoi dong AutoCast HUD sau khi thiet bi bat.", error)
        }
    }

    companion object {
        private const val TAG = "AutoCastBootReceiver"
    }
}
