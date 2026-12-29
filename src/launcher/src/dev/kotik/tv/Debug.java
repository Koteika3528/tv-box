package dev.kotik.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemProperties;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Small load read-out over any app, like "Stats for nerds". Takes no focus and no keys. */
final class Debug {
    private static Debug on;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Context c;
    private final TextView t;
    private volatile boolean run = true;

    static void toggle(Context c) {
        if (on != null) { on.close(); on = null; return; }
        try { on = new Debug(c.getApplicationContext()); }
        catch (RuntimeException e) { Log.w("KotikTv", "debug " + e); on = null; }
    }

    private Debug(Context app) {
        Display d = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        c = app.createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        t = new TextView(c);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.px(c, 11.5f));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.12f);
        t.setPadding(Ui.px(c, 10), Ui.px(c, 7), Ui.px(c, 10), Ui.px(c, 7));
        t.setBackground(Ui.box(c, 0xCC000000, 0, 10));
        t.setText("…");
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = Ui.px(c, 14);
        p.y = Ui.px(c, 14);
        p.setTitle("KotikDebug");
        c.getSystemService(WindowManager.class).addView(t, p);
        new Thread(this::loop, "debug").start();
    }

    private void loop() {
        while (run) {
            String s;
            try (LocalSocket k = new LocalSocket()) {
                k.connect(new LocalSocketAddress("tvstat", LocalSocketAddress.Namespace.RESERVED));
                s = new String(k.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) { s = Ui.t("Нет данных: ", "No data: ") + e.getMessage() + "\n"; }
            String all = s;
            h.post(() -> { if (run) t.setText(all + own()); });
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
        }
    }

    private String own() {
        Display.Mode m = c.getDisplay().getMode();
        String[] p = SystemProperties.get("sys.tv.audio").split("\\.");
        String a = p.length < 3 ? Ui.t("нет", "none") : (p[0].equals("hdmi") ? "HDMI" : p[0].equals("jack") ? Ui.t("3,5 мм", "3.5 mm") : p[0]) + Ui.t(", карта ", ", card ") + p[1] + Ui.t(", порт ", ", port ") + p[2];
        return Ui.t("Экран ", "Screen ") + m.getPhysicalWidth() + "x" + m.getPhysicalHeight() + ", " + Math.round(m.getRefreshRate()) + Ui.t(" Гц\n", " Hz\n")
            + Ui.t("Звук ", "Sound ") + a + Ui.t("\nВерсия ", "\nVersion ") + SystemProperties.get("ro.tv.build");
    }

    private void close() {
        run = false;
        c.getSystemService(WindowManager.class).removeView(t);
    }
}
