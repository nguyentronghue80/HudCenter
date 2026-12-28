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
        val action = intent.action ?: return
        val quick = action == BootPolicy.QUICK || action == BootPolicy.HTC
        if (!quick && action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        BootGuard.keepAlive(context)
        val locked = action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
                !context.getSystemService(UserManager::class.java).isUserUnlocked
        if (!locked && action != Intent.ACTION_MY_PACKAGE_REPLACED && !BootGuard.acceptStartup(context, quick)) {
            Coordinator.note(context, "Bỏ qua tín hiệu khởi động trùng: $action")
            return
        }
        Coordinator.step("vòng tốc độ") { SpeedBoot.start(context, action) }
        if (locked) return
        Coordinator.onBoot(context.applicationContext, action)
    }
}
