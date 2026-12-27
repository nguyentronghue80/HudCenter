package com.hudcenter.app

import android.view.View

/** Mot muc trong man hinh cai dat chung. View chi tao khi muc duoc mo lan dau. */
abstract class Panel(@JvmField val host: HomeActivity) {
    abstract fun createView(): View

    /** Muc dang hien va app dang o truoc mat nguoi dung. */
    open fun onShow() {}
    open fun onHide() {}
    open fun onDestroy() {}
}
