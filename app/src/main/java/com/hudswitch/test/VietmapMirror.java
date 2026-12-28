package com.hudswitch.test;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** VietMap accessibility reader with optional photo fallback. Main thread only. */
public final class VietmapMirror {
    static VietmapMirror instance;
    /** Android 13 allows a screenshot every 333 ms; stay clear of that to keep the box cool. */
    private static final long INTERVAL_MS = 500;
    /** Anything larger is the app itself, not a floating window. */
    private static final float MAX_AREA = 0.6f;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Set<String> packages = new HashSet<>();
    private final AccessibilityService service;
    private final Hud hud;
    private CopyView view;
    private View preview;
    void attachPreview(View v) { preview = v; redraw(); }
    void redraw() {
        if (preview != null) preview.invalidate();
        if (view != null) view.invalidate();
    }
    void previewSign(Canvas canvas, int w, int h) {
        if (active && mode == SignCrop.MODE && view != null) view.drawSign(canvas,w,h,true);
    }
    private final WindowManager carWm;
    private WindowManager hudWm;
    private int shownOn = -1;
    private boolean active;
    /** A screenshot was asked for and has not come back: never queue a second one. */
    private boolean pending;
    private long askedAt;
    private static final long PENDING_LIMIT_MS = 5000;
    

    public VietmapMirror(AccessibilityService s) {
        service = s;
        hud = Hud.get(s);
        carWm = s.getSystemService(WindowManager.class);
        instance = this;
        hud.log("Quyền Trợ năng: đã bật");
        sync();
    }

    /** The accessibility service is going away. */
    public void close() {
        if (instance == this) instance = null;
        stop();
        hud.log("Quyền Trợ năng: đã tắt");
    }

    /** Starts or stops copying to match the current mode and settings. */
    void sync() {
        Display d = hud.isExtend() && hud.vietmapOnHud ? hud.hudDisplay() : null;
        if (d == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) { stop(); return; }
        if (active && shownOn == d.getDisplayId() && mode == hud.vietMode) return;
        stop();
        try {
            findPackages();
            Context c = service.createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
            hudWm = c.getSystemService(WindowManager.class);
            view = new CopyView(c);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
            lp.setFitInsetsTypes(0);
            hudWm.addView(view, lp);
        } catch (RuntimeException e) {
            view = null;
            hud.log("LỖI chiếu cửa sổ nổi: " + e);
            return;
        }
        shownOn = d.getDisplayId();
        active = true;
        mode = hud.vietMode; started = clock(); scans = requests = windows = readable = labels = nodes = 0; details = "";
        state("Đang kiểm tra VietMap…");
        main.post(tick);
    }

    private void stop() {
        active = scheduled = false;
        redraw();
        cancelPhoto(); current.clear(); main.removeCallbacks(expire);
        state("Chờ bật Extend và VietMap trên HUD");
        shownOn = -1;
        main.removeCallbacks(tick);
        if (view != null) {
            try { hudWm.removeViewImmediate(view); } catch (RuntimeException ignored) { } // HUD already gone
            view.show(null, null, null);
            view = null;
        }
    }

    private static boolean isVietmap(CharSequence s) {
        return s != null && s.toString().toLowerCase(Locale.ROOT).replace(" ", "").contains("vietmap");
    }

    private void findPackages() {
        packages.clear();
        PackageManager pm = service.getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (isVietmap(r.activityInfo.packageName) || isVietmap(r.loadLabel(pm)))
                packages.add(r.activityInfo.packageName);
    }

    String status = "Chờ bật Extend và VietMap trên HUD";
    private int mode, requests, scans, nodes, labels, readable, windows;
    private long generation, started, lastScan, lastPhoto = -1000;
    private boolean scheduled;
    private String details = "";
    private List<Rect> current = new ArrayList<>();
    private final Runnable expire = () -> {
        if (view != null) view.show(null, null, null);
        state("VietMap • đã ẩn dữ liệu quá hạn");
    };

    String diagnostic() {
        if (Build.VERSION.SDK_INT < 30) return "Cần Android 11 trở lên.";
        if (!active) return status;
        return status + "\nTrong " + ((clock()-started)/1000) + " giây • " + scans + " lần kiểm tra"
            + "\nCửa sổ nổi: " + windows + " • đọc được: " + readable
            + "\nNút đã xét: " + nodes + " • nhãn: " + labels
            + "\nYêu cầu chụp ảnh: " + requests
            + "\n" + details + (mode == SignCrop.MODE ? "Chỉ chiếu vùng biển tròn. Dùng Căn biển để chỉnh." : "\nChỉ nhận giới hạn tốc độ và khoảng cách camera có nhãn rõ. Các biểu tượng khác có thể không hiện. Chọn Chỉ dùng ảnh để xem đầy đủ.");
    }

    private static long clock() { return android.os.SystemClock.uptimeMillis(); }
    private void state(String s) {
        if (!s.equals(status)) {
            status = s;
            hud.changed();
        }
    }

    public void onEvent(android.view.accessibility.AccessibilityEvent e) {
        if (!active || mode >= 2 || scheduled) return;
        CharSequence pkg = e.getPackageName();
        if (e.getEventType() != android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED
                && !isVietmap(pkg) && (pkg == null || !packages.contains(pkg.toString()))) return;
        scheduled = true;
        main.removeCallbacks(tick);
        main.postDelayed(tick, Math.max(40, lastScan + 130 - clock()));
    }

    private void visit(AccessibilityNodeInfo n, VietData data, int depth) {
        if (n == null || n.isPassword()) return;
        if (depth > 12 || nodes >= 96) { data.ambiguous = true; return; }
        nodes++;
        if (n.isVisibleToUser()) {
            String id = n.getViewIdResourceName();
            data.add(id, n.getContentDescription());
            data.add(id, n.getText());
        }
        int count = n.getChildCount();
        if (count > 48) data.ambiguous = true;
        for (int i=0; i<Math.min(count,48) && nodes<96; i++) {
            AccessibilityNodeInfo child = n.getChild(i);
            try { visit(child, data, depth+1); }
            finally { if (child != null) child.recycle(); }
        }
        if (nodes >= 96) data.ambiguous = true;
    }

    private void tick() {
        scheduled = false;
        if (!active || Build.VERSION.SDK_INT < 30) return;
        lastScan = clock();
        scans++;
        try { scan(); }
        catch (RuntimeException e) {
            cancelPhoto();
            clear();
            state("VietMap • lỗi đọc " + e.getClass().getSimpleName());
        }
        main.postDelayed(tick, mode >= 2 || (mode == 0 && readable != windows) ? 500 : 1500);
    }

    private void cancelPhoto() { generation++; pending = false; }
    private void clear() {
        main.removeCallbacks(expire);
        view.show(null,null,null);
    }
    private void fresh() {
        main.removeCallbacks(expire);
        main.postDelayed(expire, 2300);
    }

    @androidx.annotation.RequiresApi(30)
    private void scan() {
        Rect screen = carWm.getMaximumWindowMetrics().getBounds();
        List<Rect> found = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        nodes = labels = readable = windows = 0;
        details = "";
        for (AccessibilityWindowInfo w : service.getWindows()) {
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            if (mode == SignCrop.MODE && !screen.contains(r)) continue;
            if (!r.intersect(screen) || r.width()*(float)r.height() >= MAX_AREA*screen.width()*screen.height()) continue;
            AccessibilityNodeInfo root = w.getRoot();
            try {
                CharSequence pkg = root == null ? null : root.getPackageName();
                if (pkg == null ? !isVietmap(w.getTitle()) : !packages.contains(pkg.toString()) && !isVietmap(pkg)) continue;
                if (mode == SignCrop.MODE) {
                    windows++;
                    details += "Cửa sổ " + r.width() + " × " + r.height() + " px\n";
                    if (SignCrop.of(r.width(), r.height(), hud.crop) != null) found.add(r);
                    continue;
                }
                found.add(r);
                windows++;
                VietData data = new VietData();
                if (mode < 2) visit(root, data, 0);
                labels += data.labels;
                String line = data.display();
                texts.add(line);
                if (!line.isEmpty()) readable++;
                details += "#" + windows + " • " + (mode == 2 ? "Ảnh" : data.ambiguous ? "Nhãn chưa rõ" :
                        line.isEmpty() ? "Thiếu nhãn" : line.replace("\n"," · ")) + "\n";
            } finally { if (root != null) root.recycle(); }
        }
        if (mode == SignCrop.MODE && found.size() != 1) {
            cancelPhoto();
            clear();
            current = new ArrayList<>();
            state(windows == 0 ? "Chưa thấy bong bóng VietMap trên màn hình xe" :
                "Chưa xác định được một bong bóng ngang. Hãy mở thanh VietMap như ảnh mẫu.");
            return;
        }
        if (!found.equals(current)) {
            cancelPhoto();
            clear();
            current = found;
        }
        if (found.isEmpty()) {
            state("VietMap • chưa thấy bong bóng trên màn hình xe");
            return;
        }
        if (mode != SignCrop.MODE && !VietData.usePhoto(mode, windows, readable)) {
            cancelPhoto();
            if (readable == 0) {
                clear();
                state("Chỉ đọc • chưa có nhãn phù hợp, không chụp ảnh");
            } else {
                view.direct(texts, found, screen);
                fresh();
                state("Đọc trực tiếp • " + readable + "/" + windows + " bong bóng • không chụp ảnh");
            }
            return;
        }
        if (view.lines != null) clear();
        long now = clock();
        if (pending && now - askedAt < PENDING_LIMIT_MS || now - lastPhoto < INTERVAL_MS) return;
        pending = true;
        lastPhoto = askedAt = now;
        long ticket = ++generation;
        requests++;
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.getMainExecutor(), new AccessibilityService.TakeScreenshotCallback() {
            @Override public void onSuccess(AccessibilityService.ScreenshotResult s) {
                try (HardwareBuffer b = s.getHardwareBuffer()) {
                    if (ticket != generation || !active) return;
                    pending = false;
                    if (clock() - askedAt > 1800) return;
                    Bitmap frame = Bitmap.wrapHardwareBuffer(b, s.getColorSpace());
                    if (frame == null) return;
                    if (mode == SignCrop.MODE && (frame.getWidth() != screen.width() ||
                            frame.getHeight() != screen.height() || screen.left != 0 || screen.top != 0)) {
                        frame.recycle();
                        clear();
                        state("Kích thước màn hình đã đổi • chờ khung hình đúng");
                        return;
                    }
                    view.show(frame, found, screen);
                    fresh();
                    state(mode == SignCrop.MODE ? "Chỉ chiếu biển giới hạn • kiểm tra vùng cắt trong Căn biển" : mode == 2 ? "Đang dùng ảnh" : "Ảnh dự phòng • thiếu nhãn hoặc dữ liệu chưa rõ");
                } catch (RuntimeException ignored) {
                    if (ticket == generation) state("VietMap • lỗi ảnh");
                }
            }
            @Override public void onFailure(int code) {
                if (ticket == generation) {
                    pending = false;
                    state("VietMap • lỗi chụp " + code);
                }
            }
        });
    }

    /** Draws each copied window at the same relative place and proportion as on the car screen. */
    private final class CopyView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap shot;
        private List<Rect> parts;
        private Rect car;

        CopyView(Context c) { super(c); }

        private List<String> lines;
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        void direct(List<String> text, List<Rect> bounds, Rect screen) {
            if (text.equals(lines) && bounds.equals(parts) && screen.equals(car)) return;
            if (shot != null) { shot.recycle(); shot = null; }
            lines = text;
            parts = bounds;
            car = screen;
            invalidate();
        }

        private void drawText(Canvas c, Rect r, String text) {
            if (text.isEmpty()) return;
            String[] rows = text.split("\n");
            float size = Math.min(getHeight()*.07f, getWidth()*.045f);
            ink.setFakeBoldText(true);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTextSize(size);
            float widest = 0;
            for (String row : rows) widest = Math.max(widest, ink.measureText(row));
            float w = widest + size*1.25f, h = size*(.55f + 1.23f*rows.length);
            float x = Math.max(0,Math.min(getWidth()-w,r.exactCenterX()/car.width()*getWidth()-w/2));
            float y = Math.max(0,Math.min(getHeight()-h,r.exactCenterY()/car.height()*getHeight()-h/2));
            ink.setColor(0xf0101620);
            c.drawRoundRect(x,y,x+w,y+h,size*.5f,size*.5f,ink);
            for (int i=0;i<rows.length;i++) {
                ink.setColor(rows[i].startsWith("Camera") ? 0xffffcd59 : 0xffffffff);
                c.drawText(rows[i],x+w/2,y+size*(1.23f+i*1.23f),ink);
            }
        }

        void show(Bitmap b, List<Rect> r, Rect screen) {
            if (b == null && shot == null && lines == null) return;
            lines = null;
            Bitmap old = shot;
            shot = b;
            if (preview != null) preview.invalidate();
            parts = r;
            car = screen;
            invalidate();
            // Each full-screen shot holds about 8 MB of graphics memory. Left to the garbage
            // collector they pile up, which can bring down the whole box.
            if (old != null) old.recycle();
        }

        private final android.graphics.Path mask = new android.graphics.Path();
        private final Rect sample = new Rect();
        private final RectF output = new RectF();

        void drawSign(Canvas c, int width, int height, boolean preview) {
            if (shot == null || parts.size() != 1 || width <= 0 || height <= 0) return;
            Rect r = parts.get(0);
            SignCrop crop = SignCrop.of(r.width(), r.height(), hud.crop);
            if (crop == null) return;
            int left = r.left + crop.x, top = r.top + crop.y;
            sample.set(left, top, left + crop.size, top + crop.size);
            float scale = Math.min(width/(float)car.width(), height/(float)car.height());
            float side = Math.min(width, height);
            if (!preview) side = Math.min(side, crop.size * scale * hud.crop[3] / 100f);
            float half = side/2;
            float cx = preview ? width/2f : Math.max(half, Math.min(width-half, sample.exactCenterX()/car.width()*width));
            float cy = preview ? height/2f : Math.max(half, Math.min(height-half, sample.exactCenterY()/car.height()*height));
            output.set(cx-half, cy-half, cx+half, cy+half);
            mask.rewind();
            mask.addCircle(cx,cy,half,android.graphics.Path.Direction.CW);
            int save = c.save();
            c.clipPath(mask);
            c.drawBitmap(shot, sample, output, paint);
            c.restoreToCount(save);
        }

        @Override protected void onDraw(Canvas c) {
            if (lines != null) {
                for (int i=0;i<lines.size();i++) drawText(c,parts.get(i),lines.get(i));
                return;
            }
            if (shot == null) return;
            if (mode == SignCrop.MODE) { drawSign(c,getWidth(),getHeight(),false); return; }
            float k = Math.min(getWidth() / (float) car.width(), getHeight() / (float) car.height());
            for (Rect r : parts) {
                float w = r.width() * k, h = r.height() * k;
                float x = Math.max(0, Math.min(r.exactCenterX() / car.width() * getWidth() - w / 2, getWidth() - w));
                float y = Math.max(0, Math.min(r.exactCenterY() / car.height() * getHeight() - h / 2, getHeight() - h));
                output.set(x, y, x + w, y + h);
                c.drawBitmap(shot, r, output, paint);
            }
        }
    }
}
