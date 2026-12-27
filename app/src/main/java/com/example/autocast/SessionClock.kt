package com.example.autocast

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/**
 * Dong ho cho cac phien thao tac. Box khoi dong voi gio he thong sai roi moi
 * nhay den gio dung, nen khong duoc dung System.currentTimeMillis().
 */
object SessionClock {
    fun now(): Long = SystemClock.elapsedRealtime()

    /** Doi sau moi lan khoi dong; phien cua lan khoi dong truoc la vo hieu. */
    fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
