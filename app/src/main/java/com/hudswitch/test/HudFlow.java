package com.hudswitch.test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Display decisions, independent of the vendor launcher and Android callbacks. */
final class HudFlow {
    static List<String> candidates(String recent, String fallback, Predicate<String> available) {
        List<String> order = new ArrayList<>();
        if (recent != null && available.test(recent)) order.add(recent);
        if (fallback != null && !order.contains(fallback) && available.test(fallback)) order.add(fallback);
        return order;
    }

    static List<String> returnOrder(List<String> pending, String front) {
        List<String> order = new ArrayList<>(pending);
        if (front != null) {
            order.remove(front);
            order.add(front);
        }
        return order;
    }

    private boolean home;
    private boolean attempted;
    private long homeSince;
    static final long SETTLE_MS = 450;

    void restored(long now) { homeSince = now; home = attempted = true; }

    void reset() { home = attempted = false; }

    // Only recover after Home has settled. Do not fight the user opening another app.
    boolean recover(long now, boolean carHome, boolean hudLost) {
        if (!carHome) { reset(); return false; }
        if (!home) { home = true; homeSince = now; }
        if (!hudLost || attempted || now - homeSince < SETTLE_MS) return false;
        attempted = true;
        return true;
    }
}
