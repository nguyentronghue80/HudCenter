package com.hudswitch.test;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int PROBE_WAIT_MS = 2500;
    private Hud hud;
    private LinearLayout root, displayList;
    private boolean sentHome;
    private TextView verdict, logView;
    private Button duplicate, extend, pickHud, floating, speed, vietmap, autoStart, restore, access, shortList;
    private TextView overlayNote;
    private final Runnable refresh = this::refresh;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        hud = Hud.get(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Color.rgb(16, 20, 24));
        scroll.addView(root);
        setContentView(scroll);

        heading("1. Kết nối HUD");
        verdict = text(17);
        displayList = new LinearLayout(this);
        displayList.setOrientation(LinearLayout.VERTICAL);
        root.addView(displayList);
        row(button("Mở cài đặt Miracast", v -> open(new Intent(Settings.ACTION_CAST_SETTINGS))),
            button("KIỂM TRA HUD", v -> probe()));

        heading("2. Chế độ hiển thị");
        duplicate = button("DUPLICATE\nHUD giống màn hình xe", v -> hud.duplicate());
        extend = button("", v -> {
            if (hud.hudApp == null) Picker.show(this, false); else hud.extend(hud.hudApp);
        });
        row(duplicate, extend);
        pickHud = button("Chọn app khác cho HUD", v -> Picker.show(this, false));
        floating = button("", v -> toggleFloat());
        row(pickHud, floating);

        heading("3. Cài đặt (bấm để đổi)");
        shortList = button("", v -> Picker.choose(this));
        row(shortList);
        speed = button("", v -> { hud.speedOnHud = !hud.speedOnHud; hud.save(); });
        autoStart = button("", v -> { hud.autoStart = !hud.autoStart; hud.save(); });
        vietmap = button("", v -> { hud.vietmapOnHud = !hud.vietmapOnHud; hud.save(); });
        restore = button("", v -> { hud.restore = !hud.restore; hud.save(); });
        row(speed, vietmap);
        row(autoStart, restore);
        overlayNote = text(15);
        access = button("Bật quyền Trợ năng cho VietMap", v -> {
            hud.log("Trong Trợ năng, bật \"HUD Center – chiếu cửa sổ nổi\". Nếu bị mờ: Cài đặt > Ứng dụng > HUD Center > ⋮ > Cho phép chế độ cài đặt bị hạn chế.");
            open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        row(access);

        heading("4. Âm thanh");
        row(button("Phát tiếng thử", v -> beep()));

        heading("5. Kết quả (chụp ảnh phần này)");
        logView = text(14);
        logView.setTextIsSelectable(true);
        if (!hud.described) {
            hud.described = true;
            hud.log("Máy: " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            hud.log("Hỗ trợ app trên màn hình phụ: " + (getPackageManager()
                    .hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS) ? "CÓ" : "KHÔNG"));
            for (String s : Hud.names(hud.displays())) hud.log("Màn hình: " + s);
        }
        hud.listeners.add(refresh);
    }

    @Override protected void onResume() {
        super.onResume();
        // Android may open us on whichever screen was last in focus; the HUD has no touch, so come back.
        if (!sentHome && getWindowManager().getDefaultDisplay().getDisplayId() != Hud.CAR) {
            sentHome = true;
            hud.openController();
        }
        refresh();
    }

    @Override protected void onDestroy() {
        hud.listeners.remove(refresh);
        Picker.close();
        super.onDestroy();
    }

    private void refresh() {
        Display target = hud.hudDisplay();
        displayList.removeAllViews();
        for (Display d : hud.displays()) {
            boolean car = d.getDisplayId() == Hud.CAR;
            boolean isHud = target != null && d.getDisplayId() == target.getDisplayId();
            Button b = button((car ? "[XE] " : isHud ? "[HUD] " : "[Bấm để chọn làm HUD] ") + Hud.describe(d),
                    v -> { if (!car) hud.choose(d.getDisplayId()); });
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            displayList.addView(b);
        }
        verdict.setText(target == null
                ? "Box chưa nhận màn hình thứ hai. Nếu HUD đang có hình mà vẫn thấy dòng này, Miracast của box chỉ quay màn hình rồi gửi đi."
                : "Đã thấy màn hình thứ hai. Bấm KIỂM TRA HUD để thử.");
        verdict.setTextColor(target == null ? Color.rgb(255, 183, 77) : Color.rgb(129, 199, 132));
        extend.setText("EXTEND\n" + (hud.hudApp == null ? "Chọn app cho HUD" : hud.label(hud.hudApp) + " trên HUD"));
        mark(duplicate, !hud.isExtend());
        mark(extend, hud.isExtend());
        speed.setText("Vòng tốc độ GPS khi Extend\nhiện ở " + (hud.speedOnHud ? "HUD" : "MÀN HÌNH XE"));
        autoStart.setText("Khởi động cùng box\n" + (hud.autoStart ? "BẬT" : "TẮT"));
        vietmap.setText("VietMap Live khi Extend\nhiện ở " + (hud.vietmapOnHud ? "HUD (bản sao)" : "MÀN HÌNH XE"));
        int n = hud.listedCount();
        shortList.setText("Chọn app cho danh sách khi giữ nút nổi\n" + (n == 0 ? "Chưa chọn: đang hiện tất cả" : "Đã chọn " + n + " app"));
        restore.setText("Nhớ chế độ và app lần trước\n" + (hud.restore ? "BẬT" : "TẮT"));
        mark(vietmap, hud.vietmapOnHud);
        mark(restore, hud.restore);
        boolean needAccess = hud.vietmapOnHud && MirrorService.instance == null;
        access.setVisibility(needAccess ? View.VISIBLE : View.GONE);
        mark(speed, hud.speedOnHud);
        mark(autoStart, hud.autoStart);
        String note = (needAccess ? "VietMap Live cần quyền Trợ năng để chiếu lên HUD.\n" : "") + (hud.autoStart && !Settings.canDrawOverlays(this)
                ? "Để tự khởi động, hãy bấm \"Bật nút nổi\" và cấp quyền hiển thị trên ứng dụng khác." : "");
        overlayNote.setText(note.trim());
        overlayNote.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
        floating.setText(FloatService.running ? "Tắt nút nổi" : "Bật nút nổi");
        logView.setText(hud.log);
    }

    /** Puts our own window on the HUD, then moves it to the car, checking where it really landed. */
    private void probe() {
        Display d = hud.hudDisplay();
        if (d == null) { hud.log("Chưa thấy HUD. Hãy kết nối Miracast trước."); return; }
        int id = d.getDisplayId();
        Intent i = new Intent(this, ProbeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        hud.log("— Kiểm tra HUD —");
        if (!hud.launch(i, id, "cửa sổ thử")) return;
        hud.main.postDelayed(() -> {
            boolean onHud = landed(id);
            hud.log((onHud ? "ĐẠT" : "KHÔNG ĐẠT") + ": đưa cửa sổ lên HUD" + actual());
            hud.launch(i, Hud.CAR, "cửa sổ thử");
            hud.main.postDelayed(() -> {
                boolean onCar = landed(Hud.CAR);
                hud.log((onHud && onCar ? "ĐẠT" : "KHÔNG ĐẠT") + ": chuyển cửa sổ từ HUD về xe" + actual());
                if (ProbeActivity.current != null) ProbeActivity.current.finishAndRemoveTask();
            }, PROBE_WAIT_MS);
        }, PROBE_WAIT_MS);
    }

    private static boolean landed(int id) {
        return ProbeActivity.current != null && ProbeActivity.current.displayId() == id;
    }

    private static String actual() {
        return ProbeActivity.current == null ? " (cửa sổ không mở được)" : " (thực tế ở ID " + ProbeActivity.current.displayId() + ")";
    }

    private static void mark(Button b, boolean active) {
        b.setBackgroundTintList(ColorStateList.valueOf(active ? Color.rgb(0, 131, 143) : Color.rgb(66, 74, 80)));
    }

    private void toggleFloat() {
        Intent s = new Intent(this, FloatService.class);
        if (FloatService.running) { stopService(s); return; }
        if (!Settings.canDrawOverlays(this)) {
            hud.log("Hãy bật quyền \"Hiển thị trên ứng dụng khác\" rồi quay lại bấm lần nữa.");
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        FloatService.start(this);
        hud.main.postDelayed(hud::changed, 500);
    }

    private void open(Intent i) {
        try { startActivity(i); }
        catch (ActivityNotFoundException | SecurityException e) { hud.log("Box không có màn hình cài đặt này: " + i.getAction()); }
    }

    /** One second of 660 Hz on the media stream, then reports where Android routed it. */
    private void beep() {
        int rate = 44100;
        short[] pcm = new short[rate];
        for (int i = 0; i < pcm.length; i++) {
            double fade = Math.min(1, Math.min(i, pcm.length - i) / 2000.0);
            pcm[i] = (short) (Math.sin(2 * Math.PI * 660 * i / rate) * 9000 * fade);
        }
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length * 2).build();
        t.write(pcm, 0, pcm.length);
        t.play();
        hud.main.postDelayed(() -> {
            AudioDeviceInfo r = t.getRoutedDevice();
            hud.log("Tiếng đang phát ra: " + (r == null ? "không rõ" : audioName(r)));
            StringBuilder all = new StringBuilder();
            for (AudioDeviceInfo d : ((AudioManager) getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS))
                all.append(all.length() == 0 ? "" : ", ").append(audioName(d));
            hud.log("Các ngõ ra âm thanh: " + all);
        }, 500);
        hud.main.postDelayed(t::release, 1500);
    }

    private static String audioName(AudioDeviceInfo d) {
        String n;
        switch (d.getType()) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: n = "loa máy"; break;
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: n = "Bluetooth"; break;
            case AudioDeviceInfo.TYPE_HDMI: n = "HDMI"; break;
            case AudioDeviceInfo.TYPE_USB_DEVICE: n = "USB"; break;
            case AudioDeviceInfo.TYPE_REMOTE_SUBMIX: n = "Miracast/chuyển hướng"; break;
            default: n = "loại " + d.getType();
        }
        return n + " [" + d.getProductName() + "]";
    }

    private void heading(String s) {
        TextView t = text(20);
        t.setText(s);
        t.setTextColor(Color.rgb(77, 208, 225));
        t.setPadding(0, dp(16), 0, dp(6));
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(Color.rgb(224, 224, 224));
        root.addView(t);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(s);
        b.setTextSize(17);
        b.setMinHeight(dp(64));
        b.setOnClickListener(l);
        return b;
    }

    private void row(Button... bs) {
        LinearLayout r = new LinearLayout(this);
        for (Button b : bs) r.addView(b, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(r);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
