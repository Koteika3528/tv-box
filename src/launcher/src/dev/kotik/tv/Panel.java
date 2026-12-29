package dev.kotik.tv;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.*;
import java.util.*;

/** Settings: a glass panel on the right. A line that has a choice opens in place. */
final class Panel extends FrameLayout {
    private static final int[] SLEEP = {0, 15, 30, 60};
    private final Activity act;
    private final Sound sound;
    private final Runnable closed, wallpaper;
    private final LinearLayout box, list;
    private final Card net, bt;
    private final Volume volume;
    private final Row sleep, out, screen, update;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable goSleep = this::sleepNow;
    private final SharedPreferences prefs;
    private final List<Row> rows = new ArrayList<>();
    private boolean shown;

    Panel(Activity a, Sound s, Runnable wallpaper, Runnable closed) {
        super(a);
        act = a;
        sound = s;
        this.closed = closed;
        this.wallpaper = wallpaper;
        prefs = a.getSharedPreferences("home", Activity.MODE_PRIVATE);
        setBackgroundColor(0x99000000);
        setVisibility(GONE);
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(25), px(22), px(25), px(14));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xEB1A2C46, 0xF00A1020});
        g.setCornerRadius(px(34));
        g.setStroke(Math.max(1, px(1)), 0x40FFFFFF);
        box.setBackground(g);
        LayoutParams lp = new LayoutParams(px(447), LayoutParams.MATCH_PARENT, Gravity.END);
        lp.setMargins(0, px(26), px(29), px(26));
        addView(box, lp);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(a, Ui.t("Настройки", "Settings"), 31, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView off = Ui.action(a, Ui.OFF, "", 46, 23);
        off.setContentDescription(Ui.t("Питание", "Power"));
        off.setOnClickListener(v -> power());
        top.addView(off, new LinearLayout.LayoutParams(px(52), px(46)));
        box.addView(top, new LinearLayout.LayoutParams(-1, px(52)));

        net = new Card(Ui.t("Сеть", "Network"));
        net.setOnClickListener(v -> open(android.provider.Settings.ACTION_WIFI_SETTINGS, null));
        bt = new Card("Bluetooth");
        bt.setOnClickListener(v -> bluetooth());
        LinearLayout two = new LinearLayout(a);
        two.addView(net, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, -1, 1);
        bp.setMarginStart(px(10));
        two.addView(bt, bp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, px(70));
        tp.topMargin = px(12);
        box.addView(two, tp);
        volume = new Volume();
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, px(84));
        vp.topMargin = px(12);
        box.addView(volume, vp);

        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        Glide.Page scroll = new Glide.Page(a);
        scroll.addView(list);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = px(8);
        box.addView(scroll, sp);
        sleep = row(Ui.MOON, Ui.t("Таймер сна", "Sleep timer"), null);
        out = row(Ui.VOL, Ui.t("Выход звука", "Sound output"), null);
        out.tall();
        screen = row(Ui.SCREEN, Ui.t("Экран и обои", "Screen and wallpaper"), null);
        row(Ui.REMOTE, Ui.t("Пульт", "Remote"), () -> go(new Intent(act, Remote.class)));
        update = row(Ui.UPDATE, Ui.t("Обновления", "Updates"), () -> go(new Intent(act, Update.class)));
        row(Ui.GEAR, Ui.t("Все настройки", "All settings"), () -> open(android.provider.Settings.ACTION_SETTINGS, null));
        row(Ui.OFF, Ui.t("Спящий режим", "Sleep"), this::sleepNow);
        arm();
    }

    private int px(float u) { return Ui.px(getContext(), u); }

    private Row row(String icon, String name, Runnable go) {
        Row r = new Row(icon, name, go);
        rows.add(r);
        list.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    // ---- opening, closing, focus

    boolean isOpen() { return shown; }

    /** What gets the focus: "net", "screen" or null for the volume. */
    void open(String at) {
        refresh();
        shown = true;
        if (getVisibility() != VISIBLE) { setAlpha(0); box.setTranslationX(px(60)); }
        setVisibility(VISIBLE);
        animate().alpha(1).setDuration(240).withEndAction(null).start();
        box.animate().translationX(0).setDuration(320).setInterpolator(Ui.EASE).start();
        if ("screen".equals(at)) { screen.head.requestFocus(); screen.expand(true); }
        else ("net".equals(at) ? net : volume).requestFocus();
    }

    /** Back: first folds the open line, then closes the panel. */
    void back() {
        for (Row r : rows) if (r.wide) { r.expand(false); r.head.requestFocus(); return; }
        close();
    }

    void close() {
        if (!shown) return;
        shown = false;
        for (Row r : rows) if (r.wide) r.expand(false);
        closed.run();
        box.animate().translationX(px(60)).setDuration(220).setInterpolator(Ui.EASE).start();
        animate().alpha(0).setDuration(220).withEndAction(() -> { if (!shown) setVisibility(GONE); }).start();
    }

    /** Focus stays inside the panel while it is open. */
    @Override public View focusSearch(View from, int dir) {
        View v = super.focusSearch(from, dir);
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == this) return v;
        return from;
    }

    // ---- what the lines show

    void refresh() {
        ConnectivityManager cm = act.getSystemService(ConnectivityManager.class);
        NetworkCapabilities n = cm.getNetworkCapabilities(cm.getActiveNetwork());
        boolean wifi = n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        net.set(wifi ? Ui.WIFI : Ui.LAN, n == null ? Ui.t("Нет сети", "No network") : wifi ? "Wi-Fi" : Ui.t("Кабель", "Ethernet"), n != null);
        BluetoothAdapter b = adapter();
        boolean on = b != null && b.isEnabled();
        bt.set(Ui.BT, b == null ? Ui.t("Нет", "None") : on ? Ui.t("Вкл.", "On") : Ui.t("Выкл.", "Off"), on);
        volume.invalidate();
        long at = prefs.getLong("sleep_at", 0);
        int set = at > System.currentTimeMillis() ? prefs.getInt("sleep_min", 0) : 0;
        List<Chip> l = new ArrayList<>();
        for (int m : SLEEP) l.add(new Chip(m == 0 ? Ui.t("Выкл.", "Off") : m == 60 ? Ui.t("1 час", "1 hour") : m + Ui.t(" мин", " min"), m == set, () -> timer(m)));
        sleep.show(set == 0 ? Ui.t("Выкл.", "Off") : Ui.t("До ", "Until ") + DateFormat.getTimeFormat(act).format(new Date(at)), l);
        l = new ArrayList<>();
        Sound.Out now = sound.current();
        String chosen = sound.chosen();
        for (Sound.Out o : sound.available()) l.add(new Chip(o.label(), o.id().equals(chosen), () -> {
            if (!sound.choose(o)) say(Ui.t("Не удалось переключить на ", "Could not switch to ") + o.label());
            h.postDelayed(this::refresh, 300);
            h.postDelayed(this::refresh, 2500);
        }));
        l.add(new Chip(Ui.t("Проверить звук", "Test sound"), false, Sound::test));
        out.show(now == null ? Ui.t("Нет", "None") : now.label(), l);
        l = new ArrayList<>();
        boolean big = Screen.big(act), video = prefs.getBoolean("video", true);
        l.add(new Chip("1080p", !big, () -> { if (big) Screen.ask(act); }));
        l.add(new Chip("4K", big, () -> { if (!big) Screen.ask(act); }));
        if (Wall.hasVideo()) {
            l.add(new Chip(Ui.t("Видео", "Video"), video, () -> wall(true)));
            l.add(new Chip(Ui.t("Картинка", "Picture"), !video, () -> wall(false)));
        }
        screen.show(Screen.label(act), l);
        String st = Service.get(Service.state(act), "status");
        update.show(st.equals("applied") || st.equals("ready") || st.equals("available") ? Ui.t("Есть новое", "New version") : "", null);
    }

    private void wall(boolean on) { prefs.edit().putBoolean("video", on).apply(); wallpaper.run(); refresh(); }

    private void timer(int min) {
        long at = min == 0 ? 0 : System.currentTimeMillis() + min * 60_000L;
        prefs.edit().putLong("sleep_at", at).putInt("sleep_min", min).commit();
        arm();
        refresh();
    }

    /** Also after a restart: the time is kept. */
    private void arm() {
        h.removeCallbacks(goSleep);
        long left = prefs.getLong("sleep_at", 0) - System.currentTimeMillis();
        if (left > 0) h.postDelayed(goSleep, left);
    }

    private void sleepNow() {
        h.removeCallbacks(goSleep);
        prefs.edit().remove("sleep_at").apply();
        close();
        Service.send(act, "sleep");
    }

    private void power() {
        new AlertDialog.Builder(act).setTitle(Ui.t("Питание", "Power")).setItems(new String[]{Ui.t("Спящий режим", "Sleep"), Ui.t("Перезагрузить", "Restart"), Ui.t("Выключить", "Turn off")}, (d, i) -> {
            if (i == 0) sleepNow(); else Service.send(act, i == 1 ? "restart" : "poweroff");
        }).setNegativeButton(Ui.t("Отмена", "Cancel"), null).show();
    }

    private BluetoothAdapter adapter() {
        BluetoothManager m = act.getSystemService(BluetoothManager.class);
        return m == null ? null : m.getAdapter();
    }

    /** Off: switches it on. On: the devices (new ones are added there) or off. */
    private void bluetooth() {
        BluetoothAdapter b = adapter();
        if (b == null) { say(Ui.t("В этой приставке нет Bluetooth", "This box has no Bluetooth")); return; }
        if (!b.isEnabled()) { b.enable(); h.postDelayed(this::refresh, 1500); return; }
        new AlertDialog.Builder(act).setTitle("Bluetooth").setItems(new String[]{Ui.t("Устройства", "Devices"), Ui.t("Выключить", "Turn off")}, (d, i) -> {
            if (i == 0) open(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, "com.android.tv.settings/.accessories.BluetoothAccessoryActivity"); else { b.disable(); h.postDelayed(this::refresh, 1500); }
        }).setNegativeButton(Ui.t("Отмена", "Cancel"), null).show();
    }

    private void go(Intent i) { act.startActivity(i); }

    private void open(String action, String page) {
        List<Intent> l = new ArrayList<>(List.of(new Intent(action), new Intent(android.provider.Settings.ACTION_SETTINGS)));
        if (page != null) l.add(0, new Intent().setComponent(android.content.ComponentName.unflattenFromString(page)));
        for (Intent i : l)
            try { act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
            catch (android.content.ActivityNotFoundException | SecurityException e) { /* the next one */ }
        say(Ui.t("Этот раздел в сборке не найден", "This section is missing in the build"));
    }

    private void say(String s) { Toast.makeText(act, s, Toast.LENGTH_SHORT).show(); }

    // ---- parts

    private StateListDrawable field(int plain, float r) {
        StateListDrawable s = new StateListDrawable();
        s.setEnterFadeDuration(120);
        s.setExitFadeDuration(200);
        GradientDrawable f = Ui.box(act, 0xFF2A4A68, 0, r);
        f.setStroke(Math.max(2, px(2)), Ui.SKY);
        s.addState(new int[]{android.R.attr.state_focused}, f);
        s.addState(new int[]{}, Ui.box(act, plain, 0, r));
        return s;
    }

    /** "Network" and "Bluetooth". */
    private final class Card extends LinearLayout {
        final ImageView pic;
        final TextView state;

        Card(String name) {
            super(act);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(px(16), 0, px(10), 0);
            setBackground(field(0x1FFFFFFF, 18));
            setFocusable(true);
            setClickable(true);
            setDefaultFocusHighlightEnabled(false);
            pic = new ImageView(act);
            addView(pic, new LayoutParams(px(26), px(26)));
            LinearLayout t = new LinearLayout(act);
            t.setOrientation(VERTICAL);
            t.setPadding(px(14), 0, 0, 0);
            t.addView(Ui.text(act, name, 19, false));
            state = Ui.text(act, "", 16.5f, false);
            state.setPadding(0, px(5), 0, 0);
            t.addView(state);
            addView(t);
        }

        void set(String icon, String s, boolean on) {
            int c = on ? Ui.SKY : 0xFFB4BDCB;
            pic.setImageDrawable(new Ui.Glyph(icon, ColorStateList.valueOf(c)));
            state.setText(s);
            state.setTextColor(c);
        }
    }

    /** Volume line: left and right change it, OK mutes. */
    private final class Volume extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Ui.Glyph icon = new Ui.Glyph(Ui.VOL, Ui.ink());

        Volume() {
            super(act);
            setBackground(field(0x1FFFFFFF, 20));
            setFocusable(true);
            setClickable(true);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(Ui.t("Громкость", "Volume"));
            p.setTextSize(px(20));
            p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            setOnClickListener(v -> { act.getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0); invalidate(); });
        }

        @Override public boolean onKeyDown(int k, KeyEvent e) {
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) { sound.step(k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1); invalidate(); return true; }
            return super.onKeyDown(k, e);
        }

        @Override protected void onDraw(Canvas c) {
            float x = px(22), w = getWidth() - px(22), y = px(61);
            boolean mute = act.getSystemService(AudioManager.class).isStreamMute(AudioManager.STREAM_MUSIC), fixed = sound.fixed();
            float at = mute ? 0 : fixed ? 1 : sound.percent() / 100f;
            icon.setBounds(px(20), px(18), px(44), px(42));
            icon.draw(c);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(fixed ? Ui.t("Громкость на телевизоре", "Volume is set on the TV") : Ui.t("Громкость", "Volume"), px(58), px(37), p);
            p.setColor(Ui.SKY);
            p.setTextAlign(Paint.Align.RIGHT);
            if (!fixed) c.drawText(mute ? Ui.t("Без звука", "Muted") : Math.round(at * 100) + "%", w, px(37), p);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(px(6));
            p.setColor(0x4DFFFFFF);
            c.drawLine(x, y, w, y, p);
            p.setColor(Ui.SKY);
            float e = x + (w - x) * at;
            if (at > 0) c.drawLine(x, y, e, y, p);
            p.setColor(Color.WHITE);
            c.drawCircle(e, y, px(8), p);
        }
    }

    private record Chip(String name, boolean on, Runnable go) {}

    /** A line of the list; with a choice it unfolds into a white card. */
    private final class Row extends LinearLayout {
        final LinearLayout head, chips;
        final TextView name, value;
        final Ui.Glyph icon, arrow;
        boolean wide;
        private boolean tall;
        private ValueAnimator move;

        /** The choice goes down, one under another: for long names. */
        void tall() { tall = true; chips.setOrientation(VERTICAL); chips.setPadding(px(10), 0, px(10), px(8)); }

        private int size() { return tall ? chips.getChildCount() * px(42) + px(8) : px(54); }

        Row(String pic, String title, Runnable go) {
            super(act);
            setOrientation(VERTICAL);
            head = new LinearLayout(act);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(px(20), 0, px(12), 0);
            head.setBackground(field(0, 17));
            head.setFocusable(true);
            head.setClickable(true);
            head.setDefaultFocusHighlightEnabled(false);
            head.setContentDescription(title);
            head.setOnClickListener(v -> { if (go != null) go.run(); else expand(!wide); });
            icon = new Ui.Glyph(pic, Ui.ink());
            arrow = new Ui.Glyph(Ui.GO, Ui.ink());
            ImageView i = new ImageView(act), g = new ImageView(act);
            i.setImageDrawable(icon);
            g.setImageDrawable(arrow);
            head.addView(i, new LayoutParams(px(25), px(25)));
            name = Ui.text(act, title, 19.5f, false);
            name.setPadding(px(14), 0, px(8), 0);
            head.addView(name, new LayoutParams(0, -2, 1));
            value = Ui.text(act, "", 17, false);
            value.setTextColor(0xFFC3CCDA);
            head.addView(value);
            LayoutParams gp = new LayoutParams(px(20), px(20));
            gp.setMarginStart(px(6));
            head.addView(g, gp);
            addView(head, new LayoutParams(-1, px(47)));
            chips = new LinearLayout(act);
            chips.setPadding(px(10), 0, px(10), 0);
            chips.setVisibility(GONE);
            addView(chips, new LayoutParams(-1, 0));
        }

        void show(String v, List<Chip> l) {
            value.setText(v);
            if (l == null) return;
            int had = -1;
            for (int i = 0; i < chips.getChildCount(); i++) if (chips.getChildAt(i).isFocused()) had = i;
            // the same choice: only the marks change, so the focus stays where it is
            if (chips.getChildCount() != l.size()) { chips.removeAllViews(); for (Chip c : l) { LayoutParams p = tall ? new LayoutParams(-1, px(42)) : new LayoutParams(0, px(42), 1); p.setMargins(px(3), 0, px(3), 0); chips.addView(chip(), p); } if (wide) { chips.getLayoutParams().height = size(); chips.requestLayout(); } }
            for (int i = 0; i < l.size(); i++) {
                TextView t = (TextView) chips.getChildAt(i);
                Chip c = l.get(i);
                t.setText(c.on ? "✓ " + c.name : c.name);
                t.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), c.on ? 600 : 400, false));
                t.setActivated(c.on);
                t.setOnClickListener(x -> c.go.run());
            }
            if (had >= 0 && !l.isEmpty()) chips.getChildAt(Math.min(had, l.size() - 1)).requestFocus();
        }

        private TextView chip() {
            TextView t = Ui.text(act, "", 17, false);
            t.setGravity(tall ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
            if (tall) t.setPadding(px(18), 0, px(12), 0);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setFocusable(true);
            t.setClickable(true);
            t.setMaxLines(1);
            t.setDefaultFocusHighlightEnabled(false);
            t.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{Color.WHITE, 0xFF14202F}));
            StateListDrawable s = new StateListDrawable();
            s.setEnterFadeDuration(100);
            s.setExitFadeDuration(160);
            s.addState(new int[]{android.R.attr.state_focused}, Ui.box(act, Ui.DEEP, 0, 13));
            s.addState(new int[]{}, Ui.box(act, 0, 0, 13));
            t.setBackground(s);
            t.setOnKeyListener((v, k, e) -> { // up and down leave the choice
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int me = chips.indexOfChild(v);
                if (tall && k == KeyEvent.KEYCODE_DPAD_UP && me > 0) return chips.getChildAt(me - 1).requestFocus();
                if (tall && k == KeyEvent.KEYCODE_DPAD_DOWN && me < chips.getChildCount() - 1) return chips.getChildAt(me + 1).requestFocus();
                if (k == KeyEvent.KEYCODE_DPAD_UP) { expand(false); head.requestFocus(); return true; }
                if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                    int n = rows.indexOf(this) + 1;
                    expand(false);
                    (n < rows.size() ? rows.get(n).head : head).requestFocus();
                    return true;
                }
                return false;
            });
            return t;
        }

        void expand(boolean on) {
            if (on == wide || on && chips.getChildCount() == 0) return;
            if (on) for (Row r : rows) if (r.wide) r.expand(false);
            wide = on;
            int ink = on ? 0xFF14202F : Color.WHITE;
            setBackground(on ? Ui.box(act, 0xFFF7FAFF, 0, 17) : null);
            head.setBackground(on ? null : field(0, 17));
            name.setTextColor(ink);
            value.setTextColor(on ? 0xFF4A5A70 : 0xFFC3CCDA);
            icon.tint(ink);
            arrow.tint(ink);
            chips.setVisibility(VISIBLE);
            if (on) {
                int at = 0;
                for (int i = 0; i < chips.getChildCount(); i++) if (chips.getChildAt(i).isActivated()) { at = i; break; }
                chips.getChildAt(at).requestFocus();
            }
            head.setFocusable(!on);
            if (move != null) move.cancel();
            move = ValueAnimator.ofInt(chips.getLayoutParams().height, on ? size() : 0).setDuration(220);
            move.setInterpolator(Ui.EASE);
            move.addUpdateListener(a -> {
                int y = (int) a.getAnimatedValue();
                chips.getLayoutParams().height = y;
                chips.setAlpha(Math.min(1, y / (float) px(54)));
                chips.requestLayout();
                if (!wide && y == 0) chips.setVisibility(GONE);
            });
            move.start();
        }
    }
}
