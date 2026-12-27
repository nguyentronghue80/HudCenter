package com.example.autocast

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Thu thap thong tin cho ban chan doan. Chi doc va ghi nhat ky, khong bam,
 * khong thay doi trang thai. O ban thuong moi ham deu thoat ngay.
 */
object DiagnosticRecorder {
    private const val MAX_NODES = 400
    private const val MAX_DUMPS_PER_SESSION = 60
    private const val MAX_TEXT = 80
    private const val CLOCK_JUMP_MS = 2_000L

    private var lastDumpHash = 0
    private var lastSkippedPackage = ""
    private var dumpSession = 0L
    private var dumpCount = 0
    private var lastState = ""
    private var clockOffset: Long? = null

    /** Phat hien gio he thong nhay so voi dong ho dem tu luc khoi dong. */
    fun checkClock(context: Context, reason: String) {
        if (!BuildConfig.DIAGNOSTIC) return
        val offset = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val previous = clockOffset
        clockOffset = offset
        if (previous != null && kotlin.math.abs(offset - previous) > CLOCK_JUMP_MS) {
            DiagnosticLog.log(context, "CLOCK_JUMP reason=$reason jumpMs=${offset - previous}")
        }
    }

    fun snapshot(context: Context, reason: String) {
        if (!BuildConfig.DIAGNOSTIC) return
        checkClock(context, reason)
        DiagnosticLog.log(context, "SNAPSHOT reason=$reason\n" + describe(context))
    }

    fun state(context: Context, where: String, state: ConnectionStateDetector.State) {
        if (!BuildConfig.DIAGNOSTIC) return
        val text = "$where connected=${state.connected} source=${state.source} name=${state.displayName}"
        if (text == lastState) return
        lastState = text
        DiagnosticLog.log(context, "HUD_STATE $text")
    }

    fun clicked(context: Context, node: AccessibilityNodeInfo, start: AccessibilityNodeInfo) {
        if (!BuildConfig.DIAGNOSTIC) return
        DiagnosticLog.log(
            context,
            "CLICK package=${node.packageName} matched={${line(start)}} clicked={${line(node)}}"
        )
    }

    /** Chi goi khi co phien. Chi ghi noi dung cua Settings/hop thoai he thong. */
    fun window(context: Context, root: AccessibilityNodeInfo?, sessionStartedAt: Long) {
        if (!BuildConfig.DIAGNOSTIC) return
        checkClock(context, "scan")
        if (sessionStartedAt != dumpSession) {
            dumpSession = sessionStartedAt
            dumpCount = 0
            lastDumpHash = 0
            lastSkippedPackage = ""
            snapshot(context, "session_start")
        }
        if (root == null || dumpCount >= MAX_DUMPS_PER_SESSION) return

        val packageName = root.packageName?.toString().orEmpty()
        if (packageName !in SettingsPackages.get(context) + SYSTEM_UI) {
            if (packageName != lastSkippedPackage) {
                lastSkippedPackage = packageName
                DiagnosticLog.log(context, "WINDOW_OTHER package=$packageName (khong ghi noi dung)")
            }
            return
        }
        lastSkippedPackage = ""

        val out = StringBuilder()
        var count = 0
        var hasNotifications = false
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (count >= MAX_NODES) return
            count++
            if (node.viewIdResourceName.orEmpty().contains("notification", ignoreCase = true)) {
                hasNotifications = true
            }
            out.append("  ".repeat(depth.coerceAtMost(20))).append(line(node)).append('\n')
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { visit(it, depth + 1) }
            }
        }
        visit(root, 1)

        // Khong ghi khay thong bao vi co the chua tin nhan rieng tu.
        if (packageName == SYSTEM_UI && hasNotifications) return

        val hash = out.toString().hashCode()
        if (hash == lastDumpHash) return
        lastDumpHash = hash
        dumpCount++
        DiagnosticLog.log(context, "WINDOW #$dumpCount package=$packageName nodes=$count\n$out")
    }

    private fun line(node: AccessibilityNodeInfo): String {
        val bounds = Rect().also(node::getBoundsInScreen)
        val flags = buildString {
            if (node.isClickable) append('C')
            if (node.isScrollable) append('S')
            if (!node.isEnabled) append('x')
            if (node.isCheckable) append(if (node.isChecked) "[v]" else "[ ]")
        }
        val text = if (node.isPassword) "***" else clean(node.text)
        return "${node.className?.toString()?.substringAfterLast('.')}" +
            " id=${node.viewIdResourceName?.substringAfter('/').orEmpty()}" +
            " t='$text' d='${clean(node.contentDescription)}'" +
            " $flags ${bounds.toShortString()}"
    }

    private fun clean(value: CharSequence?): String =
        value?.toString()?.replace('\n', ' ')?.trim()?.take(MAX_TEXT).orEmpty()

    private fun resolve(context: Context, action: String): String? = runCatching {
        Intent(action).resolveActivity(context.packageManager)?.flattenToShortString()
    }.getOrNull()

    private fun global(context: Context, key: String): String = runCatching {
        Settings.Global.getString(context.contentResolver, key)
    }.getOrNull() ?: "?"

    fun adbSummary(context: Context): String =
        "developer=${global(context, "development_settings_enabled")} " +
            "adb=${global(context, "adb_enabled")} adbWifi=${global(context, "adb_wifi_enabled")}"

    @Suppress("DEPRECATION")
    fun describe(context: Context): String = buildString {
        appendLine("  app=${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME}")
        appendLine("  device=${Build.MANUFACTURER} / ${Build.BRAND} / ${Build.MODEL} / ${Build.DEVICE} / ${Build.HARDWARE}")
        appendLine("  android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} build=${Build.DISPLAY}")
        val metrics = context.resources.displayMetrics
        appendLine("  locale=${Locale.getDefault()} screen=${metrics.widthPixels}x${metrics.heightPixels} dpi=${metrics.densityDpi}")
        appendLine("  ${adbSummary(context)}")
        appendLine(
            "  overlay=${Settings.canDrawOverlays(context)} accessibility=${AccessibilityHelper.isHudServiceEnabled(context)} " +
                "btPermission=${BluetoothHelper.hasConnectPermission(context)} btOn=${BluetoothHelper.isBluetoothEnabled(context)}"
        )
        appendLine(
            "  hud='${AppPreferences.getPreferredHudName(context)}' fallback='${AppPreferences.getFallbackHudName(context)}' " +
                "btSync=${AppPreferences.isBluetoothSyncEnabled(context)} bt='${AppPreferences.getBluetoothDeviceName(context)}' " +
                "autoStart=${AppPreferences.isAutoStartEnabled(context)}"
        )
        appendLine(
            "  lastKnown=${AppPreferences.getLastKnownConnectionState(context)} " +
                "name='${AppPreferences.getLastConnectedHudName(context)}' " +
                "ageMs=${System.currentTimeMillis() - AppPreferences.getLastConnectionStateUpdatedAt(context)}"
        )
        SETTINGS_ACTIONS.forEach { appendLine("  intent $it -> ${resolve(context, it)}") }

        runCatching {
            val manager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val presentation = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
                .map { it.displayId }
            manager.displays.forEach { display ->
                val mode = display.mode
                appendLine(
                    "  display id=${display.displayId} name='${display.name}' state=${display.state} " +
                        "flags=0x${display.flags.toString(16)} size=${mode.physicalWidth}x${mode.physicalHeight} " +
                        "presentation=${display.displayId in presentation}"
                )
            }
        }.onFailure { appendLine("  display error=${it.javaClass.simpleName}") }

        runCatching {
            val router = context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as MediaRouter
            val selected = router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_VIDEO)
            for (index in 0 until router.routeCount) {
                val route = router.getRouteAt(index)
                appendLine(
                    "  route name='${route.getName(context)}' types=0x${route.supportedTypes.toString(16)} " +
                        "enabled=${route.isEnabled} selected=${route === selected} " +
                        "default=${route === router.defaultRoute} display=${route.presentationDisplay?.displayId}"
                )
            }
        }.onFailure { appendLine("  route error=${it.javaClass.simpleName}") }
    }

    private const val SYSTEM_UI = "com.android.systemui"
    private val SETTINGS_ACTIONS = listOf(
        Settings.ACTION_CAST_SETTINGS,
        Settings.ACTION_BLUETOOTH_SETTINGS,
        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
    )
}
