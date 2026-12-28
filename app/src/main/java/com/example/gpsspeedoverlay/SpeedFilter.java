package com.example.gpsspeedoverlay;

import java.util.function.ToDoubleBiFunction;

/** All timestamps use elapsedRealtimeNanos, including the age check on delivery. */
final class SpeedFilter<P> {
    static final long TIMEOUT = 3_500_000_000L;
    private final ToDoubleBiFunction<P,P> distance;
    private P anchor;
    private long anchorAt, newest, speedAt;
    private double anchorError, speed = Double.NaN;

    SpeedFilter(ToDoubleBiFunction<P,P> distance) { this.distance = distance; }

    void clear() {
        anchor = null;
        speed = Double.NaN;
        // Keep newest to reject late callbacks even after a timeout.
    }

    double value(long now) {
        if (!Double.isNaN(speed) && now - speedAt >= TIMEOUT) clear();
        return speed;
    }

    long remainingMs(long now) {
        if (Double.isNaN(value(now))) return 0;
        return (TIMEOUT - (now - speedAt) + 999999) / 1000000;
    }

    void accept(long now, long time, P point, double error, double mps, double speedError) {
        value(now);
        if (time <= newest || time > now || now - time >= TIMEOUT) return;
        if (!Double.isNaN(error) && (error < 0 || error > 100)) return;
        newest = time;
        boolean reliable = error >= 0 && error <= 30;
        double raw;
        if (!Double.isNaN(mps)) {
            if (mps < 0 || mps * 3.6 > 300) return;
            raw = mps * 3.6;
            if (raw < 1.5 || (raw < 5 && mps <= speedError)) raw = 0;
            anchor = reliable ? point : null;
        } else {
            if (!reliable) { anchor = null; return; }
            long dt = time - anchorAt;
            if (anchor != null && dt < 300_000_000L) return;
            raw = Double.NaN;
            if (anchor != null && dt < TIMEOUT) {
                double meters = distance.applyAsDouble(anchor, point);
                // Do not convert motion within the GPS uncertainty into a speed spike.
                if (meters > Math.hypot(anchorError, error)) raw = meters * 3.6e9 / dt;
            }
            if (!Double.isFinite(raw) || raw > 300) {
                if (anchor == null || dt >= TIMEOUT) {
                    anchor = point;
                    anchorAt = time;
                    anchorError = error;
                }
                return;
            }
            // A single position jump cannot instantly accelerate a stopped car.
            // Keep the previous anchor so the next good fix can recover.
            double elapsed = (time - speedAt) / 1e9;
            if (Double.isFinite(speed) && raw - speed > 3.6 * (5 + 12 * elapsed)) return;
            anchor = point;
            if (raw < 3) raw = 0;
        }
        anchorAt = time;
        anchorError = error;
        if (Double.isNaN(speed) || speed == 0 || raw == 0) speed = raw;
        else speed += (raw - speed) * (1 - Math.exp(-(time - speedAt) / 800_000_000.0));
        speedAt = time;
    }
}
