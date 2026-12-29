package com.hudswitch.test;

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
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.hudcenter.app.HomeActivity;
import com.hudcenter.app.Panel;
import com.example.autocast.R;
/** Duplicate / Extend, the floating button and what goes on the HUD. */
public final class DisplayPanel extends Panel {
    private static final int PROBE_WAIT_MS = 2500;
    private Hud hud;
    private LinearLayout root, displayList;
    private TextView verdict, logView;
    private Button vmMode, calibrate, fallback;
    private TextView vmStatus;
    private Button duplicate, extend, pickHud, floating, speed, vietmap, restore, access, shortList;
    private TextView overlayNote;
    private final Runnable refresh = this::refresh;

    public DisplayPanel(HomeActivity host) { super(host); }

    @Override public View createView() {
        hud = Hud.get(host);
        root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        ScrollView scroll = new ScrollView(host);
        scroll.addView(root);

        heading("1. Kết nối HUD");
        verdict = text(17);
        displayList = new LinearLayout(host);
        displayList.setOrientation(LinearLayout.VERTICAL);
        root.addView(displayList);
        row(button("Mở cài đặt Miracast", v -> open(new Intent(Settings.ACTION_CAST_SETTINGS))),
            button("KIỂM TRA HUD", v -> probe()));

        heading("2. Chế độ hiển thị");
        duplicate = button("DUPLICATE\nHUD giống màn hình xe", v -> hud.duplicate());
        extend = button("", v -> hud.resumeLast(() -> Picker.show(host, false)));
        row(duplicate, extend);
        pickHud = button("Chọn app khác cho HUD", v -> Picker.show(host, false));
        floating = button("", v -> toggleFloat());
        row(pickHud, floating);
        fallback = button("", v -> Picker.chooseDefault(host));
        row(fallback, button(host.getString(R.string.hud_home_car), v -> hud.homeOnCar()));
        text(15).setText(R.string.hud_last_app);

        heading("3. Cài đặt (bấm để đổi)");
        shortList = button("", v -> Picker.choose(host));
        row(shortList);
        speed = button("", v -> { hud.speedOnHud = !hud.speedOnHud; hud.save(); });
        vietmap = button("", v -> { hud.vietmapOnHud = !hud.vietmapOnHud; hud.save(); });
        restore = button("", v -> { hud.restore = !hud.restore; hud.save(); });
        row(speed, vietmap);
        vmMode = button("", v -> new androidx.appcompat.app.AlertDialog.Builder(host)
                .setTitle("VietMap Live trên HUD")
                .setSingleChoiceItems(new String[]{
                    "Tự động • dùng ảnh nếu không đọc được",
                    "Chỉ đọc trực tiếp • không chụp ảnh",
                    "Ảnh toàn bong bóng • như bản 0.4",
                    "Chỉ biển giới hạn tốc độ • cắt ảnh"
                }, hud.vietMode, (dialog, index) -> {
                    hud.vietMode = index;
                    dialog.dismiss();
                    hud.save();
                }).setNegativeButton("Đóng", null).show());
        row(vmMode, button("Chẩn đoán VietMap", v -> {
            VietmapMirror m = VietmapMirror.instance;
            new androidx.appcompat.app.AlertDialog.Builder(host).setTitle("Bong bóng VietMap Live")
                .setMessage(m == null ? "Hãy bật Trợ năng cho HUD Center." : m.diagnostic())
                .setPositiveButton("Đóng", null).show();
        }));
        calibrate = button("Căn biển • xem trước và chỉnh kích thước", v -> adjustSign());
        row(calibrate);
        vmStatus = text(15);
        row(restore);
        overlayNote = text(15);
        access = button("Bật Trợ năng cho HUD Center", v -> host.explainAccessibility());
        row(access);

        heading("4. Âm thanh");
        row(button("Phát tiếng thử", v -> beep()));

        heading("5. Kết quả (chụp ảnh phần này)");
        logView = text(14);
        logView.setTextIsSelectable(true);
        if (!hud.described) {
            hud.described = true;
            hud.log("Máy: " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            hud.log("Hỗ trợ app trên màn hình phụ: " + (host.getPackageManager()
                    .hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS) ? "CÓ" : "KHÔNG"));
            for (String s : Hud.names(hud.displays())) hud.log("Màn hình: " + s);
        }
        return scroll;
    }

    @Override public void onShow() {
        hud.listeners.add(refresh);
        refresh();
    }

    @Override public void onHide() { hud.listeners.remove(refresh); }

    @Override public void onDestroy() { Picker.close(); }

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
                ? "Chưa xác định được HUD. Kết nối Miracast hoặc chọn đúng màn hình trong danh sách trên."
                : "Đã thấy màn hình thứ hai. Bấm KIỂM TRA HUD để thử.");
        verdict.setTextColor(target == null ? Color.rgb(255, 183, 77) : Color.rgb(129, 199, 132));
        String next = hud.hudAppLabel();
        extend.setText(host.getString(R.string.hud_extend, next == null ? "Chọn app cho HUD" : next + " trên HUD"));
        fallback.setText(host.getString(R.string.hud_default_app, hud.defaultLabel()));
        duplicate.setText(hud.needsRetry() ? "DUPLICATE\nThử lại chuyển ứng dụng" : "DUPLICATE\nHUD giống màn hình xe");
        mark(duplicate, !hud.isExtend() && !hud.needsRetry());
        mark(extend, hud.isExtend());
        speed.setText(host.getString(R.string.hud_speed, hud.speedOnHud ? "HUD" : "MÀN HÌNH XE"));
        vietmap.setText(host.getString(R.string.hud_vm, hud.vietmapOnHud ? "HUD" : "MÀN HÌNH XE"));
        calibrate.setVisibility(hud.vietMode == SignCrop.MODE ? View.VISIBLE : View.GONE);
        vmMode.setText(host.getString(R.string.hud_source, hud.vietMode == SignCrop.MODE ? "Chỉ biển giới hạn" : hud.vietMode == 1 ? "Chỉ đọc trực tiếp" : hud.vietMode == 2 ? "Ảnh toàn bong bóng" : "Tự động"));
        vmStatus.setText(!hud.vietmapOnHud ? "VietMap trên HUD đang tắt" :
                VietmapMirror.instance == null ? "Cần bật Trợ năng" : VietmapMirror.instance.status);
        int n = hud.listedCount();
        shortList.setText(host.getString(R.string.hud_list, n == 0 ? "Chưa chọn: đang hiện tất cả" : "Đã chọn " + n + " app"));
        restore.setText(host.getString(R.string.hud_restore, hud.restore ? "BẬT" : "TẮT"));
        mark(vietmap, hud.vietmapOnHud);
        mark(restore, hud.restore);
        boolean needAccess = hud.windows == null;
        access.setVisibility(needAccess ? View.VISIBLE : View.GONE);
        mark(speed, hud.speedOnHud);
        String note = (needAccess ? host.getString(R.string.hud_access_note) + "\n" : "") + (hud.autoStart && !Settings.canDrawOverlays(host)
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
        Intent i = new Intent(host, ProbeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        hud.log("— Kiểm tra HUD —");
        if (!hud.launch(i, id, "cửa sổ thử")) return;
        hud.main.postDelayed(() -> {
            boolean onHud = landed(id);
            hud.log((onHud ? "ĐẠT" : "KHÔNG ĐẠT") + ": đưa cửa sổ lên HUD" + actual());
            hud.launch(i, Hud.CAR, "cửa sổ thử");
            hud.main.postDelayed(() -> {
                boolean onCar = landed(Hud.CAR);
                hud.log((onHud && onCar ? "ĐẠT" : "KHÔNG ĐẠT") + ": chuyển cửa sổ từ HUD về xe" + actual());
                ProbeActivity probe = ProbeActivity.current.get();
                if (probe != null) probe.finishAndRemoveTask();
            }, PROBE_WAIT_MS);
        }, PROBE_WAIT_MS);
    }

    private static boolean landed(int id) {
        ProbeActivity probe = ProbeActivity.current.get();
        return probe != null && probe.displayId() == id;
    }

    private static String actual() {
        ProbeActivity probe = ProbeActivity.current.get();
        return probe == null ? " (cửa sổ không mở được)" : " (thực tế ở ID " + probe.displayId() + ")";
    }

    private static void mark(Button b, boolean active) {
        b.setBackgroundTintList(ColorStateList.valueOf(active ? Color.rgb(0, 131, 143) : Color.rgb(66, 74, 80)));
    }

    private void adjustSign() {
        int[] before = hud.crop.clone();
        VietmapMirror mirror = VietmapMirror.instance;
        LinearLayout body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(6),dp(20),dp(6));
        View preview = new View(host) {
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                canvas.drawColor(Color.rgb(17,24,32));
                if (mirror != null) mirror.previewSign(canvas,getWidth(),getHeight());
            }
        };
        body.addView(preview,new LinearLayout.LayoutParams(-1,dp(90)));
        TextView note = new TextView(host);
        note.setText(R.string.hud_preview);
        body.addView(note);
        String[] names = {"Tâm ngang", "Tâm dọc", "Đường kính vùng cắt", "Kích thước trên HUD"};
        int[] min = {0,0,35,50}, max = {100,100,100,300};
        android.widget.SeekBar[] bars = new android.widget.SeekBar[4];
        for (int i=0;i<4;i++) {
            final int index=i;
            TextView label = new TextView(host);
            label.setText(host.getString(R.string.hud_crop_setting, names[i], hud.crop[i]));
            body.addView(label);
            android.widget.SeekBar bar = bars[i] = new android.widget.SeekBar(host);
            bar.setMin(min[i]);
            bar.setMax(max[i]);
            bar.setProgress(hud.crop[i]);
            bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(android.widget.SeekBar s) {}
                public void onStopTrackingTouch(android.widget.SeekBar s) {}
                public void onProgressChanged(android.widget.SeekBar s,int value,boolean user) {
                    hud.crop[index]=value;
                    label.setText(host.getString(R.string.hud_crop_setting, names[index], value));
                    if (mirror!=null) mirror.redraw();
                }
            });
            body.addView(bar,new LinearLayout.LayoutParams(-1,dp(42)));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body);
        boolean[] saved = {false};
        androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog.Builder(host)
                .setTitle("Căn biển giới hạn tốc độ").setView(scroll)
                .setPositiveButton("Lưu",(a,b)-> { saved[0]=true; hud.save(); })
                .setNegativeButton("Hủy",null).setNeutralButton("Mặc định",null).create();
        dialog.setOnDismissListener(x -> {
            if (!saved[0]) System.arraycopy(before,0,hud.crop,0,4);
            if (mirror != null) mirror.attachPreview(null);
        });
        dialog.show();
        if (mirror != null) mirror.attachPreview(preview);
        dialog.getButton(-3).setOnClickListener(x -> {
            for (int j=0;j<bars.length;j++) bars[j].setProgress(SignCrop.DEFAULTS[j]);
        });
    }

    private void toggleFloat() {
        Intent s = new Intent(host, FloatService.class);
        if (FloatService.running) { host.stopService(s); return; }
        if (!Settings.canDrawOverlays(host)) {
            hud.log("Hãy bật quyền \"Hiển thị trên ứng dụng khác\" rồi quay lại bấm lần nữa.");
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + host.getPackageName())));
            return;
        }
        FloatService.start(host);
        hud.main.postDelayed(hud::changed, 500);
    }

    private void open(Intent i) {
        try { host.startActivity(i); }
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
            for (AudioDeviceInfo d : ((AudioManager) host.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS))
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
        TextView t = new TextView(host);
        t.setTextSize(sp);
        t.setTextColor(Color.rgb(224, 224, 224));
        root.addView(t);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(host);
        b.setAllCaps(false);
        b.setText(s);
        b.setTextSize(17);
        b.setMinHeight(dp(64));
        b.setOnClickListener(l);
        return b;
    }

    private void row(Button... bs) {
        LinearLayout r = new LinearLayout(host);
        for (Button b : bs) r.addView(b, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(r);
    }

    private int dp(int v) { return Math.round(v * host.getResources().getDisplayMetrics().density); }
}
