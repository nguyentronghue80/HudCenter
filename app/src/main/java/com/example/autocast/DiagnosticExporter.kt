package com.example.autocast

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import com.hudcenter.app.BootGuard
import com.hudcenter.app.Coordinator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Khu vuc nut bam cua ban chan doan trong trang cai dat. */
object DiagnosticExporter {

    fun bind(activity: Activity, card: View) {
        if (!BuildConfig.DIAGNOSTIC) return
        card.visibility = View.VISIBLE
        card.findViewById<TextView>(R.id.textDiagnosticAdb).text =
            DiagnosticRecorder.adbSummary(activity)
        card.findViewById<View>(R.id.buttonDiagnosticSave)
            .setOnClickListener { export(activity, share = false) }
        card.findViewById<View>(R.id.buttonDiagnosticShare)
            .setOnClickListener { export(activity, share = true) }
        card.findViewById<View>(R.id.buttonDiagnosticDeveloper)
            .setOnClickListener { openDeveloperOptions(activity) }
        card.findViewById<View>(R.id.buttonDiagnosticClear).setOnClickListener {
            AlertDialog.Builder(activity)
                .setMessage(R.string.diagnostic_clear_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.diagnostic_clear) { _, _ ->
                    DiagnosticLog.clear(activity)
                    toast(activity, activity.getString(R.string.diagnostic_cleared))
                }
                .show()
        }
    }

    private fun export(activity: Activity, share: Boolean) {
        DiagnosticRecorder.snapshot(activity, "export")
        val context = activity.applicationContext
        val boots = BootGuard.history(context).joinToString("\n")
        val steps = Coordinator.timeline().joinToString("\n")
        thread {
            val result = runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val name = "HudCenter_nhatky_$stamp.txt"
                val text = "KHOI DONG\n$boots\n\nCAC BUOC\n$steps\n\n" + DiagnosticLog.readAll(context)
                if (share) shareIntent(context, name, text) else save(context, name, text)
            }
            activity.runOnUiThread {
                result.onSuccess { value ->
                    if (value is Intent) {
                        runCatching { activity.startActivity(value) }
                            .onFailure { toast(context, context.getString(R.string.diagnostic_failed, it.toString())) }
                    } else {
                        toast(context, context.getString(R.string.diagnostic_saved, value))
                    }
                }.onFailure {
                    toast(context, context.getString(R.string.diagnostic_failed, it.toString()))
                }
            }
        }
    }

    private fun save(context: Context, name: String, text: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = checkNotNull(
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            )
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(text.toByteArray()) }
            return "Download/$name"
        }
        val file = File(checkNotNull(context.getExternalFilesDir(null)), name)
        file.writeText(text)
        return file.absolutePath
    }

    private fun shareIntent(context: Context, name: String, text: String): Intent {
        val dir = File(context.cacheDir, "diagnostic").apply {
            deleteRecursively()
            mkdirs()
        }
        val file = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, name)
    }

    private fun openDeveloperOptions(activity: Activity) {
        val result = runCatching {
            activity.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        }
        DiagnosticLog.log(
            activity,
            "DEV_OPTIONS_OPEN success=${result.isSuccess} error=${result.exceptionOrNull()}"
        )
        if (result.isFailure) {
            toast(activity, activity.getString(R.string.diagnostic_developer_unavailable))
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
