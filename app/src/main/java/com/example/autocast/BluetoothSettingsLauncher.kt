package com.example.autocast

import android.content.Context
import android.content.Intent
import android.provider.Settings

object BluetoothSettingsLauncher {

    /**
     * Opens the most specific Bluetooth settings screen available on the device.
     *
     * ACTION_BLUETOOTH_PAIRING_SETTINGS is not a public constant in
     * android.provider.Settings, so we do not reference it as a Kotlin symbol.
     * Some customized Android ROMs may still implement the corresponding action
     * string, therefore it is retained below only as a best-effort fallback.
     */
    fun open(context: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent("android.settings.BLUETOOTH_PAIRING_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )

        for (intent in intents) {
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
            )

            val action = intent.action.orEmpty()
            val canResolve = runCatching {
                intent.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)

            DiagnosticLog.log(
                context,
                "BT_SETTINGS_RESOLVE action=$action canResolve=$canResolve"
            )

            if (!canResolve) continue

            val result = runCatching { context.startActivity(intent) }
            DiagnosticLog.log(
                context,
                "BT_SETTINGS_TRY action=$action success=${result.isSuccess} " +
                    "error=${result.exceptionOrNull()?.javaClass?.simpleName.orEmpty()}"
            )

            if (result.isSuccess) return true
        }

        DiagnosticLog.log(context, "BT_SETTINGS_OPEN_FAILED no_resolvable_intent")
        return false
    }
}
