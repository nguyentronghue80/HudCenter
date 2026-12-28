package com.hudcenter.app

internal object BootPolicy {
    const val QUICK = "android.intent.action.QUICKBOOT_POWERON"
    const val HTC = "com.htc.intent.action.QUICKBOOT_POWERON"

    // Some launchers emit both quick boot and BOOT_COMPLETED. A later quick
    // wake may reuse the same kernel boot counter and must still be handled.
    fun accept(boot: Int, previous: Int, now: Long, last: Long, quick: Boolean): Boolean {
        if (boot != previous || last < 0 || now < last) return true
        if (now - last < 90_000L) return false
        return quick || boot < 0
    }
}
