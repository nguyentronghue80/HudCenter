package com.example.gpsspeedoverlay;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_LOCATION = 10;
    private static final int REQ_NOTIFICATION = 11;
    private static final int REQ_BACKGROUND = 12;
    private static final int MIN_CALIBRATION_SPEED = 30;

    private boolean permissionRequestedByUser;
    private TextView statusText;
    private TextView calibrationText;
    private TextView sizeText;
    private Button mainButton;
    private Button backgroundButton;
    private SpeedBubbleView preview;
    private Switch autoStartSwitch;
    private Switch transparentSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.initializeStorage(this);
        buildUi();
        // Khong hoi lai moi lan xoay man hinh.
        if (savedInstanceState == null) requestBasicPermissionsIfNeeded();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUiState();
        refreshOverlayIfEnabled();
    }

    private void refreshOverlayIfEnabled() {
        if (Prefs.isOverlayEnabled(this) && canRunOverlayNow()) startOrRefreshService();
    }

    private void buildUi() {
        // Dùng ScrollView để toàn bộ phần cài đặt vẫn truy cập được trên
        // Android box có màn hình thấp, độ phân giải thấp hoặc display scale lớn.
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.rgb(16, 16, 16));
        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.setScrollbarFadingEnabled(false);
        scrollView.setClipToPadding(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(22), dp(24), dp(30));
        root.setBackgroundColor(Color.rgb(16, 16, 16));

        scrollView.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("GPS SPEED OVERLAY");
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title, lpMatch(dp(48)));

        TextView subtitle = new TextView(this);
        subtitle.setText("Tốc độ xe theo GPS • km/h");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, lpMatch(dp(34)));

        preview = new SpeedBubbleView(this);
        preview.setSpeedKmh(68);
        preview.setTransparentBackground(Prefs.isTransparent(this));
        int previewSize = dp(Math.min(Prefs.getSizeDp(this), 150));
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(previewSize, previewSize);
        previewLp.gravity = Gravity.CENTER_HORIZONTAL;
        previewLp.topMargin = dp(14);
        previewLp.bottomMargin = dp(18);
        root.addView(preview, previewLp);

        sizeText = label("Kích thước vòng tròn: " + Prefs.getSizeDp(this) + " dp");
        root.addView(sizeText);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(160); // 80..240 dp
        sizeSeek.setProgress(Prefs.getSizeDp(this) - 80);
        root.addView(sizeSeek, lpMatch(dp(52)));
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int size = 80 + progress;
                Prefs.setSizeDp(MainActivity.this, size);
                sizeText.setText("Kích thước vòng tròn: " + size + " dp");

                int pSize = dp(Math.min(size, 150));
                ViewGroup.LayoutParams p = preview.getLayoutParams();
                p.width = pSize;
                p.height = pSize;
                preview.setLayoutParams(p);

                refreshOverlayIfEnabled();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        autoStartSwitch = new Switch(this);
        autoStartSwitch.setText("Khởi động cùng thiết bị");
        autoStartSwitch.setTextColor(Color.WHITE);
        autoStartSwitch.setTextSize(17);
        autoStartSwitch.setChecked(Prefs.isAutoStart(this));
        root.addView(autoStartSwitch, lpMatch(dp(54)));
        autoStartSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Prefs.setAutoStart(MainActivity.this, isChecked);
            updateUiState();
        });

        transparentSwitch = new Switch(this);
        transparentSwitch.setText("Nền trong suốt (viền mờ)");
        transparentSwitch.setTextColor(Color.WHITE);
        transparentSwitch.setTextSize(17);
        transparentSwitch.setChecked(Prefs.isTransparent(this));
        root.addView(transparentSwitch, lpMatch(dp(54)));
        transparentSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Prefs.setTransparent(MainActivity.this, isChecked);
            preview.setTransparentBackground(isChecked);
            refreshOverlayIfEnabled();
        });

        addCalibrationUi(root);

        statusText = new TextView(this);
        statusText.setTextColor(Color.rgb(220, 220, 220));
        statusText.setTextSize(14);
        statusText.setPadding(0, dp(12), 0, dp(12));
        root.addView(statusText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button permissionButton = new Button(this);
        permissionButton.setText("CẤP QUYỀN CẦN THIẾT");
        root.addView(permissionButton, lpMatch(dp(52)));
        permissionButton.setOnClickListener(v -> requestPermissionsFromUser());

        backgroundButton = new Button(this);
        backgroundButton.setText("CHO PHÉP VỊ TRÍ NỀN ĐỂ TỰ KHỞI ĐỘNG");
        LinearLayout.LayoutParams bgLp = lpMatch(dp(52));
        bgLp.topMargin = dp(8);
        root.addView(backgroundButton, bgLp);
        backgroundButton.setOnClickListener(v -> requestBackgroundLocation());

        Button batteryButton = new Button(this);
        batteryButton.setText("CÀI ĐẶT PIN / CHO PHÉP CHẠY NỀN");
        LinearLayout.LayoutParams batteryLp = lpMatch(dp(52));
        batteryLp.topMargin = dp(8);
        root.addView(batteryButton, batteryLp);
        batteryButton.setOnClickListener(v -> openBatterySettings());

        mainButton = new Button(this);
        LinearLayout.LayoutParams mainLp = lpMatch(dp(56));
        mainLp.topMargin = dp(12);
        root.addView(mainButton, mainLp);
        mainButton.setOnClickListener(v -> toggleOverlay());

        TextView note = new TextView(this);
        note.setText("Mẹo: có thể kéo vòng tròn sang vị trí bất kỳ. Chạm nhanh vào vòng tròn để mở lại phần cài đặt này.");
        note.setTextColor(Color.GRAY);
        note.setTextSize(13);
        note.setPadding(0, dp(14), 0, 0);
        root.addView(note, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(scrollView);
    }

    private void addCalibrationUi(LinearLayout root) {
        calibrationText = label("");
        calibrationText.setPadding(0, dp(14), 0, 0);
        root.addView(calibrationText);

        TextView help = new TextView(this);
        help.setText("Khi xe chạy đều (từ " + MIN_CALIBRATION_SPEED + " km/h), nhờ người ngồi cạnh đọc hai số "
                + "cùng lúc rồi nhập vào đây, app tự tính hệ số.");
        help.setTextColor(Color.GRAY);
        help.setTextSize(13);
        root.addView(help);

        EditText shownInput = speedInput("Vòng tròn báo");
        EditText carInput = speedInput("Đồng hồ xe báo");
        Button apply = new Button(this);
        apply.setText("TÍNH");
        root.addView(row(shownInput, carInput, apply));
        apply.setOnClickListener(v -> {
            int shown = parseSpeed(shownInput);
            int car = parseSpeed(carInput);
            if (shown < MIN_CALIBRATION_SPEED || car < MIN_CALIBRATION_SPEED) {
                Toast.makeText(this, "Hãy nhập cả hai số, từ " + MIN_CALIBRATION_SPEED + " km/h trở lên.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            // So tren vong tron da gom he so hien tai, nen nhan don voi he so do.
            int permille = (int) Math.round(
                    (1000.0 + Prefs.getCalibration(this)) * car / shown - 1000.0);
            if (Math.abs(permille) > Prefs.MAX_CALIBRATION) {
                Toast.makeText(this, "Hai số lệch quá 20%. Hãy kiểm tra lại.", Toast.LENGTH_LONG).show();
                return;
            }
            // Xoa o nhap de bam hai lan khong bi cong don.
            shownInput.setText("");
            carInput.setText("");
            setCalibration(permille);
        });

        Button minus = new Button(this);
        minus.setText("− 1%");
        minus.setOnClickListener(v -> setCalibration(Prefs.getCalibration(this) - 10));
        Button reset = new Button(this);
        reset.setText("VỀ 0%");
        reset.setOnClickListener(v -> setCalibration(0));
        Button plus = new Button(this);
        plus.setText("+ 1%");
        plus.setOnClickListener(v -> setCalibration(Prefs.getCalibration(this) + 10));
        root.addView(row(minus, reset, plus));
        updateCalibrationText();
    }

    private void setCalibration(int permille) {
        Prefs.setCalibration(this, permille);
        updateCalibrationText();
        refreshOverlayIfEnabled();
    }

    private void updateCalibrationText() {
        int permille = Prefs.getCalibration(this);
        String percent = permille == 0 ? "0%"
                : String.format(Locale.getDefault(), "%+.1f%%", permille / 10.0);
        calibrationText.setText("Hiệu chỉnh theo đồng hồ xe: " + percent);
    }

    private EditText speedInput(String hint) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(3) });
        return input;
    }

    private static int parseSpeed(EditText input) {
        try {
            return Integer.parseInt(input.getText().toString().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private LinearLayout row(View... views) {
        LinearLayout row = new LinearLayout(this);
        for (View v : views) {
            row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private void toggleOverlay() {
        boolean next = !Prefs.isOverlayEnabled(this);
        Prefs.setOverlayEnabled(this, next);
        if (next) {
            if (!canRunOverlayNow()) {
                Toast.makeText(this, "Hãy cấp quyền vị trí và quyền hiển thị trên ứng dụng khác.", Toast.LENGTH_LONG).show();
                requestPermissionsFromUser();
            } else {
                startOrRefreshService();
            }
        } else {
            Intent stop = new Intent(this, SpeedOverlayService.class);
            stop.setAction(SpeedOverlayService.ACTION_STOP);
            startService(stop);
        }
        updateUiState();
    }

    private void requestPermissionsFromUser() {
        permissionRequestedByUser = true;
        requestBasicPermissionsIfNeeded();
    }

    // Hoi lan luot: vi tri -> thong bao -> hien thi tren ung dung khac.
    private void requestBasicPermissionsIfNeeded() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
            return;
        }

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIFICATION);
            return; // onRequestPermissionsResult se hoi tiep quyen overlay
        }
        requestOverlayPermissionIfNeeded();
    }

    private void requestOverlayPermissionIfNeeded() {
        if (!Settings.canDrawOverlays(this)) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        }
        updateUiState();
    }

    private void requestBackgroundLocation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestBasicPermissionsIfNeeded();
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Quyền vị trí nền đã được cấp.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            requestPermissions(new String[] { Manifest.permission.ACCESS_BACKGROUND_LOCATION }, REQ_BACKGROUND);
        } else {
            Toast.makeText(this,
                    "Trong Quyền > Vị trí, hãy chọn Cho phép mọi lúc (nếu thiết bị có tùy chọn này).",
                    Toast.LENGTH_LONG).show();
            openAppDetails();
        }
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void openBatterySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            startActivity(i);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private boolean isBackgroundRestricted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        return am != null && am.isBackgroundRestricted();
    }

    private boolean isIgnoringBatteryOptimizations() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void startOrRefreshService() {
        Intent service = new Intent(this, SpeedOverlayService.class);
        service.setAction(SpeedOverlayService.ACTION_REFRESH);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
        } catch (Exception e) {
            Toast.makeText(this, "Không thể khởi động dịch vụ GPS: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean canRunOverlayNow() {
        return Settings.canDrawOverlays(this) &&
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasBackgroundLocation() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void updateUiState() {
        if (statusText == null) return;
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean overlay = Settings.canDrawOverlays(this);
        boolean bg = hasBackgroundLocation();

        StringBuilder s = new StringBuilder();
        s.append(fine ? "✓ GPS chính xác\n" : "• Chưa cấp quyền GPS chính xác\n");
        s.append(overlay ? "✓ Hiển thị trên ứng dụng khác\n" : "• Chưa cấp quyền hiển thị trên ứng dụng khác\n");
        if (Prefs.isAutoStart(this)) {
            s.append(bg ? "✓ Vị trí nền: đủ điều kiện tự khởi động" :
                    "• Cần vị trí nền để GPS hoạt động tự động sau khi khởi động máy");

            s.append("\n");
            if (isBackgroundRestricted()) {
                s.append("⚠ Android đang HẠN CHẾ chạy nền. BOOT_COMPLETED có thể không được gửi.");
            } else if (isIgnoringBatteryOptimizations()) {
                s.append("✓ Ứng dụng không bị tối ưu pin");
            } else {
                s.append("• Pin đang ở chế độ tối ưu; một số Android box có thể chặn tự khởi động");
            }

            String bootResult = Prefs.getLastBootResult(this);
            long bootTime = Prefs.getLastBootTime(this);
            if (!bootResult.isEmpty() && bootTime > 0) {
                String when = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                        .format(new Date(bootTime));
                s.append("\n\nLần nhận sự kiện khởi động gần nhất: ").append(when);
                s.append("\n").append(bootResult);
            } else {
                s.append("\n\nChưa ghi nhận BOOT_COMPLETED kể từ khi cài/cập nhật bản này.");
            }
        }
        statusText.setText(s.toString());

        backgroundButton.setVisibility(Prefs.isAutoStart(this) && !bg ? View.VISIBLE : View.GONE);
        mainButton.setText(Prefs.isOverlayEnabled(this) ? "ẨN ĐỒNG HỒ TỐC ĐỘ" : "HIỆN ĐỒNG HỒ TỐC ĐỘ");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            boolean byUser = permissionRequestedByUser;
            permissionRequestedByUser = false;
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                requestBasicPermissionsIfNeeded();
            } else if (byUser && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                // Da tu choi han: Android khong hien hop thoai nua, phai mo trang cai dat.
                Toast.makeText(this, "Hãy vào Quyền > Vị trí và bật Vị trí chính xác.", Toast.LENGTH_LONG).show();
                openAppDetails();
            }
        } else if (requestCode == REQ_NOTIFICATION) {
            requestOverlayPermissionIfNeeded();
        }
        updateUiState();
    }

    private TextView label(String text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setTextSize(16);
        return v;
    }

    private LinearLayout.LayoutParams lpMatch(int height) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
