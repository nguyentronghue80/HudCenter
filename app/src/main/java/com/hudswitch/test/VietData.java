package com.hudswitch.test;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parse explicit labels only. A bare speed may be GPS speed or an upcoming limit. */
final class VietData {
    private static final Pattern LIMIT = Pattern.compile(
        "(?:(?:gioi han toc do|toc do (?:toi da|gioi han|cho phep)|speed limit|gioi han)(?: hien tai)? *:? *|)([1-9][0-9]{1,2}) *(?:km/h|kmh)?");
    private static final Pattern CAMERA = Pattern.compile(
        "(?:camera(?: (?:phat nguoi|toc do|giam sat|giao thong))?|speed camera|cam toc do) *[:,-]? *(?:con |cach )?([0-9]{1,4}(?:[.,][0-9]{1,2})?) *(km|m)");
    int limit, meters = -1;
    boolean ambiguous;
    int labels;

    void add(String id, CharSequence raw) {
        if (raw == null || raw.length() > 256) return;
        String s = Normalizer.normalize(raw.toString().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ','d').replaceAll("[\\s\\u00a0]+"," ").trim();
        if (s.isEmpty()) return;
        labels++;
        String key = id == null ? "" : id.substring(id.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
        Matcher m = LIMIT.matcher(s);
        if (m.matches() && (m.start(1)>0 || key.matches("(?:tv_?)?(?:speed_?limit|limit_?speed|current_?speed_?limit)"))) {
            int v = Integer.parseInt(m.group(1));
            if (v < 10 || v > 130 || (limit != 0 && v != limit)) ambiguous = true;
            else limit = v;
            return;
        }
        m = CAMERA.matcher(s);
        if (m.matches()) {
            double value = Double.parseDouble(m.group(1).replace(',','.'));
            int v = (int)Math.round(value * ("km".equals(m.group(2)) ? 1000 : 1));
            if (v > 10000 || (meters >= 0 && v != meters)) ambiguous = true;
            else meters = v;
            return;
        }
        if (s.matches(".*[0-9].*") || s.contains("camera") || s.contains("gioi han") || s.contains("canh bao"))
            ambiguous = true;
    }
    String display() {
        if (ambiguous) return "";
        String sign = limit == 0 ? "" : "Giới hạn " + limit + " km/h";
        return meters < 0 ? sign : sign + (sign.isEmpty() ? "" : "\n") + "Camera " + meters + " m";
    }
    static boolean usePhoto(int mode, int windows, int readable) {
        return windows > 0 && (mode == 2 || (mode == 0 && readable != windows));
    }
}
