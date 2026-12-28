package com.hudswitch.test;

import java.util.List;

final class DisplayRoute {
    final int id;
    final String key;
    final boolean wifi;
    DisplayRoute(int id, String key, boolean wifi) {
        this.id = id;
        this.key = key;
        this.wifi = wifi;
    }

    // Lock an active session to its display. On reconnect allow a new ID only
    // when the previous name and type identify a single candidate.
    static int select(List<DisplayRoute> screens, int pinned, String remembered, boolean active) {
        int matches = 0, result = -1, wireless = 0, wifiId = -1;
        for (DisplayRoute s : screens) {
            if (remembered != null && !remembered.equals(s.key)) continue;
            if (s.id == pinned) return pinned;
            result = s.id;
            matches++;
            if (s.wifi) { wireless++; wifiId = s.id; }
        }
        if (active) return -1;
        if (matches == 1) return result;
        return wireless == 1 ? wifiId : -1;
    }

    static void recordReturn(List<String> pending, String component, boolean accepted) {
        if (accepted) pending.remove(component);
    }
}
