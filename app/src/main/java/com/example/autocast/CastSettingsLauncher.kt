package com.example.autocast

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import com.hudcenter.app.BootGuard

object CastSettingsLauncher {

    fun open(context: Context, silent: Boolean = false): Boolean {
        // CLEAR_TASK: neu khong, Android dua lai trang Settings dang mo truoc do
        // (vi du trang Bluetooth) thay vi trang Cast.
        val castIntent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

        try {
            context.startActivity(castIntent)
            return true
        } catch (_: Exception) {
            // Mot so Android box khong cung cap ACTION_CAST_SETTINGS.
        }

        val displayIntent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

        return try {
            context.startActivity(displayIntent)
            if (!silent) {
                Toast.makeText(
                    context,
                    R.string.cast_settings_unavailable,
                    Toast.LENGTH_LONG
                ).show()
            }
            true
        } catch (_: Exception) {
            Toast.makeText(context, R.string.cannot_open_settings, Toast.LENGTH_LONG).show()
            false
        }
    }

    fun openAndStartConnect(context: Context, silent: Boolean = false): Boolean {
        AutoConnectSession.startConnect(
            context = context,
            preferredTarget = AppPreferences.getPreferredHudName(context),
            fallbackTarget = AppPreferences.getFallbackHudName(context),
            silent = silent
        )
        BootGuard.mark(context, "tự nối HUD")
        val opened = open(context, silent = silent)
        if (!opened) {
            AutoConnectSession.clear(context)
        }
        return opened
    }

    fun openAndStartDisconnect(context: Context, connectedName: String?): Boolean {
        AutoConnectSession.startDisconnect(context, connectedName)
        val opened = open(context)
        if (!opened) {
            AutoConnectSession.clear(context)
        }
        return opened
    }
}
