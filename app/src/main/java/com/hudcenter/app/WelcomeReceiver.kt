package com.hudcenter.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Chao chu xe moi lan box khoi dong. */
class WelcomeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BootGuard.keepAlive(context)
        Welcome.showAtBoot(context)
    }
}
