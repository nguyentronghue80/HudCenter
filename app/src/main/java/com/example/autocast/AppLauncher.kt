package com.example.autocast

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo

object AppLauncher {

    data class LaunchResult(
        val success: Boolean,
        val resolvedLabel: String? = null
    )

    fun launchByUserName(context: Context, userName: String): LaunchResult {
        val query = userName.trim()
        if (query.isEmpty()) return LaunchResult(false)

        val pm = context.packageManager

        // Ho tro truong hop nguoi dung nhap package name truc tiep.
        pm.getLaunchIntentForPackage(query)?.let { launchIntent ->
            return if (startLaunchIntent(context, launchIntent)) {
                LaunchResult(true, query)
            } else {
                LaunchResult(false)
            }
        }

        val launcherQuery = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            PackageManager.MATCH_ALL
        } else {
            0
        }
        val candidates = runCatching {
            pm.queryIntentActivities(launcherQuery, flags)
        }.getOrDefault(emptyList())
            .filter { it.activityInfo?.packageName != context.packageName }

        val normalizedQuery = normalize(query)
        val exact = candidates.firstOrNull { info ->
            normalize(loadLabel(pm, info)) == normalizedQuery
        }

        val containsMatches = if (exact == null) {
            candidates.filter { info ->
                val label = normalize(loadLabel(pm, info))
                label.isNotBlank() &&
                    (label.contains(normalizedQuery) || normalizedQuery.contains(label))
            }
        } else {
            emptyList()
        }

        val chosen = exact ?: containsMatches.singleOrNull() ?: return LaunchResult(false)
        val packageName = chosen.activityInfo?.packageName ?: return LaunchResult(false)
        val launchIntent = pm.getLaunchIntentForPackage(packageName) ?: return LaunchResult(false)

        return if (startLaunchIntent(context, launchIntent)) {
            LaunchResult(true, loadLabel(pm, chosen))
        } else {
            LaunchResult(false)
        }
    }

    private fun startLaunchIntent(context: Context, intent: Intent): Boolean {
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        return runCatching {
            context.startActivity(intent)
        }.isSuccess
    }

    private fun loadLabel(pm: PackageManager, info: ResolveInfo): String =
        runCatching { info.loadLabel(pm)?.toString().orEmpty() }.getOrDefault("")

    private fun normalize(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")
}
