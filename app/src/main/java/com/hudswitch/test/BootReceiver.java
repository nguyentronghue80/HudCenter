package com.hudswitch.test;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the floating button back after the box boots or the app is updated. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        com.hudcenter.app.BootGuard.keepAlive(c);
        Hud hud = Hud.get(c);
        String why = Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()) ? "Vừa cập nhật app" : "Box vừa khởi động";
        if (!hud.autoStart) hud.log(why + ": tự khởi động đang tắt");
        else hud.log(why + ": " + (FloatService.start(c) ? "đã bật nút nổi" : "KHÔNG bật được nút nổi"));
    }
}
