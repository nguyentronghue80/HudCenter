package com.example.autocast

import android.content.Context

object AutoConnectSession {
    private const val FILE_NAME = "autocast_connection_session"
    private const val KEY_ACTIVE = "active"
    private const val KEY_MODE = "mode"
    private const val KEY_SILENT = "silent"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_PREFERRED_TARGET = "preferred_target"
    private const val KEY_FALLBACK_TARGET = "fallback_target"
    private const val KEY_CHOSEN_TARGET = "chosen_target"
    private const val KEY_TARGET_CLICKED_AT = "target_clicked_at"
    private const val KEY_TARGET_PACKAGE = "target_package"
    private const val KEY_CONFIRMATION_CLICKED = "confirmation_clicked"
    private const val KEY_CONFIRMATION_CLICKED_AT = "confirmation_clicked_at"
    private const val KEY_SCROLL_COUNT = "scroll_count"
    private const val KEY_CONNECTION_PREFS_CLICKED = "connection_prefs_clicked"
    private const val KEY_CAST_ENTRY_CLICKED = "cast_entry_clicked"

    private const val KEY_BOOT_COUNT = "boot_count"
    private const val KEY_CLICK_COUNT = "click_count"
    private const val KEY_CAST_LAUNCH_COUNT = "cast_launch_count"
    private const val KEY_LAST_CAST_LAUNCH_AT = "last_cast_launch_at"

    private const val SESSION_DURATION_MS = 75_000L
    private const val CONFIRMATION_WINDOW_MS = 18_000L
    const val PREFERRED_SEARCH_GRACE_MS = 12_000L

    enum class Mode {
        CONNECT,
        DISCONNECT
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun startConnect(
        context: Context,
        preferredTarget: String,
        fallbackTarget: String,
        silent: Boolean = false
    ) {
        start(
            context = context,
            mode = Mode.CONNECT,
            preferredTarget = preferredTarget,
            fallbackTarget = fallbackTarget,
            silent = silent
        )
    }

    fun startDisconnect(context: Context, connectedTarget: String?) {
        start(
            context = context,
            mode = Mode.DISCONNECT,
            preferredTarget = connectedTarget.orEmpty(),
            fallbackTarget = "",
            silent = false
        )
    }

    private fun start(
        context: Context,
        mode: Mode,
        preferredTarget: String,
        fallbackTarget: String,
        silent: Boolean
    ) {
        val now = SessionClock.now()
        // Lenh moi cua nguoi dung luon thay the phien Bluetooth cu dang do.
        BluetoothSyncSession.clear(context)
        prefs(context).edit()
            .clear()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_BOOT_COUNT, SessionClock.bootCount(context))
            .putInt(KEY_CAST_LAUNCH_COUNT, 1)
            .putLong(KEY_LAST_CAST_LAUNCH_AT, now)
            .putString(KEY_MODE, mode.name)
            .putBoolean(KEY_SILENT, silent)
            .putLong(KEY_STARTED_AT, now)
            .putLong(KEY_EXPIRES_AT, now + SESSION_DURATION_MS)
            .putString(KEY_PREFERRED_TARGET, preferredTarget.trim())
            .putString(KEY_FALLBACK_TARGET, fallbackTarget.trim())
            .remove(KEY_CHOSEN_TARGET)
            .putLong(KEY_TARGET_CLICKED_AT, 0L)
            .remove(KEY_TARGET_PACKAGE)
            .putBoolean(KEY_CONFIRMATION_CLICKED, false)
            .putLong(KEY_CONFIRMATION_CLICKED_AT, 0L)
            .putInt(KEY_SCROLL_COUNT, 0)
            .putBoolean(KEY_CONNECTION_PREFS_CLICKED, false)
            .putBoolean(KEY_CAST_ENTRY_CLICKED, false)
            .apply()
    }

    private fun isFromThisBoot(context: Context): Boolean {
        val preferences = prefs(context)
        return preferences.getBoolean(KEY_ACTIVE, false) &&
            preferences.getInt(KEY_BOOT_COUNT, -1) == SessionClock.bootCount(context)
    }

    fun isActive(context: Context): Boolean {
        val preferences = prefs(context)
        if (!isFromThisBoot(context)) return false

        if (SessionClock.now() > preferences.getLong(KEY_EXPIRES_AT, 0L)) {
            return false
        }
        return true
    }

    fun hasExpired(context: Context): Boolean {
        val preferences = prefs(context)
        return isFromThisBoot(context) &&
            SessionClock.now() > preferences.getLong(KEY_EXPIRES_AT, 0L)
    }

    fun mode(context: Context): Mode {
        val value = prefs(context).getString(KEY_MODE, Mode.CONNECT.name).orEmpty()
        return runCatching { Mode.valueOf(value) }.getOrDefault(Mode.CONNECT)
    }

    fun isSilent(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SILENT, false)

    fun startedAt(context: Context): Long =
        prefs(context).getLong(KEY_STARTED_AT, 0L)

    fun elapsedMs(context: Context): Long =
        (SessionClock.now() - startedAt(context)).coerceAtLeast(0L)

    fun preferredTarget(context: Context): String =
        prefs(context).getString(KEY_PREFERRED_TARGET, "").orEmpty()

    fun fallbackTarget(context: Context): String =
        prefs(context).getString(KEY_FALLBACK_TARGET, "").orEmpty()

    fun chosenTarget(context: Context): String =
        prefs(context).getString(KEY_CHOSEN_TARGET, "").orEmpty()

    fun markTargetClicked(context: Context, targetName: String, packageName: String?) {
        prefs(context).edit()
            .putString(KEY_CHOSEN_TARGET, targetName)
            .putInt(KEY_CLICK_COUNT, clickCount(context) + 1)
            .putLong(KEY_TARGET_CLICKED_AT, SessionClock.now())
            .putString(KEY_TARGET_PACKAGE, packageName.orEmpty())
            .apply()
    }

    fun wasTargetClicked(context: Context): Boolean =
        prefs(context).getLong(KEY_TARGET_CLICKED_AT, 0L) > 0L

    fun targetClickedAt(context: Context): Long =
        prefs(context).getLong(KEY_TARGET_CLICKED_AT, 0L)

    fun isWithinConfirmationWindow(context: Context): Boolean {
        val clickedAt = targetClickedAt(context)
        return clickedAt > 0L && SessionClock.now() - clickedAt <= CONFIRMATION_WINDOW_MS
    }

    fun targetPackage(context: Context): String =
        prefs(context).getString(KEY_TARGET_PACKAGE, "").orEmpty()

    fun wasConfirmationClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRMATION_CLICKED, false)

    fun confirmationClickedAt(context: Context): Long =
        prefs(context).getLong(KEY_CONFIRMATION_CLICKED_AT, 0L)

    fun markConfirmationClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_CONFIRMATION_CLICKED, true)
            .putLong(KEY_CONFIRMATION_CLICKED_AT, SessionClock.now())
            .apply()
    }

    fun clickCount(context: Context): Int =
        prefs(context).getInt(KEY_CLICK_COUNT, 0)

    /** Cho phep bam lai khi lan bam truoc khong co tac dung. */
    fun resetTargetClick(context: Context) {
        prefs(context).edit()
            .putLong(KEY_TARGET_CLICKED_AT, 0L)
            .putBoolean(KEY_CONFIRMATION_CLICKED, false)
            .putLong(KEY_CONFIRMATION_CLICKED_AT, 0L)
            .apply()
    }

    fun castLaunchCount(context: Context): Int =
        prefs(context).getInt(KEY_CAST_LAUNCH_COUNT, 0)

    fun lastCastLaunchAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CAST_LAUNCH_AT, 0L)

    fun markCastRelaunched(context: Context) {
        prefs(context).edit()
            .putInt(KEY_CAST_LAUNCH_COUNT, castLaunchCount(context) + 1)
            .putLong(KEY_LAST_CAST_LAUNCH_AT, SessionClock.now())
            .putBoolean(KEY_CONNECTION_PREFS_CLICKED, false)
            .putBoolean(KEY_CAST_ENTRY_CLICKED, false)
            .putInt(KEY_SCROLL_COUNT, 0)
            .apply()
    }

    fun scrollCount(context: Context): Int =
        prefs(context).getInt(KEY_SCROLL_COUNT, 0)

    fun incrementScrollCount(context: Context) {
        prefs(context).edit()
            .putInt(KEY_SCROLL_COUNT, scrollCount(context) + 1)
            .apply()
    }

    fun wasConnectionPrefsClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONNECTION_PREFS_CLICKED, false)

    fun markConnectionPrefsClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_CONNECTION_PREFS_CLICKED, true)
            .putInt(KEY_SCROLL_COUNT, 0)
            .apply()
    }

    fun wasCastEntryClicked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CAST_ENTRY_CLICKED, false)

    fun markCastEntryClicked(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_CAST_ENTRY_CLICKED, true)
            .putInt(KEY_SCROLL_COUNT, 0)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
