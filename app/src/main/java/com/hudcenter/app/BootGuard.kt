package com.hudcenter.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ghi lai moi lan box khoi dong va viec app dang lam ngay truoc do. Neu box khoi dong lai
 * lien tiep, lan khoi dong nay vao che do an toan: khong tu noi HUD, khong tu vao Extend,
 * de app khong lap lai dung thao tac co the vua lam box sap. Chi goi tu main thread.
 */
object BootGuard {
    private const val SHORT_SESSION_MS = 4 * 60_000L
    private const val QUICK_GAP_MS = 3 * 60_000L
    private const val QUICK_BOOTS_FOR_SAFE_MODE = 2
    private const val BEAT_MS = 30_000L
    private const val SLOW_BEAT_MS = 120_000L
    private const val MAX_LINES = 20

    private val handler = Handler(Looper.getMainLooper())
    private var beating = false
    private var evaluated = false

    // Vung luu tru doc duoc ca truoc khi mo khoa may.
    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences("boot_guard", Context.MODE_PRIVATE)

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    @JvmStatic
    fun isSafeMode(context: Context): Boolean {
        evaluate(context)
        return prefs(context).getBoolean("safe", false)
    }

    fun history(context: Context): List<String> =
        prefs(context).getString("lines", "").orEmpty().split("\n").filter { it.isNotEmpty() }

    /**
     * Danh gia lan khoi dong nay, dung mot lan. Moi ham khac deu goi truoc tien: dich vu Tro nang
     * va vong toc do chay truoc ca BOOT_COMPLETED, nen khong the cho tin hieu do.
     */
    private fun evaluate(context: Context) {
        if (evaluated) return
        evaluated = true
        val p = prefs(context)
        val boot = bootCount(context)
        // Tien trinh bi dung roi duoc goi lai trong cung mot lan khoi dong.
        if (p.getInt("boot", -2) == boot) return

        val now = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val previousBeat = p.getLong("beatUp", 0L)
        val ran = previousBeat - p.getLong("startUp", 0L)
        // Sai gio he thong thi khoang nghi co the am: coi nhu khong biet va van tinh.
        val gap = (wall - now) - p.getLong("beatWall", 0L)
        val clean = p.getBoolean("clean", false)
        val quick = previousBeat > 0L && !clean && ran < SHORT_SESSION_MS && gap < QUICK_GAP_MS
        val count = if (quick) p.getInt("quick", 0) + 1 else 0
        val safe = count >= QUICK_BOOTS_FOR_SAFE_MODE

        val line = StringBuilder(stamp(wall))
        if (previousBeat == 0L) {
            line.append(" · Bắt đầu theo dõi")
        } else {
            line.append(if (quick) " · KHỞI ĐỘNG LẠI SỚM" else " · Khởi động")
            line.append(", lần trước chạy ").append(minutes(ran))
            line.append(if (clean) ", tắt máy bình thường" else ", mất điện hoặc bị sập")
            // Nhan Linux chay lau truoc BOOT_COMPLETED: chi giao dien Android khoi dong lai.
            if (now > SHORT_SESSION_MS) line.append(", chỉ phần Android khởi động lại")
            p.getString("last", null)?.let { line.append(", việc cuối: ").append(it) }
        }
        if (safe) line.append(" → CHẾ ĐỘ AN TOÀN")
        val lines = (listOf(line.toString()) + exits(context, p.getLong("exitSeen", 0L)) +
            history(context)).take(MAX_LINES)

        p.edit().putInt("boot", boot).putInt("quick", count).putBoolean("safe", safe)
            .putBoolean("clean", false).putLong("startUp", now).putLong("beatUp", now)
            .putLong("beatWall", wall).putLong("exitSeen", wall).remove("last")
            .putString("lines", lines.joinToString("\n")).commit()
        Log.i("HudCenterBoot", line.toString())
    }

    /** Da nhan tin hieu khoi dong. Nho theo tung lan khoi dong, de app bi goi lai giua chung khong phai doi nua. */
    fun acceptStartup(context: Context, quick: Boolean): Boolean {
        val store = prefs(context)
        val boot = bootCount(context)
        val now = SystemClock.elapsedRealtime()
        if (!BootPolicy.accept(boot, store.getInt("handledBoot", -2), now,
                store.getLong("handledAt", -1L), quick)) return false
        store.edit().putInt("handledBoot", boot).putLong("handledAt", now).apply()
        return true
    }

    fun markBootSignal(context: Context) =
        prefs(context).edit().putInt("signalBoot", bootCount(context)).apply()

    fun hasBootSignal(context: Context): Boolean =
        prefs(context).getInt("signalBoot", -2) == bootCount(context)

    /** Ghi dau truoc mot viec nang, de sau khi box sap van biet app dang lam gi. */
    @JvmStatic
    fun mark(context: Context, what: String) {
        evaluate(context)
        // commit: phai nam tren dia truoc khi viec do bat dau.
        prefs(context).edit().putString("last", "$what (${stamp(System.currentTimeMillis())})").commit()
    }

    /** Goi khi khoi dong va tu cac dich vu chay nen: ghi nhip deu de biet box da chay bao lau. */
    @JvmStatic
    fun keepAlive(context: Context) {
        val app = context.applicationContext
        if (beating) return
        evaluate(app)
        beating = true
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                prefs(app).edit().putBoolean("clean", true).commit()
            }
        }, IntentFilter(Intent.ACTION_SHUTDOWN))
        handler.post(object : Runnable {
            override fun run() {
                val now = SystemClock.elapsedRealtime()
                val ran = now - prefs(app).getLong("startUp", now)
                prefs(app).edit().putLong("beatUp", now)
                    .putLong("beatWall", System.currentTimeMillis()).apply()
                handler.postDelayed(this, if (ran < SHORT_SESSION_MS + BEAT_MS) BEAT_MS else SLOW_BEAT_MS)
            }
        })
    }

    /** Cac lan chinh app bi loi hoac bi Android dung vi thieu bo nho. */
    private fun exits(context: Context, since: Long): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return runCatching {
            context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(null, 0, 10)
                .filter { it.timestamp > since }
                .mapNotNull { info ->
                    val why = when (info.reason) {
                        ApplicationExitInfo.REASON_CRASH -> "lỗi (crash)"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> "lỗi hệ thống (native)"
                        ApplicationExitInfo.REASON_ANR -> "bị treo (ANR)"
                        ApplicationExitInfo.REASON_LOW_MEMORY -> "thiếu bộ nhớ"
                        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "dùng quá nhiều tài nguyên"
                        else -> return@mapNotNull null
                    }
                    "${stamp(info.timestamp)} · App dừng: $why, đang dùng ${info.pss / 1024} MB"
                }
        }.getOrDefault(emptyList())
    }

    private fun stamp(time: Long) = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(time))

    private fun minutes(ms: Long) =
        if (ms < 60_000L) "dưới 1 phút" else "${ms / 60_000L} phút"
}
