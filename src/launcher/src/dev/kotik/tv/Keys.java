package dev.kotik.tv;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.Toast;
import java.util.List;

/** Remote buttons that work inside any app. Which keys arrive here is set in the global_keys overlay. */
public class Keys extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        KeyEvent e = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent.class);
        if (!Intent.ACTION_GLOBAL_BUTTON.equals(i.getAction()) || e == null) return;
        if (e.getKeyCode() == KeyEvent.KEYCODE_PROG_BLUE) { blue(c, e); return; }
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_TV_INPUT: nextOutput(c); break;
            case KeyEvent.KEYCODE_TV: app(c, "key_tv"); break;
            default: break;
        }
    }

    private static final long HOLD = 700;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static boolean held;
    private static Runnable wait, release;

    /** Held for 0.7 s: load read-out on or off. Released earlier: the app chosen for this button.
     *  An infrared remote may seem to let go for a moment between two repeats, so a release counts only after 0.18 s. */
    private static void blue(Context c, KeyEvent e) {
        Context app = c.getApplicationContext();
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (release != null) { H.removeCallbacks(release); release = null; return; }
            if (e.getRepeatCount() > 0 || wait != null) return;
            held = false;
            wait = () -> { held = true; Debug.toggle(app); };
            H.postDelayed(wait, HOLD);
        } else if (e.getAction() == KeyEvent.ACTION_UP && wait != null) {
            if (release != null) H.removeCallbacks(release);
            release = () -> {
                H.removeCallbacks(wait);
                wait = release = null;
                if (!held) app(app, "key_blue");
            };
            H.postDelayed(release, 180);
        }
    }

    private static void nextOutput(Context c) {
        Sound s = new Sound(c);
        List<Sound.Out> l = s.available();
        int i = 0;
        for (int k = 0; k < l.size(); k++) if (l.get(k).id().equals(s.chosen())) i = k;
        Sound.Out o = l.get((i + 1) % l.size());
        say(c, s.choose(o) ? Ui.t("Звук: ", "Sound: ") + o.label() : Ui.t("Не удалось переключить на ", "Could not switch to ") + o.label());
    }

    private static void app(Context c, String key) {
        String s = c.getSharedPreferences("home", Context.MODE_PRIVATE).getString(key, null);
        ComponentName n = s == null ? null : ComponentName.unflattenFromString(s);
        if (n == null) { say(c, Ui.t("Удерживай OK на приложении, чтобы назначить кнопку", "Hold OK on an app to assign this button")); return; }
        try { c.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(n).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (android.content.ActivityNotFoundException | SecurityException e) { say(c, Ui.t("Приложение удалено, назначь кнопку заново", "The app is gone, assign the button again")); }
    }

    private static void say(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
}
