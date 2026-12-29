package dev.kotik.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemProperties;
import android.widget.Toast;

/** Picture size: 1080p by default, 4K if the TV has it and the person wants to try. The box restarts; without an answer 1080p comes back. */
final class Screen {
    private Screen() {}

    static boolean big(Context c) {
        return c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0).getMode().getPhysicalWidth() >= 3840;
    }

    static String label(Context c) {
        android.view.Display.Mode m = c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0).getMode();
        return (big(c) ? "4K" : m.getPhysicalHeight() + "p") + " · " + Math.round(m.getRefreshRate()) + Ui.t(" Гц", " Hz");
    }

    private static void send(Context c, String s) { if (!Service.send(c, s)) Toast.makeText(c, Ui.t("Не получилось", "That did not work"), Toast.LENGTH_LONG).show(); }

    static void ask(Activity a) {
        boolean big = big(a);
        if (!big && !SystemProperties.getBoolean("sys.tv.can4k", false)) { Toast.makeText(a, Ui.t("Этот телевизор не сообщает, что умеет 4K", "This TV does not report 4K support"), Toast.LENGTH_LONG).show(); return; }
        new AlertDialog.Builder(a).setTitle(big ? Ui.t("Вернуть 1080p?", "Back to 1080p?") : Ui.t("Включить 4K?", "Turn on 4K?"))
            .setMessage(big ? Ui.t("Приставка перезагрузится.", "The box will restart.") : Ui.t("Приставка перезагрузится. Меню может стать менее плавным: видеочип в ней слабый. Если картинки не будет, через минуту вернётся 1080p.", "The box will restart. Menus may get less smooth, its video chip is weak. If there is no picture, 1080p comes back in a minute."))
            .setNegativeButton(Ui.t("Отмена", "Cancel"), null).setPositiveButton(big ? Ui.t("Вернуть", "Go back") : Ui.t("Включить", "Turn on"), (d, w) -> send(a, big ? "screen1080" : "screen4k")).show();
    }

    /** A new keyboard: the service gives it the English and Russian layouts. */
    static void keyboards(Activity a) {
        android.hardware.input.InputManager m = a.getSystemService(android.hardware.input.InputManager.class);
        m.registerInputDeviceListener(new android.hardware.input.InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) {
                android.view.InputDevice d = m.getInputDevice(id);
                if (d != null && !d.isVirtual() && d.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC) send(a, "kbd");
            }
            @Override public void onInputDeviceRemoved(int id) { }
            @Override public void onInputDeviceChanged(int id) { }
        }, new Handler(Looper.getMainLooper()));
    }

    /** First start in 4K: keep it only if the person sees the question. */
    static void confirm(Activity a) {
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> {
            if (!SystemProperties.getBoolean("sys.tv.screen.new", false) || a.isDestroyed()) return;
            Runnable back = () -> send(a, "screen1080");
            h.postDelayed(back, 40_000);
            new AlertDialog.Builder(a).setTitle(Ui.t("Оставить 4K?", "Keep 4K?")).setMessage(Ui.t("Без ответа через 40 секунд вернётся 1080p.", "Without an answer 1080p comes back in 40 seconds.")).setCancelable(false)
                .setNegativeButton(Ui.t("Вернуть 1080p", "Back to 1080p"), (d, w) -> { h.removeCallbacks(back); back.run(); })
                .setPositiveButton(Ui.t("Оставить", "Keep"), (d, w) -> { h.removeCallbacks(back); send(a, "screenok"); }).show();
        }, 50_000);
    }
}
