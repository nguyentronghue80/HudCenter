package com.hudcenter.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.example.autocast.AppPreferences
import com.example.autocast.AutoConnectSession
import com.example.autocast.BluetoothSyncSession
import com.example.autocast.DiagnosticLog
import com.example.autocast.DiagnosticRecorder
import com.example.autocast.PromptActivity
import com.hudswitch.test.FloatService
import com.hudswitch.test.Hud
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Giu dung thu tu: loi chao -> noi HUD -> Bluetooth -> Extend -> vong toc do sang HUD.
 * Hai buoc dau tu noi tiep nhau; Extend hoi [isConnecting] va doi den khi ket noi xong han,
 * de hai phan khong cung luc tranh nhau man hinh. Chi goi tu main thread.
 */
object Coordinator {
    private const val TAG = "HudCenterSteps"
    /** Sau khi ket noi xong, app con ve Home hoac mo app da chon: doi cho yen. */
    private const val SETTLE_MS = 3_000L
    /** Han chot, de mot buoc bi treo khong giu Extend mai. */
    private const val BOOT_CONNECT_LIMIT_MS = 20_000L
    private const val CLEANUP_LIMIT_MS = 5_000L
    private const val MAX_STEPS = 40

    /**
     * Dich vu Tro nang chay truoc ca tin hieu khoi dong: Extend doi tin hieu do, nhung khong qua
     * khoang nay tinh tu luc app chay, phong khi firmware khong gui.
     */
    private const val BOOT_SIGNAL_LIMIT_MS = 120_000L
    private val startedAt = SystemClock.elapsedRealtime()
    private var holdUntil = 0L
    private var expiredAt = 0L
    private val steps = ArrayDeque<String>()

    fun timeline(): List<String> = steps.toList()

    @JvmStatic
    fun note(context: Context, what: String) {
        steps.addLast("${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())} · $what")
        while (steps.size > MAX_STEPS) steps.removeFirst()
        Log.i(TAG, what)
        DiagnosticLog.log(context, "STEP $what")
    }

    /** Mot phan bi loi khong duoc keo do cac phan con lai. */
    fun step(name: String, run: () -> Unit) {
        try {
            run()
        } catch (error: RuntimeException) {
            Log.e(TAG, "Loi o buoc $name", error)
        }
    }

    fun onBoot(context: Context, action: String?) {
        BootGuard.markBootSignal(context)
        val updated = action == Intent.ACTION_MY_PACKAGE_REPLACED
        note(context, if (updated) "Vừa cập nhật app" else "Box khởi động")
        if (!updated) step("lời chào") { if (Welcome.showAtBoot(context)) note(context, "Hiện lời chào") }
        holdUntil = SystemClock.elapsedRealtime() + Welcome.bootWaitMs(context)
        step("nút nổi") { FloatService.startAtBoot(context) }
        if (!updated) step("kết nối") {
            if (action != Intent.ACTION_BOOT_COMPLETED) note(context, "Khởi động nhanh: $action")
            connectAtBoot(context)
        }
    }

    private fun connectAtBoot(context: Context) {
        DiagnosticRecorder.snapshot(context, "boot_completed")
        // Ket noi trinh chieu thuong bi huy khi thiet bi khoi dong lai.
        AppPreferences.updateKnownConnectionState(context, false, null)
        AutoConnectSession.clear(context)
        BluetoothSyncSession.clear(context)
        if (!AppPreferences.isAutoStartEnabled(context)) {
            note(context, "Không tự nối HUD: đang tắt trong cài đặt")
            return
        }
        if (BootGuard.isSafeMode(context)) {
            note(context, "Không tự nối HUD: chế độ an toàn")
            return
        }
        val wait = maxOf(
            AppPreferences.getBootDelaySeconds(context) * 1_000L, Welcome.bootWaitMs(context)
        )
        holdUntil = SystemClock.elapsedRealtime() + wait + BOOT_CONNECT_LIMIT_MS
        note(context, "Sẽ nối HUD sau ${(wait + 999) / 1_000} giây")
        context.startActivity(
            PromptActivity.createIntent(context, PromptActivity.Source.BOOT, applyConfiguredDelay = true)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
        )
    }

    /** Cua so ket noi luc khoi dong da dong: tu day chi con phien ket noi (neu co) giu Extend. */
    fun onPromptClosed() {
        holdUntil = SystemClock.elapsedRealtime() + SETTLE_MS
    }

    /** HUD va Bluetooth da xong (hoac da thoi thu). */
    fun onConnectionFinished(context: Context, connected: Boolean) {
        holdUntil = SystemClock.elapsedRealtime() + SETTLE_MS
        note(context, if (connected) "Kết nối xong" else "Kết thúc, HUD không kết nối")
    }

    /** Phien vua het gio nhung dich vu Tro nang chua kip don dep (no con ve Home): doi them mot chut. */
    private fun isCleaningUp(context: Context): Boolean {
        if (!AutoConnectSession.hasExpired(context) && !BluetoothSyncSession.hasExpired(context)) {
            expiredAt = 0L
            return false
        }
        val now = SystemClock.elapsedRealtime()
        if (expiredAt == 0L) expiredAt = now
        // Co han chot: neu dich vu dang tat thi khong ai don dep.
        return now - expiredAt < CLEANUP_LIMIT_MS
    }

    @JvmStatic
    fun isConnecting(context: Context): Boolean =
        SystemClock.elapsedRealtime() < holdUntil ||
            SystemClock.elapsedRealtime() - startedAt < BOOT_SIGNAL_LIMIT_MS && !BootGuard.hasBootSignal(context) ||
            AutoConnectSession.isActive(context) || BluetoothSyncSession.isActive(context) ||
            isCleaningUp(context)
}
