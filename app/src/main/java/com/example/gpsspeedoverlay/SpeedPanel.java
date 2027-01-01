package com.example.gpsspeedoverlay;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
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
import androidx.appcompat.widget.SwitchCompat;
import android.widget.TextView;
import android.widget.Toast;
import com.example.autocast.R;
import com.hudcenter.app.HomeActivity;
import com.hudcenter.app.Panel;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Vong toc do GPS: hien / an, kich thuoc, nen va hieu chinh. */
public final class SpeedPanel extends Panel {
    private static final int MIN_CALIBRATION_SPEED = 30;

    private TextView calibrationText;
    private TextView sizeText;
    private Button mainButton;
    private SpeedBubbleView preview;

    public SpeedPanel(HomeActivity host) { super(host); }

    /** Bat vong toc do, hoac ap dung cai dat moi neu dang chay. Khong lam gi neu dang an hay thieu quyen. */
    public static void refreshOverlay(HomeActivity host) {
        Prefs.initializeStorage(host);
        if (!Prefs.isOverlayEnabled(host) || !host.getPermissions().canRunSpeed()) return;
        Intent service = new Intent(host, SpeedOverlayService.class);
        service.setAction(SpeedOverlayService.ACTION_REFRESH);
        try {
            host.startForegroundService(service);
        } catch (Exception e) {
            Toast.makeText(host, "Không thể khởi động dịch vụ GPS: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    /** Ket qua lan tu khoi dong gan nhat, cho trang Nhat ky. */
    public static String bootStatus(Context c) {
        long time = Prefs.getLastBootTime(c);
        String result = Prefs.getLastBootResult(c);
        if (time <= 0 || result.isEmpty()) return "Chưa có";
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(new Date(time)) + " · " + result;
    }

    @Override
    public void onShow() { updateMainButton(); }

    private void refreshOverlayIfEnabled() { refreshOverlay(host); }

    @Override
    public View createView() {
        // Dùng ScrollView để toàn bộ phần cài đặt vẫn truy cập được trên
        // Android box có màn hình thấp, độ phân giải thấp hoặc display scale lớn.
        ScrollView scrollView = new ScrollView(host);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.setScrollbarFadingEnabled(false);
        scrollView.setClipToPadding(false);

        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(22), dp(24), dp(30));

        scrollView.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        mainButton = new Button(host);
        mainButton.setTextSize(18);
        root.addView(mainButton, lpMatch(dp(64)));
        mainButton.setOnClickListener(v -> toggleOverlay());

        preview = new SpeedBubbleView(host);
        preview.setSpeedKmh(68);
        preview.setTransparentBackground(Prefs.isTransparent(host));
        int previewSize = dp(Math.min(Prefs.getSizeDp(host), 150));
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(previewSize, previewSize);
        previewLp.gravity = Gravity.CENTER_HORIZONTAL;
        previewLp.topMargin = dp(14);
        previewLp.bottomMargin = dp(18);
        root.addView(preview, previewLp);

        sizeText = label("Kích thước vòng tròn: " + Prefs.getSizeDp(host) + " dp");
        root.addView(sizeText);

        SeekBar sizeSeek = new SeekBar(host);
        sizeSeek.setMax(160); // 80..240 dp
        sizeSeek.setProgress(Prefs.getSizeDp(host) - 80);
        root.addView(sizeSeek, lpMatch(dp(52)));
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int size = 80 + progress;
                Prefs.setSizeDp(host, size);
                sizeText.setText(host.getString(R.string.speed_size, size));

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

        SwitchCompat clockSwitch = new SwitchCompat(host);
        clockSwitch.setText(R.string.speed_clock);
        clockSwitch.setTextColor(Color.WHITE);
        clockSwitch.setTextSize(17);
        clockSwitch.setChecked(Prefs.showClock(host));
        root.addView(clockSwitch, lpMatch(dp(54)));
        clockSwitch.setOnCheckedChangeListener((button, checked) -> {
            Prefs.setShowClock(host, checked);
            preview.setClockEnabled(checked);
            refreshOverlayIfEnabled();
        });

        SwitchCompat transparentSwitch = new SwitchCompat(host);
        transparentSwitch.setText(R.string.speed_bg);
        transparentSwitch.setTextColor(Color.WHITE);
        transparentSwitch.setTextSize(17);
        transparentSwitch.setChecked(Prefs.isTransparent(host));
        root.addView(transparentSwitch, lpMatch(dp(54)));
        transparentSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Prefs.setTransparent(host, isChecked);
            preview.setTransparentBackground(isChecked);
            refreshOverlayIfEnabled();
        });

        addCalibrationUi(root);

        TextView note = new TextView(host);
        note.setText(R.string.speed_note);
        note.setTextColor(Color.GRAY);
        note.setTextSize(13);
        note.setPadding(0, dp(14), 0, 0);
        root.addView(note, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return scrollView;
    }

    private void addCalibrationUi(LinearLayout root) {
        calibrationText = label("");
        calibrationText.setPadding(0, dp(14), 0, 0);
        root.addView(calibrationText);

        TextView help = new TextView(host);
        help.setText(host.getString(R.string.speed_cal_help, MIN_CALIBRATION_SPEED));
        help.setTextColor(Color.GRAY);
        help.setTextSize(13);
        root.addView(help);

        EditText shownInput = speedInput("Vòng tròn báo");
        EditText carInput = speedInput("Đồng hồ xe báo");
        Button apply = new Button(host);
        apply.setText(R.string.speed_cal_apply);
        root.addView(row(shownInput, carInput, apply));
        apply.setOnClickListener(v -> {
            int shown = parseSpeed(shownInput);
            int car = parseSpeed(carInput);
            if (shown < MIN_CALIBRATION_SPEED || car < MIN_CALIBRATION_SPEED) {
                Toast.makeText(host, "Hãy nhập cả hai số, từ " + MIN_CALIBRATION_SPEED + " km/h trở lên.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            // So tren vong tron da gom he so hien tai, nen nhan don voi he so do.
            int permille = (int) Math.round(
                    (1000.0 + Prefs.getCalibration(host)) * car / shown - 1000.0);
            if (Math.abs(permille) > Prefs.MAX_CALIBRATION) {
                Toast.makeText(host, "Hai số lệch quá 20%. Hãy kiểm tra lại.", Toast.LENGTH_LONG).show();
                return;
            }
            // Xoa o nhap de bam hai lan khong bi cong don.
            shownInput.setText("");
            carInput.setText("");
            setCalibration(permille);
        });

        Button minus = new Button(host);
        minus.setText("− 1%");
        minus.setOnClickListener(v -> setCalibration(Prefs.getCalibration(host) - 10));
        Button reset = new Button(host);
        reset.setText("VỀ 0%");
        reset.setOnClickListener(v -> setCalibration(0));
        Button plus = new Button(host);
        plus.setText("+ 1%");
        plus.setOnClickListener(v -> setCalibration(Prefs.getCalibration(host) + 10));
        root.addView(row(minus, reset, plus));
        updateCalibrationText();
    }

    private void setCalibration(int permille) {
        Prefs.setCalibration(host, permille);
        updateCalibrationText();
        refreshOverlayIfEnabled();
    }

    private void updateCalibrationText() {
        int permille = Prefs.getCalibration(host);
        String percent = permille == 0 ? "0%"
                : String.format(Locale.getDefault(), "%+.1f%%", permille / 10.0);
        calibrationText.setText(host.getString(R.string.speed_cal_result, percent));
    }

    private EditText speedInput(String hint) {
        EditText input = new EditText(host);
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
        LinearLayout row = new LinearLayout(host);
        for (View v : views) {
            row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private void toggleOverlay() {
        boolean next = !Prefs.isOverlayEnabled(host);
        Prefs.setOverlayEnabled(host, next);
        if (!next) {
            Intent stop = new Intent(host, SpeedOverlayService.class);
            stop.setAction(SpeedOverlayService.ACTION_STOP);
            host.startService(stop);
        } else if (host.getPermissions().canRunSpeed()) {
            refreshOverlayIfEnabled();
        } else {
            Toast.makeText(host, "Hãy cấp quyền vị trí và quyền hiển thị trên ứng dụng khác.", Toast.LENGTH_LONG).show();
            host.select(HomeActivity.TAB_MAIN);
        }
        updateMainButton();
    }

    private void updateMainButton() {
        mainButton.setText(Prefs.isOverlayEnabled(host) ? "ẨN ĐỒNG HỒ TỐC ĐỘ" : "HIỆN ĐỒNG HỒ TỐC ĐỘ");
    }

    private TextView label(String text) {
        TextView v = new TextView(host);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setTextSize(16);
        return v;
    }

    private LinearLayout.LayoutParams lpMatch(int height) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
    }

    private int dp(float value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }
}
