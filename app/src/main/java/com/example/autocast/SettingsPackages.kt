package com.example.autocast

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo

/** Cac package chua trang Cast/Bluetooth. App chi duoc bam trong nhung trang nay. */
object SettingsPackages {
    private var cached: Set<String>? = null

    fun get(context: Context): Set<String> {
        cached?.let { return it }
        val resolved = listOf(Settings.ACTION_CAST_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS)
            .mapNotNull { action ->
                runCatching {
                    Intent(action).resolveActivity(context.packageManager)?.packageName
                }.getOrNull()
            }
            .filter { it != "android" }
        return (resolved + "com.android.settings").toSet().also { cached = it }
    }

    fun owns(context: Context, root: AccessibilityNodeInfo?): Boolean =
        root?.packageName?.toString() in get(context)
}
