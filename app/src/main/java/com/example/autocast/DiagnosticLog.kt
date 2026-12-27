package com.example.autocast

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Nhat ky nhe de chan doan tren Android box. Moi dong co gio he thong va
 * "up" (giay tu luc box khoi dong) de nhin ra luc gio he thong bi nhay.
 * Khi day file thi giu lai mot file cu, khong xoa sach.
 */
object DiagnosticLog {
    private const val TAG = "AutoCastHUD"
    private const val FILE_NAME = "autocast_diagnostic.log"
    private const val OLD_FILE_NAME = "autocast_diagnostic.old.log"
    private val MAX_FILE_BYTES = if (BuildConfig.DIAGNOSTIC) 3 * 1024 * 1024L else 96 * 1024L

    private val writer = Executors.newSingleThreadExecutor()

    fun log(context: Context, message: String) {
        Log.i(TAG, message.take(3_000))
        val dir = context.applicationContext.filesDir
        val now = Date()
        val up = SystemClock.elapsedRealtime()
        writer.execute {
            runCatching {
                val file = File(dir, FILE_NAME)
                if (file.length() > MAX_FILE_BYTES) {
                    val old = File(dir, OLD_FILE_NAME)
                    old.delete()
                    file.renameTo(old)
                }
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(now)
                file.appendText("$stamp up=${up / 1000}.${(up % 1000).toString().padStart(3, '0')}  $message\n")
            }
        }
    }

    /** Doi cac dong dang cho ghi xong roi doc toan bo. Khong goi tren main thread. */
    fun readAll(context: Context): String {
        val dir = context.applicationContext.filesDir
        return writer.submit(Callable {
            listOf(OLD_FILE_NAME, FILE_NAME)
                .map { File(dir, it) }
                .filter { it.exists() }
                .joinToString("") { it.readText() }
        }).get(20, TimeUnit.SECONDS)
    }

    fun clear(context: Context) {
        val dir = context.applicationContext.filesDir
        writer.execute {
            File(dir, FILE_NAME).delete()
            File(dir, OLD_FILE_NAME).delete()
        }
    }
}
