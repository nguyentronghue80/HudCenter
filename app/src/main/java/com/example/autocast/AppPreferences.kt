package com.example.autocast

import android.content.Context

object AppPreferences {
    private const val FILE_NAME = "autocast_hud_settings"

    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_BOOT_CONNECT_MODE = "boot_connect_mode"
    private const val KEY_BOOT_DELAY_SECONDS = "boot_delay_seconds"
    private const val KEY_AUTO_CLOSE_SECONDS = "auto_close_seconds"
    private const val KEY_AUTO_SELECT_ENABLED = "auto_select_enabled"
    private const val KEY_PREFERRED_HUD_NAME = "preferred_hud_name"
    private const val KEY_FALLBACK_HUD_NAME = "fallback_hud_name"
    private const val KEY_BLUETOOTH_SYNC_ENABLED = "bluetooth_sync_enabled"
    private const val KEY_BLUETOOTH_DEVICE_NAME = "bluetooth_device_name"
    private const val KEY_UGREEN_DEFAULT_MIGRATED = "ugreen_default_migrated_v2754"
    private const val KEY_ORIGINAL_BT_DEFAULT_RESTORED = "original_bt_default_restored_v2755"
    private const val KEY_POST_BT_CONNECT_ACTION = "post_bt_connect_action"
    private const val KEY_POST_BT_APP_NAME = "post_bt_app_name"
    private const val KEY_PENDING_OPERATION = "pending_operation"
    private const val KEY_LAST_CONNECTION_STATE = "last_connection_state"
    private const val KEY_LAST_CONNECTED_HUD = "last_connected_hud"
    private const val KEY_LAST_STATE_UPDATED_AT = "last_state_updated_at"

    const val DEFAULT_BOOT_DELAY_SECONDS = 10
    const val DEFAULT_AUTO_CLOSE_SECONDS = 15
    const val DEFAULT_HUD_NAME = "C2-LITE-5A50F9"
    const val DEFAULT_BLUETOOTH_DEVICE_NAME = "Logitech BT Adapter"
    const val DEFAULT_POST_BT_APP_NAME = "Vietmap live"

    enum class BootConnectMode {
        AUTO_CONNECT_SILENT,
        ASK_BEFORE_CONNECT
    }

    enum class PostBluetoothConnectAction {
        HOME,
        OPEN_APP
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun isAutoStartEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_START, true)

    fun setAutoStartEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_START, enabled).apply()
    }

    fun getBootConnectMode(context: Context): BootConnectMode {
        val saved = prefs(context).getString(
            KEY_BOOT_CONNECT_MODE,
            BootConnectMode.AUTO_CONNECT_SILENT.name
        ).orEmpty()
        return runCatching { BootConnectMode.valueOf(saved) }
            .getOrDefault(BootConnectMode.AUTO_CONNECT_SILENT)
    }

    fun setBootConnectMode(context: Context, mode: BootConnectMode) {
        prefs(context).edit().putString(KEY_BOOT_CONNECT_MODE, mode.name).apply()
    }

    fun getBootDelaySeconds(context: Context): Int =
        prefs(context).getInt(KEY_BOOT_DELAY_SECONDS, DEFAULT_BOOT_DELAY_SECONDS)

    fun setBootDelaySeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_BOOT_DELAY_SECONDS, seconds).apply()
    }

    fun getAutoCloseSeconds(context: Context): Int =
        prefs(context).getInt(KEY_AUTO_CLOSE_SECONDS, DEFAULT_AUTO_CLOSE_SECONDS)

    fun setAutoCloseSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_AUTO_CLOSE_SECONDS, seconds).apply()
    }

    fun isAutoSelectEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SELECT_ENABLED, true)

    fun setAutoSelectEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SELECT_ENABLED, enabled).apply()
    }

    fun getPreferredHudName(context: Context): String {
        val saved = prefs(context).getString(KEY_PREFERRED_HUD_NAME, DEFAULT_HUD_NAME)
            .orEmpty()
            .trim()
        return saved.ifEmpty { DEFAULT_HUD_NAME }
    }

    fun setPreferredHudName(context: Context, name: String) {
        val cleanName = name.trim().ifEmpty { DEFAULT_HUD_NAME }
        prefs(context).edit().putString(KEY_PREFERRED_HUD_NAME, cleanName).apply()
    }

    fun getFallbackHudName(context: Context): String =
        prefs(context).getString(KEY_FALLBACK_HUD_NAME, "").orEmpty().trim()

    fun setFallbackHudName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_FALLBACK_HUD_NAME, name.trim()).apply()
    }

    fun isBluetoothSyncEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLUETOOTH_SYNC_ENABLED, false)

    fun setBluetoothSyncEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLUETOOTH_SYNC_ENABLED, enabled).apply()
    }

    fun getBluetoothDeviceName(context: Context): String {
        restoreOriginalBluetoothDefaultIfNeeded(context)
        val saved = prefs(context).getString(
            KEY_BLUETOOTH_DEVICE_NAME,
            DEFAULT_BLUETOOTH_DEVICE_NAME
        ).orEmpty().trim()
        return saved.ifEmpty { DEFAULT_BLUETOOTH_DEVICE_NAME }
    }

    private fun restoreOriginalBluetoothDefaultIfNeeded(context: Context) {
        val sharedPrefs = prefs(context)
        if (sharedPrefs.getBoolean(KEY_ORIGINAL_BT_DEFAULT_RESTORED, false)) return

        // V2.7.5.4 da tung doi gia tri mac dinh Logitech -> Ugreen.
        // Chi phuc hoi cac ban da chay quy trinh chuyen doi do va van luu
        // dung ten Ugreen; khong sua cac ten Bluetooth khac do nguoi dung nhap.
        val previouslyMigrated = sharedPrefs.getBoolean(KEY_UGREEN_DEFAULT_MIGRATED, false)
        val saved = sharedPrefs.getString(KEY_BLUETOOTH_DEVICE_NAME, null)?.trim()
        val editor = sharedPrefs.edit()
        if (previouslyMigrated && saved.equals("Ugreen-30445E", ignoreCase = true)) {
            editor.putString(KEY_BLUETOOTH_DEVICE_NAME, DEFAULT_BLUETOOTH_DEVICE_NAME)
        }
        editor.putBoolean(KEY_ORIGINAL_BT_DEFAULT_RESTORED, true).apply()
    }

    fun setBluetoothDeviceName(context: Context, name: String) {
        val cleanName = name.trim().ifEmpty { DEFAULT_BLUETOOTH_DEVICE_NAME }
        prefs(context).edit().putString(KEY_BLUETOOTH_DEVICE_NAME, cleanName).apply()
    }

    fun getPostBluetoothConnectAction(context: Context): PostBluetoothConnectAction {
        val saved = prefs(context).getString(
            KEY_POST_BT_CONNECT_ACTION,
            PostBluetoothConnectAction.HOME.name
        ).orEmpty()
        return runCatching { PostBluetoothConnectAction.valueOf(saved) }
            .getOrDefault(PostBluetoothConnectAction.HOME)
    }

    fun setPostBluetoothConnectAction(
        context: Context,
        action: PostBluetoothConnectAction
    ) {
        prefs(context).edit()
            .putString(KEY_POST_BT_CONNECT_ACTION, action.name)
            .apply()
    }

    fun getPostBluetoothAppName(context: Context): String {
        val saved = prefs(context).getString(
            KEY_POST_BT_APP_NAME,
            DEFAULT_POST_BT_APP_NAME
        ).orEmpty().trim()
        return saved.ifEmpty { DEFAULT_POST_BT_APP_NAME }
    }

    fun setPostBluetoothAppName(context: Context, name: String) {
        val cleanName = name.trim().ifEmpty { DEFAULT_POST_BT_APP_NAME }
        prefs(context).edit()
            .putString(KEY_POST_BT_APP_NAME, cleanName)
            .apply()
    }

    fun setPendingOperation(context: Context, mode: AutoConnectSession.Mode?) {
        val editor = prefs(context).edit()
        if (mode == null) {
            editor.remove(KEY_PENDING_OPERATION)
        } else {
            editor.putString(KEY_PENDING_OPERATION, mode.name)
        }
        editor.apply()
    }

    fun getPendingOperation(context: Context): AutoConnectSession.Mode? {
        val value = prefs(context).getString(KEY_PENDING_OPERATION, null) ?: return null
        return runCatching { AutoConnectSession.Mode.valueOf(value) }.getOrNull()
    }

    fun clearPendingOperation(context: Context) {
        setPendingOperation(context, null)
    }

    fun updateKnownConnectionState(context: Context, connected: Boolean, hudName: String?) {
        prefs(context).edit()
            .putBoolean(KEY_LAST_CONNECTION_STATE, connected)
            .putString(KEY_LAST_CONNECTED_HUD, hudName.orEmpty())
            .putLong(KEY_LAST_STATE_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun getLastKnownConnectionState(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LAST_CONNECTION_STATE, false)

    fun getLastConnectedHudName(context: Context): String =
        prefs(context).getString(KEY_LAST_CONNECTED_HUD, "").orEmpty()

    fun getLastConnectionStateUpdatedAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_STATE_UPDATED_AT, 0L)
}
