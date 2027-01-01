package com.example.gpsspeedoverlay;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import com.hudcenter.app.HomeActivity;

public class SpeedOverlayService extends Service {
    public static final String ACTION_REFRESH = "com.example.gpsspeedoverlay.REFRESH";
    public static final String ACTION_STOP = "com.example.gpsspeedoverlay.STOP";

    private static final String CHANNEL_ID = "gps_speed_channel";
    private static final int NOTIFICATION_ID = 1001;

    // Phan hien thi (com.hudswitch.test) bao vong tron phai nam o man hinh nao (-1 = man hinh xe).
    private static final String ACTION_OVERLAY_TARGET = "com.hudswitch.action.OVERLAY_TARGET";
    private static final String ACTION_QUERY_TARGET = "com.hudswitch.action.QUERY_TARGET";
    private static final int CAR_SCREEN = -1;

    // Man hinh xe; vi tri luu trong Prefs luon tinh theo man hinh nay.
    private WindowManager windowManager;
    // Man hinh dang thuc su chua vong tron: man hinh xe hoac HUD.
    private WindowManager bubbleManager;
    private int hudDisplayId = CAR_SCREEN;
    private boolean listening;
    private SpeedBubbleView bubbleView;
    private WindowManager.LayoutParams params;
    private LocationManager locationManager;
    private final SpeedFilter<Location> speed = new SpeedFilter<>(Location::distanceTo);
    private int calibrationPermille = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable staleCheck = this::showSpeed;

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (location == null) return;
            speed.accept(android.os.SystemClock.elapsedRealtimeNanos(), location.getElapsedRealtimeNanos(),
                    new Location(location), location.hasAccuracy() ? location.getAccuracy() : Double.NaN,
                    location.hasSpeed() ? location.getSpeed() : Double.NaN,
                    location.hasSpeedAccuracy() ? location.getSpeedAccuracyMetersPerSecond() : Double.NaN);
            showSpeed();
        }

        // Android 8-10 khong co san hai ham duoi day trong LocationListener;
        // thieu chung app se bi AbstractMethodError khi he thong goi toi.
        @Override
        public void onProviderEnabled(String provider) {}

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {}

        @Override
        public void onProviderDisabled(String provider) {
            showNoSignal();
        }
    };

    private final BroadcastReceiver targetReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            moveToDisplay(intent.getIntExtra("displayId", CAR_SCREEN));
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}

        @Override
        public void onDisplayRemoved(int id) {
            // Mat ket noi HUD: dua vong tron ve man hinh xe.
            if (id == hudDisplayId) moveToDisplay(CAR_SCREEN);
        }

        @Override
        public void onDisplayChanged(int id) {
            if (id == hudDisplayId) refreshBubble();
        }
    };

    private void listenToHudSwitch() {
        IntentFilter filter = new IntentFilter(ACTION_OVERLAY_TARGET);
        androidx.core.content.ContextCompat.registerReceiver(this, targetReceiver, filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(displayListener, handler);
        listening = true;
        // Hoi trang thai hien tai, phong khi dang o che do Extend tu truoc.
        sendBroadcast(new Intent(ACTION_QUERY_TARGET).setPackage(getPackageName()));
    }

    private void moveToDisplay(int displayId) {
        if (bubbleView == null || displayId == hudDisplayId) return;
        try { bubbleManager.removeViewImmediate(bubbleView); } catch (Exception ignored) {}
        bubbleView = null;
        hudDisplayId = displayId;
        showBubble();
        showSpeed();
    }

    private void showNoSignal() {
        handler.removeCallbacks(staleCheck);
        speed.clear();
        if (bubbleView != null) bubbleView.setNoSignal();
    }

    private void showSpeed() {
        handler.removeCallbacks(staleCheck);
        long now = android.os.SystemClock.elapsedRealtimeNanos();
        double kmh = speed.value(now);
        if (Double.isNaN(kmh)) {
            if (bubbleView != null) bubbleView.setNoSignal();
            return;
        }
        handler.postDelayed(staleCheck, speed.remainingMs(now));
        if (bubbleView != null) bubbleView.setSpeedKmh((int) Math.round(kmh * (1000 + calibrationPermille) / 1000.0));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());

        if (!Settings.canDrawOverlays(this) ||
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return;
        }

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        showBubble();
        com.hudcenter.app.BootGuard.keepAlive(this);
        listenToHudSwitch();
        startGps();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.setOverlayEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            refreshBubble();
        }
        return START_STICKY;
    }

    private void showBubble() {
        if (bubbleView != null) return;
        try {
            attachBubble();
        } catch (RuntimeException e) {
            bubbleView = null;
            android.util.Log.w("HudGps", "Không gắn được đồng hồ lên màn hình " + hudDisplayId, e);
            if (hudDisplayId != CAR_SCREEN) {
                hudDisplayId = CAR_SCREEN;
                showBubble();
            } else stopSelf();
        }
    }

    private void attachBubble() {
        Context context = this;
        bubbleManager = windowManager;
        if (hudDisplayId != CAR_SCREEN) {
            Display hud = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(hudDisplayId);
            if (hud == null) {
                hudDisplayId = CAR_SCREEN;
            } else {
                context = createDisplayContext(hud);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context = context.createWindowContext(
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
                }
                bubbleManager = (WindowManager) context.getSystemService(WINDOW_SERVICE);
            }
        }
        bubbleView = new SpeedBubbleView(context);
        com.hudcenter.app.Welcome.hideDuringWelcome(bubbleView);
        bubbleView.setTransparentBackground(Prefs.isTransparent(this));
        bubbleView.setNoSignal();
        calibrationPermille = Prefs.getCalibration(this);

        params = new WindowManager.LayoutParams(
                0,
                0,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        applySizeAndPosition();

        if (hudDisplayId == CAR_SCREEN) {
            attachTouchHandler();
            bubbleManager.addView(bubbleView, params);
            return;
        }
        // HUD khong co cam ung.
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        bubbleManager.addView(bubbleView, params);
    }

    private void applySizeAndPosition() {
        int size = dp(Prefs.getSizeDp(this));
        params.width = size;
        params.height = size;
        moveTo(Prefs.getX(this), Prefs.getY(this));
        if (hudDisplayId == CAR_SCREEN) return;

        // Tren HUD: giu nguyen vi tri va ti le nhu khi HUD sao chep man hinh xe.
        Point car = fullScreenSize(windowManager);
        Point hud = fullScreenSize(bubbleManager);
        float scale = Math.min(hud.x / (float) car.x, hud.y / (float) car.y);
        float centerX = (params.x + size / 2f) / car.x * hud.x;
        float centerY = (params.y + size / 2f) / car.y * hud.y;
        int hudSize = Math.round(size * scale);
        params.width = hudSize;
        params.height = hudSize;
        params.x = Math.round(Math.max(0, Math.min(centerX - hudSize / 2f, hud.x - hudSize)));
        params.y = Math.round(Math.max(0, Math.min(centerY - hudSize / 2f, hud.y - hudSize)));
    }

    @SuppressWarnings("deprecation")
    private static Point fullScreenSize(WindowManager manager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.graphics.Rect bounds = manager.getMaximumWindowMetrics().getBounds();
            return new Point(bounds.width(), bounds.height());
        }
        Point size = new Point();
        manager.getDefaultDisplay().getRealSize(size);
        return size;
    }

    private void refreshBubble() {
        if (bubbleView == null || params == null || windowManager == null) return;
        try {
            applySizeAndPosition();
            bubbleView.setClockEnabled(Prefs.showClock(this));
            bubbleView.setTransparentBackground(Prefs.isTransparent(this));
            calibrationPermille = Prefs.getCalibration(this);
            showSpeed();
            bubbleManager.updateViewLayout(bubbleView, params);
        } catch (RuntimeException e) {
            if (hudDisplayId != CAR_SCREEN) moveToDisplay(CAR_SCREEN);
            else android.util.Log.w("HudGps", "Không cập nhật được đồng hồ", e);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Xoay man hinh / doi do phan giai: dua vong tron ve trong man hinh moi.
        refreshBubble();
    }

    // Luon giu it nhat mot nua vong tron trong man hinh de con keo lai duoc.
    private void moveTo(int x, int y) {
        Point area = usableScreenSize();
        int half = params.width / 2;
        params.x = Math.max(-half, Math.min(x, area.x - half));
        params.y = Math.max(-half, Math.min(y, area.y - half));
    }

    @SuppressWarnings("deprecation")
    private Point usableScreenSize() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
            Insets bars = metrics.getWindowInsets()
                    .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars());
            return new Point(metrics.getBounds().width() - bars.left - bars.right,
                    metrics.getBounds().height() - bars.top - bars.bottom);
        }
        Point size = new Point();
        windowManager.getDefaultDisplay().getSize(size);
        size.y -= dp(24); // thanh trang thai
        return size;
    }

    private void attachTouchHandler() {
        bubbleView.setOnClickListener(v -> openSettings());
        bubbleView.setOnTouchListener(new android.view.View.OnTouchListener() {
            private int startX, startY;
            private float downRawX, downRawY;
            private long downTime;
            private boolean moved;

            @Override
            public boolean onTouch(android.view.View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        downTime = android.os.SystemClock.elapsedRealtime();
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(event.getRawX() - downRawX);
                        int dy = Math.round(event.getRawY() - downRawY);
                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) moved = true;
                        moveTo(startX + dx, startY + dy);
                        try { bubbleManager.updateViewLayout(bubbleView, params); } catch (Exception ignored) {}
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        if (moved) Prefs.setPosition(SpeedOverlayService.this, params.x, params.y);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            Prefs.setPosition(SpeedOverlayService.this, params.x, params.y);
                        } else if (android.os.SystemClock.elapsedRealtime() - downTime < 600) {
                            v.performClick();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void openSettings() {
        startActivity(HomeActivity.intent(this, HomeActivity.TAB_SPEED));
    }

    private void startGps() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    500L,
                    0f,
                    locationListener,
                    Looper.getMainLooper()
            );
        } catch (RuntimeException e) {
            showNoSignal();
            android.util.Log.w("HudGps", "Không đăng ký được GPS", e);
        }
    }

    private Notification buildNotification() {
        Intent open = HomeActivity.intent(this, HomeActivity.TAB_SPEED);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                0,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID);
        return builder
                .setSmallIcon(com.example.autocast.R.drawable.ic_speed)
                .setContentTitle("HUD Center – tốc độ GPS")
                .setContentText("Đang hiển thị tốc độ GPS")
                .setContentIntent(pi)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void createNotificationChannel() {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "GPS Speed",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Dịch vụ hiển thị tốc độ GPS");
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (locationManager != null) {
            try { locationManager.removeUpdates(locationListener); } catch (Exception ignored) {}
        }
        if (listening) {
            unregisterReceiver(targetReceiver);
            ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(displayListener);
        }
        if (bubbleManager != null && bubbleView != null) {
            try { bubbleManager.removeView(bubbleView); } catch (Exception ignored) {}
        }
        bubbleView = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
