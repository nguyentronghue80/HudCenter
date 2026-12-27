package com.hudcenter.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.example.gpsspeedoverlay.SpeedBoot

/**
 * Noi duy nhat nhan tin hieu khoi dong. Chay ca truoc khi mo khoa may: luc do chi vong
 * toc do duoc phep chay, vi cai dat cua cac phan khac chua doc duoc.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        BootGuard.keepAlive(context)
        Coordinator.step("vòng tốc độ") { SpeedBoot.start(context, action) }
        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        if (!context.getSystemService(UserManager::class.java).isUserUnlocked) return
        Coordinator.onBoot(context.applicationContext, action)
    }
}
