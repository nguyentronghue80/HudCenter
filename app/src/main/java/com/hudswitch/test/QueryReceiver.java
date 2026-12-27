package com.hudswitch.test;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The speed circle asks where to draw when it starts; answer with the current mode. */
public class QueryReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { Hud.get(c).syncOverlays(); }
}
