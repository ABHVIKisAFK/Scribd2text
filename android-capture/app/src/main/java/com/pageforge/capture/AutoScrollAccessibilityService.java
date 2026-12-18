package com.pageforge.capture;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Sends user-authorised scroll gestures to the foreground document app.
 * Uses scroll events only to detect movement/settling; it never reads window content.
 */
public class AutoScrollAccessibilityService extends AccessibilityService {
    private static final String TAG = "PageForgeAutoScroll";
    private static final String STATUS_CHANNEL = "pageforge_scroll_status";
    private static final int STATUS_NOTIFICATION_ID = 7417;
    private static final long SWIPE_DURATION_MS = 220;
    private static final long SETTLE_MS = 450;
    // Keep roughly one full flick per 1.5s capture interval so pages are not skipped.
    private static final long NEXT_FLICK_GAP_MS = 850;
    private static volatile AutoScrollAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean scrolling;
    private boolean useMappedGesture;
    private String scrollMode = "default";
    private boolean gestureInFlight;
    private boolean checkingScroll;
    private boolean scrollEventSeen;
    private long lastScrollEventAt;
    private int consecutiveNoScrolls;

    private final Runnable scrollRunnable = this::dispatchOrientedSwipe;
    private final Runnable settleRunnable = this::checkScrollSettled;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(TAG, "Accessibility scroll service connected.");
    }

    public static boolean startAutoScroll() { return startAutoScroll("default"); }

    public static boolean startAutoScroll(boolean mapped) {
        return startAutoScroll(mapped ? "mapped" : "default");
    }

    public static boolean startAutoScroll(String mode) {
        AutoScrollAccessibilityService service = instance;
        if (service == null) return false;
        service.handler.removeCallbacks(service.scrollRunnable);
        service.handler.removeCallbacks(service.settleRunnable);
        service.scrolling = true;
        service.scrollMode = mode == null ? "default" : mode;
        service.useMappedGesture = "mapped".equals(service.scrollMode);
        service.gestureInFlight = false;
        service.checkingScroll = false;
        service.consecutiveNoScrolls = 0;
        service.handler.postDelayed(service.scrollRunnable, 500);
        return true;
    }

    public static void stopAutoScroll() {
        AutoScrollAccessibilityService service = instance;
        if (service == null) return;
        service.scrolling = false;
        service.gestureInFlight = false;
        service.checkingScroll = false;
        service.handler.removeCallbacks(service.scrollRunnable);
        service.handler.removeCallbacks(service.settleRunnable);
    }

    @SuppressWarnings("deprecation")
    private void dispatchOrientedSwipe() {
        if (!scrolling || gestureInFlight) return;

        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) {
            scheduleRetry();
            return;
        }

        Display display = wm.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);

        float startX;
        float startY;
        float endX;
        float endY;
        int rotation = display.getRotation();

        // Follow the device's current orientation:
        // Use a broad 64%-screen flick path with a short 220ms finger-like gesture.
        // portrait=down, upside-down portrait=up, landscape=left/right.
        switch (rotation) {
            case SurfaceRotation.ROTATION_180:
                startX = endX = metrics.widthPixels * 0.5f;
                startY = metrics.heightPixels * 0.18f;
                endY = metrics.heightPixels * 0.82f;
                break;
            case SurfaceRotation.ROTATION_90:
                startY = endY = metrics.heightPixels * 0.5f;
                startX = metrics.widthPixels * 0.82f;
                endX = metrics.widthPixels * 0.18f;
                break;
            case SurfaceRotation.ROTATION_270:
                startY = endY = metrics.heightPixels * 0.5f;
                startX = metrics.widthPixels * 0.18f;
                endX = metrics.widthPixels * 0.82f;
                break;
            case SurfaceRotation.ROTATION_0:
            default:
                startX = endX = metrics.widthPixels * 0.5f;
                startY = metrics.heightPixels * 0.82f;
                endY = metrics.heightPixels * 0.18f;
                break;
        }

        Path path = new Path();
        long gestureDuration = SWIPE_DURATION_MS;
        float swipeStart = 0.82f;
        float swipeEnd = 0.18f;
        if ("scroll1".equals(scrollMode)) { swipeStart = 0.74f; swipeEnd = 0.26f; gestureDuration = 420L; }
        else if ("scroll2".equals(scrollMode)) { swipeStart = 0.82f; swipeEnd = 0.18f; gestureDuration = 650L; }
        else if ("scroll3".equals(scrollMode)) { swipeStart = 0.92f; swipeEnd = 0.08f; gestureDuration = 900L; }
        String savedPoints = useMappedGesture ? getSharedPreferences("pageforge", MODE_PRIVATE)
                .getString("gesture_points", "") : "";
        long savedDuration = getSharedPreferences("pageforge", MODE_PRIVATE)
                .getLong("gesture_duration", SWIPE_DURATION_MS);
        boolean customGestureLoaded = false;
        if (savedPoints != null && !savedPoints.trim().isEmpty()) {
            try {
                String[] pairs = savedPoints.split(";");
                if (pairs.length >= 2 && pairs.length <= 500) {
                    for (int i = 0; i < pairs.length; i++) {
                        String[] xy = pairs[i].split(",");
                        if (xy.length != 2) throw new IllegalArgumentException("Invalid gesture point");
                        float nx = Math.max(0f, Math.min(1f, Float.parseFloat(xy[0])));
                        float ny = Math.max(0f, Math.min(1f, Float.parseFloat(xy[1])));
                        float x = nx * metrics.widthPixels;
                        float y = ny * metrics.heightPixels;
                        if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    gestureDuration = Math.max(100L, Math.min(2500L, savedDuration));
                    customGestureLoaded = true;
                }
            } catch (RuntimeException invalidProfile) {
                Log.w(TAG, "Saved gesture profile is invalid; using the default flick.", invalidProfile);
                path.reset();
            }
        }
        if (!customGestureLoaded) {
            path.moveTo(startX, startY);
            path.lineTo(endX, endY);
        }
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, gestureDuration))
                .build();

        scrollEventSeen = false;
        checkingScroll = true;
        gestureInFlight = true;
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription description) {
                gestureInFlight = false;
                Log.i(TAG, "Gesture completed; waiting for scroll movement to settle.");
                handler.postDelayed(settleRunnable, SETTLE_MS);
            }

            @Override
            public void onCancelled(GestureDescription description) {
                gestureInFlight = false;
                Log.w(TAG, "Scroll gesture cancelled; retrying.");
                scheduleRetry();
            }
        }, handler);

        Log.i(TAG, "dispatchGesture accepted=" + accepted + ", rotation=" + rotation
                + ", direction=" + directionForRotation(rotation));
        if (!accepted) {
            gestureInFlight = false;
            scheduleRetry();
        }
    }

    private void checkScrollSettled() {
        if (!scrolling || gestureInFlight) return;
        if (scrollEventSeen) {
            long quietFor = SystemClock.uptimeMillis() - lastScrollEventAt;
            if (quietFor < SETTLE_MS) {
                handler.postDelayed(settleRunnable, SETTLE_MS - quietFor);
                return;
            }
            consecutiveNoScrolls = 0;
            checkingScroll = false;
            Log.i(TAG, "Scroll event detected and view settled.");
            handler.postDelayed(scrollRunnable, NEXT_FLICK_GAP_MS);
            return;
        }

        checkingScroll = false;
        consecutiveNoScrolls++;
        Log.w(TAG, "No view-scroll event detected (" + consecutiveNoScrolls + "/2).");
        if (consecutiveNoScrolls >= 2) {
            // Missing accessibility events are not proof that the document reached its end.
            // Some viewers scroll without emitting TYPE_VIEW_SCROLLED, so pause automation
            // and let the user continue manually rather than reporting a false end-of-file.
            scrolling = false;
            handler.removeCallbacks(scrollRunnable);
            handler.removeCallbacks(settleRunnable);
            Log.w(TAG, "Auto-scroll paused: viewer did not report TYPE_VIEW_SCROLLED. "
                    + "End-of-document cannot be determined; manual scrolling remains available.");
            notifyUnsupportedViewer();
            return;
        }
        handler.postDelayed(scrollRunnable, SETTLE_MS);
    }

    private void scheduleRetry() {
        if (scrolling) handler.postDelayed(scrollRunnable, SETTLE_MS);
    }

    private void notifyUnsupportedViewer() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    STATUS_CHANNEL, "PageForge scroll status", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Reports when automatic scrolling cannot verify viewer movement.");
            manager.createNotificationChannel(channel);
        }
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(
                this, 7417, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, STATUS_CHANNEL)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("PageForge auto-scroll paused")
                .setContentText("This viewer did not report scroll events. The document end is unknown; scroll manually or use PDF snap-page.")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "This viewer did not report Android TYPE_VIEW_SCROLLED events. PageForge cannot tell whether the document ended, so automatic scrolling was paused. Continue manually or use the PDF snap-page converter."))
                .setContentIntent(pending)
                .setAutoCancel(true);
        try {
            manager.notify(STATUS_NOTIFICATION_ID, builder.build());
        } catch (SecurityException denied) {
            Log.w(TAG, "Notification permission unavailable for unsupported-viewer status.", denied);
        }
    }

    private String directionForRotation(int rotation) {
        switch (rotation) {
            case SurfaceRotation.ROTATION_180: return "up";
            case SurfaceRotation.ROTATION_90: return "left";
            case SurfaceRotation.ROTATION_270: return "right";
            default: return "down";
        }
    }

    private static final class SurfaceRotation {
        static final int ROTATION_0 = 0;
        static final int ROTATION_90 = 1;
        static final int ROTATION_180 = 2;
        static final int ROTATION_270 = 3;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event != null && event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED
                && scrolling && checkingScroll) {
            scrollEventSeen = true;
            lastScrollEventAt = SystemClock.uptimeMillis();
        }
    }

    @Override
    public void onInterrupt() {
        stopAutoScroll();
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        stopAutoScroll();
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        stopAutoScroll();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}