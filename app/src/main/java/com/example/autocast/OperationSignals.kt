package com.example.autocast

import android.content.Context
import android.content.Intent

object OperationSignals {
    const val ACTION_OPERATION_FINISHED = "com.example.autocast.OPERATION_FINISHED"
    const val EXTRA_CONNECTED = "connected"
    const val EXTRA_HUD_NAME = "hud_name"

    fun sendFinished(context: Context, connected: Boolean, hudName: String?) {
        val intent = Intent(ACTION_OPERATION_FINISHED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONNECTED, connected)
            putExtra(EXTRA_HUD_NAME, hudName.orEmpty())
        }
        context.sendBroadcast(intent)
    }
}
