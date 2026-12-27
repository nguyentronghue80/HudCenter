package com.example.autocast

import android.content.Context

object BluetoothSyncSession {
    private const val FILE_NAME = "autocast_bluetooth_sync_session"
    private const val KEY_ACTIVE = "active"
    private const val KEY_MODE = "mode"
    private const val KEY_TARGET = "target"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_TARGET_CLICKED = "target_clicked"
    private const val KEY_TARGET_CLICKED_AT = "target_clicked_at"
    private const val KEY_CONFIRMATION_CLICKED = "confirmation_clicked"
    private const val KEY_CONFIRMATION_CLICKED_AT = "confirmation_clicked_at"
    private const val KEY_DETAILS_CLICKED = "details_clicked"
    private const val KEY_ROW_CLICKED = "row_clicked"
    private const val KEY_SCROLL_COUNT = "scroll_count"
    private const val KEY_HUD_CONNECTED = "hud_connected"
    private const val KEY_HUD_NAME = "hud_name"
    private const val KEY_SETTINGS_LAUNCH_COUNT = "settings_launch_count"
    private const val KEY_LAST_SETTINGS_LAUNCH_AT = "last_settings_launch_at"

    private const val KEY_BOOT_COUNT = "boot_count"
    private const val KEY_CLICK_COUNT = "click_count"
    private const val KEY_SEE_ALL_CLICKED = "see_all_clicked"

    const val SESSION_DURATION_MS = 42_000L

    enum class Mode {
        CONNECT,
        DISCONNECT
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun startConnect(context: Context, target: String, hudName: String?) {
        start(context, Mode.CONNECT, target, true, hudName)
    }

    fun startDisconnect(context: Context, target: String, hudName: String?) {
        start(context, Mode.DISCONNECT, target, false, hudName)
    }

    private fun start(
        context: Context,
        mode: Mode,
        target: String,
        hudConnected: Boolean,
        hudName: String?
    ) {
        val now = SessionClock.now()
        prefs(context).edit()
            .clear()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_BOOT_COUNT, SessionClock.bootCount(context))
            .putString(KEY_MODE, mode.name)
            .putString(KEY_TARGET, target.trim())
            .putLong(KEY_STARTED_AT, now)
            .putLong(KEY_EXPIRES_AT, now + SESSION_DURATION_MS)
            .putBoolean(KEY_TARGET_CLICKED, false)
            .putLong(KEY_TARGET_CLICKED_AT, 0L)
            .putBoolean(KEY_CONFIRMATION_CLICKED, false)
            .putLong(KEY_CONFIRMATION_CLICKED_AT, 0L)
            .putBoolean(KEY_DETAILS_CLICKED, false)
            .putBoolean(KEY_ROW_CLICKED, false)
            .putInt(KEY_SCROLL_COUNT, 0)
            .putBoolean(KEY_HUD_CONNECTED, hudConnected)
            .putString(KEY_HUD_NAME, hudName.orEmpty())
            .putInt(KEY_SETTINGS_LAUNCH_COUNT, 0)
            .putLong(KEY_LAST_SETTINGS_LAUNCH_AT, 0L)
            .apply()
    }

    private fun isFromThisBoot(context: Context): Boolean {
        val p = prefs(context)
        return p.getBoolean(KEY_ACTIVE, false) &&
            p.getInt(KEY_BOOT_COUNT, -1) == SessionClock.bootCount(context)
    }

    fun isActive(context: Context): Boolean {
        val p = prefs(context)
        if (!isFromThisBoot(context)) return false
        return SessionClock.now() <= p.getLong(KEY_EXPIRES_AT, 0L)
    }

    fun hasExpired(context: Context): Boolean {
        val p = prefs(context)
        return isFromThisBoot(context) &&
            SessionClock.now() > p.getLong(KEY_EXPIRES_AT, 0L)
    }

    fun mode(context: Context): Mode {
        val value = prefs(context).getString(KEY_MODE, Mode.CONNECT.name).orEmpty()
        return runCatching { Mode.valueOf(value) }.getOrDefault(Mode.CONNECT)
    }

    fun target(context: Context): String =
        prefs(context).getString(KEY_TARGET, "").orEmpty()

    fun startedAt(context: Context): Long =
        prefs(context).getLong(KEY_STARTED_AT, 0L)

    fun elapsedMs(context: Context): Long =
        (SessionClock.now() - startedAt(context)).coerceAtLeast(0L)

    fun wasTargetClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TARGET_CLICKED, false)

    fun targetClickedAt(context: Context): Long =
        prefs(context).getLong(KEY_TARGET_CLICKED_AT, 0L)

    fun clickCount(context: Context): Int =
        prefs(context).getInt(KEY_CLICK_COUNT, 0)

    fun resetTargetClick(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_TARGET_CLICKED, false)
            .putBoolean(KEY_CONFIRMATION_CLICKED, false)
            .apply()
    }

    fun wasSeeAllClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SEE_ALL_CLICKED, false)

    fun markSeeAllClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_SEE_ALL_CLICKED, true)
            .putInt(KEY_SCROLL_COUNT, 0)
            .apply()
    }

    fun markTargetClicked(context: Context) {
        prefs(context).edit()
            .putInt(KEY_CLICK_COUNT, clickCount(context) + 1)
            .putBoolean(KEY_TARGET_CLICKED, true)
            .putLong(KEY_TARGET_CLICKED_AT, SessionClock.now())
            .apply()
    }

    fun wasConfirmationClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRMATION_CLICKED, false)

    fun confirmationClickedAt(context: Context): Long =
        prefs(context).getLong(KEY_CONFIRMATION_CLICKED_AT, 0L)

    fun wasDetailsClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DETAILS_CLICKED, false)

    fun markDetailsClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_DETAILS_CLICKED, true)
            .putBoolean(KEY_TARGET_CLICKED, true)
            .putLong(KEY_TARGET_CLICKED_AT, SessionClock.now())
            .apply()
    }

    fun wasRowClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ROW_CLICKED, false)

    fun markRowClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ROW_CLICKED, true)
            .putBoolean(KEY_TARGET_CLICKED, true)
            .putLong(KEY_TARGET_CLICKED_AT, SessionClock.now())
            .apply()
    }

    fun scrollCount(context: Context): Int =
        prefs(context).getInt(KEY_SCROLL_COUNT, 0)

    fun incrementScrollCount(context: Context) {
        prefs(context).edit()
            .putInt(KEY_SCROLL_COUNT, scrollCount(context) + 1)
            .apply()
    }

    fun markConfirmationClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_CONFIRMATION_CLICKED, true)
            .putLong(KEY_CONFIRMATION_CLICKED_AT, SessionClock.now())
            .apply()
    }


    fun settingsLaunchCount(context: Context): Int =
        prefs(context).getInt(KEY_SETTINGS_LAUNCH_COUNT, 0)

    fun lastSettingsLaunchAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_SETTINGS_LAUNCH_AT, 0L)

    fun markSettingsLaunched(context: Context) {
        prefs(context).edit()
            .putInt(KEY_SETTINGS_LAUNCH_COUNT, settingsLaunchCount(context) + 1)
            .putBoolean(KEY_DETAILS_CLICKED, false)
            .putBoolean(KEY_ROW_CLICKED, false)
            .putBoolean(KEY_SEE_ALL_CLICKED, false)
            .putInt(KEY_SCROLL_COUNT, 0)
            .putLong(KEY_LAST_SETTINGS_LAUNCH_AT, SessionClock.now())
            .apply()
    }

    fun hudConnected(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HUD_CONNECTED, false)

    fun hudName(context: Context): String =
        prefs(context).getString(KEY_HUD_NAME, "").orEmpty()

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
