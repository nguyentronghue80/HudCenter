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

public class SpeedOverlayService extends Service {
    public static final String ACTION_REFRESH = "com.example.gpsspeedoverlay.REFRESH";
    public static final String ACTION_STOP = "com.example.gpsspeedoverlay.STOP";

    private static final String CHANNEL_ID = "gps_speed_channel";
    private static final int NOTIFICATION_ID = 1001;

    private static final long SIGNAL_TIMEOUT_MS = 3500L;
    // Hang so thoi gian bo loc: dat khoang 90% muc thay doi sau 2 giay.
    private static final double FILTER_SECONDS = 0.8;
    private static final float MAX_FIX_ACCURACY_M = 100f;
    // Tinh toc do tu quang duong can vi tri chinh xac hon toc do Doppler.
    private static final float MAX_DISTANCE_ACCURACY_M = 30f;
    private static final double MAX_DISTANCE_SPEED_KMH = 300.0;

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
    private Location lastLocation;
    // Toc do GPS da loc, CHUA hieu chinh. NaN = khong co tin hieu.
    private double filteredSpeed = Double.NaN;
    private long lastFixElapsedMs = 0L;
    private long lastSpeedNanos = 0L;
    private int calibrationPermille = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable staleCheck = new Runnable() {
        @Override public void run() {
            long now = android.os.SystemClock.elapsedRealtime();
            if (!Double.isNaN(filteredSpeed) && now - lastFixElapsedMs > SIGNAL_TIMEOUT_MS) {
                showNoSignal();
            }
            handler.postDelayed(this, 1000);
        }
    };

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (location == null) return;
            if (location.hasAccuracy() && location.getAccuracy() > MAX_FIX_ACCURACY_M) return;

            double rawKmh = calculateSpeedKmh(location);
            // Chua tinh duoc toc do: giu so cu, staleCheck se bao mat tin hieu neu keo dai.
            if (Double.isNaN(rawKmh)) return;

            long fixNanos = location.getElapsedRealtimeNanos();
            if (Double.isNaN(filteredSpeed) || filteredSpeed == 0.0 || rawKmh == 0.0) {
                filteredSpeed = rawKmh;
            } else {
                double seconds = Math.max(0.0, (fixNanos - lastSpeedNanos) / 1e9);
                double weight = 1.0 - Math.exp(-seconds / FILTER_SECONDS);
                filteredSpeed += (rawKmh - filteredSpeed) * weight;
            }
            lastSpeedNanos = fixNanos;
            lastFixElapsedMs = android.os.SystemClock.elapsedRealtime();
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(targetReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(targetReceiver, filter);
        }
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
        filteredSpeed = Double.NaN;
        lastLocation = null;
        if (bubbleView != null) bubbleView.setNoSignal();
    }

    private void showSpeed() {
        if (bubbleView == null || Double.isNaN(filteredSpeed)) return;
        double shown = filteredSpeed * (1000 + calibrationPermille) / 1000.0;
        bubbleView.setSpeedKmh((int) Math.round(shown));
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
        handler.post(staleCheck);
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
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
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
        try {
            bubbleManager.addView(bubbleView, params);
        } catch (RuntimeException e) {
            // HUD vua ngat ket noi: quay ve man hinh xe.
            bubbleView = null;
            hudDisplayId = CAR_SCREEN;
            showBubble();
        }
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
        applySizeAndPosition();
        bubbleView.setTransparentBackground(Prefs.isTransparent(this));
        calibrationPermille = Prefs.getCalibration(this);
        showSpeed();
        try {
            bubbleManager.updateViewLayout(bubbleView, params);
        } catch (Exception ignored) {}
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
                            openSettings();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void openSettings() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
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
        } catch (Exception ignored) {}
    }

    private double calculateSpeedKmh(Location location) {
        if (location.hasSpeed()) {
            lastLocation = new Location(location);
            double kmh = Math.max(0.0, location.getSpeed() * 3.6);
            if (kmh < 1.5) return 0.0;
            // Toc do nho hon sai so cua chinh no: nhieu GPS khi xe dung yen.
            if (kmh < 5.0 && location.hasSpeedAccuracy()
                    && location.getSpeed() <= location.getSpeedAccuracyMetersPerSecond()) return 0.0;
            return kmh;
        }

        // GPS khong gui san toc do: tinh tu quang duong giua hai lan dinh vi.
        if (location.hasAccuracy() && location.getAccuracy() > MAX_DISTANCE_ACCURACY_M) return Double.NaN;
        if (lastLocation == null) {
            lastLocation = new Location(location);
            return Double.NaN;
        }
        double seconds = (location.getElapsedRealtimeNanos() - lastLocation.getElapsedRealtimeNanos()) / 1e9;
        // Hai lan qua gan nhau: giu moc cu, doi lan dinh vi tiep theo.
        if (seconds >= 0 && seconds < 0.3) return Double.NaN;
        double kmh = lastLocation.distanceTo(location) / seconds * 3.6;
        lastLocation = new Location(location);
        // Khoang cach qua lau hoac vi tri nhay xa bat thuong: khong tin duoc.
        if (seconds < 0 || seconds > 5.0 || kmh > MAX_DISTANCE_SPEED_KMH) return Double.NaN;
        return kmh < 3.0 ? 0.0 : kmh;
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                0,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "GPS Speed",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Dịch vụ hiển thị tốc độ GPS");
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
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
