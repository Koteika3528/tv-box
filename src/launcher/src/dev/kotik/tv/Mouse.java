package dev.kotik.tv;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/** A pointer for the browser: Chrome is made for fingers and does not listen to arrows. Arrows move it, OK presses (held: a long press), the edge of the screen scrolls. */
public final class Mouse extends AccessibilityService {
    private static final String WHERE = "com.android.chrome";
    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams at;
    private View arrow;
    private boolean here, busy;
    private int dx, dy, held;
    private float x, y;
    private long pressed;
    private final Point size = new Point();

    private final Runnable go = new Runnable() {
        @Override public void run() {
            if (dx == 0 && dy == 0) return;
            float v = Math.min(5 + held++ * 0.9f, 30) * size.y / 1080f;
            float nx = x + dx * v, ny = y + dy * v;
            if (ny > size.y - 26 || ny < 0) scroll(0, dy);
            x = Math.max(0, Math.min(size.x - 26, nx));
            y = Math.max(0, Math.min(size.y - 26, ny));
            show();
            h.postDelayed(this, 16);
        }
    };
    private final Runnable hide = () -> { if (arrow != null) { wm.removeView(arrow); arrow = null; } };

    @Override protected void onServiceConnected() {
        wm = getSystemService(WindowManager.class);
        wm.getDefaultDisplay().getRealSize(size);
        x = size.x / 2f;
        y = size.y / 2f;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        AccessibilityNodeInfo r = getRootInActiveWindow();
        boolean now = WHERE.contentEquals(r != null && r.getPackageName() != null ? r.getPackageName() : e.getPackageName());
        if (now && !here) { show(); later(); }
        if (!now) stop();
        here = now;
    }

    @Override public void onInterrupt() { stop(); }

    private void stop() { dx = dy = 0; h.removeCallbacks(go); h.removeCallbacks(hide); hide.run(); }
    private void later() { h.removeCallbacks(hide); h.postDelayed(hide, 5000); }

    /** Letters are being typed: the arrows belong to the text or to the keyboard on the screen. */
    private boolean typing(KeyEvent e) {
        for (AccessibilityWindowInfo w : getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true;
        if (e.getDevice() == null || e.getDevice().getKeyboardType() != android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC) return false;
        AccessibilityNodeInfo n = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        return n != null && n.isEditable();
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (!here) return false;
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, arrows = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k == KeyEvent.KEYCODE_ENTER && (arrow != null || pressed != 0)) k = KeyEvent.KEYCODE_DPAD_CENTER;   // a keyboard, while the pointer is seen
        if (!arrows && k != KeyEvent.KEYCODE_DPAD_CENTER) return false;
        if (down && e.getRepeatCount() == 0 && dx == 0 && dy == 0 && pressed == 0 && typing(e)) return false;
        if (k == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (down && e.getRepeatCount() == 0) { pressed = e.getEventTime(); show(); }
            else if (!down && pressed != 0) { tap(e.getEventTime() - pressed > 500 ? 800 : 50); pressed = 0; }
            later();
            return true;
        }
        int d = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
        boolean up = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN;
        if (!down) d = 0;
        if (up) dy = d; else dx = d;
        if (down && e.getRepeatCount() == 0) {
            held = 0;
            // a short press is a small step that can still be aimed
            x = Math.max(0, Math.min(size.x - 26, x + dx * 10)); y = Math.max(0, Math.min(size.y - 26, y + dy * 10));
            show(); h.removeCallbacks(go); h.postDelayed(go, 120);
        }
        if (dx == 0 && dy == 0) h.removeCallbacks(go);
        later();
        return true;
    }

    private void show() {
        if (arrow == null) {
            arrow = new Arrow(this);
            int s = size.y / 24;
            at = new WindowManager.LayoutParams(s, s, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            at.gravity = Gravity.TOP | Gravity.LEFT;
            at.x = (int) x; at.y = (int) y;
            wm.addView(arrow, at);
            return;
        }
        at.x = (int) x; at.y = (int) y;
        wm.updateViewLayout(arrow, at);
    }

    private void tap(int ms) {
        Path p = new Path();
        p.moveTo(x + 1, y + 1);
        dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }

    private void scroll(int sx, int sy) {
        if (busy) return;
        busy = true;
        float cx = Math.max(60, Math.min(size.x - 60, x)), mid = size.y / 2f, half = size.y * 0.17f * sy;
        Path p = new Path();
        p.moveTo(cx, mid + half);
        p.lineTo(cx, mid - half);
        boolean ok = dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 220)).build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { busy = false; }
            @Override public void onCancelled(GestureDescription g) { busy = false; }
        }, h);
        if (!ok) busy = false;
    }

    private static final class Arrow extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Arrow(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float s = getHeight() / 24f;
            Path a = new Path();
            a.moveTo(1 * s, 1 * s); a.lineTo(1 * s, 19 * s); a.lineTo(6 * s, 14.5f * s); a.lineTo(9 * s, 21 * s); a.lineTo(12 * s, 19.6f * s); a.lineTo(9.2f * s, 13.4f * s); a.lineTo(15.6f * s, 13.2f * s); a.close();
            p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); c.drawPath(a, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.3f * s); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(0xFF16243A); c.drawPath(a, p);
        }
    }
}
