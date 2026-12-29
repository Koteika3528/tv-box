package dev.kotik.tv;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Home screen: wallpaper, clock, state of the box, five chosen apps and the page with all of them. */
public class Home extends Activity {
    /** Our own drawings for plain system apps; other apps keep the icons of their makers. */
    private static final Map<String, String> OWN = Map.of(
        "com.android.tv.settings", Ui.GEAR, "com.android.settings", Ui.GEAR,
        "org.lineageos.updater", Ui.UPDATE,
        "com.android.documentsui", "M3 6h6l2 3h10v10H3z",
        "org.lineageos.jelly", "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0 -18zM3 12h18M12 3c5 5 5 13 0 18M12 3c-5 5 -5 13 0 18",
        "org.lineageos.twelve", "M9 18V6l10 -2v12M9 18a2.5 2.5 0 1 1 -5 0a2.5 2.5 0 0 1 5 0zM19 16a2.5 2.5 0 1 1 -5 0a2.5 2.5 0 0 1 5 0z",
        "org.lineageos.glimpse", "M4 4h16v16H4zM4 16l5 -5l5 5l2 -2l4 4M15 9h0.01",
        "com.android.deskclock", Ui.TIME);

    /** The first set of tiles. An app that is not there yet opens its page in the store. */
    private static final String FIRST = "com.google.android.youtube.tv org.xbmc.kodi com.android.vending org.videolan.vlc com.android.documentsui";
    private static final Map<String, String> NAMES = Map.of("com.google.android.youtube.tv", "YouTube", "org.xbmc.kodi", "Kodi",
        "com.android.vending", "Google Play", "org.videolan.vlc", "VLC", "com.android.documentsui", Ui.t("Файлы", "Files"));
    private final Handler h = new Handler(Looper.getMainLooper());
    private Sound sound;
    private Wall wall;
    private Panel panel;
    private FrameLayout base, all;
    private TextView clock, day, net, out, gear;
    private LinearLayout row;
    private Glide.Line line;
    private Shelf tv, other;
    private TextView tvHead, otherHead;
    private View before;
    private Tile more;
    private Wait wait;
    private IconPack pack;
    private SharedPreferences prefs;
    private boolean allOpen;
    private AlertDialog offer;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            status();
            offerUpdate();
            h.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };
    private final BroadcastReceiver pkgs = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { apps(); }
    }, time = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { status(); }
    };
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] a) { sound.restore(); changed(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] a) { changed(); }
        private void changed() { h.postDelayed(() -> { if (panel.isOpen()) panel.refresh(); }, 300); }
    };

    private int px(float u) { return Ui.px(this, u); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        sound = new Sound(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        wall = new Wall(this);
        root.addView(wall, new FrameLayout.LayoutParams(-1, -1));

        base = new FrameLayout(this);
        base.setClipChildren(false);
        clock = Ui.shade(Ui.text(this, "", 136, false));
        clock.setTypeface(Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 200, false));
        day = Ui.shade(Ui.text(this, "", 31, false));
        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.VERTICAL);
        clock.setSingleLine();
        when.addView(clock, new LinearLayout.LayoutParams(px(620), -2));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.setMargins(px(5), px(8), 0, 0);
        when.addView(day, dp);
        FrameLayout.LayoutParams wp = new FrameLayout.LayoutParams(-2, -2);
        wp.setMargins(px(64), px(164), 0, 0);
        base.addView(when, wp);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setClipChildren(false);
        net = sign(bar, Ui.LAN, "net");
        out = sign(bar, Ui.HDMI, "screen");
        gear = sign(bar, Ui.GEAR, null);
        gear.setContentDescription(Ui.t("Настройки", "Settings"));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.END);
        bp.setMargins(0, px(30), px(56), 0);
        base.addView(bar, bp);

        row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setPadding(px(58), 0, px(58), 0);
        line = new Glide.Line(this);
        line.addView(row, new FrameLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        rp.bottomMargin = px(44);
        base.addView(line, rp);
        root.addView(base, new FrameLayout.LayoutParams(-1, -1));

        all = allApps();
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        panel = new Panel(this, sound, this::wallpaper, () -> { hold(false); under(true); back(before); });
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        wait = new Wait(this);
        wait.setVisibility(View.GONE);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(px(520), Wait.height(this), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tp.bottomMargin = px(26);
        root.addView(wait, tp);
        setContentView(root);
        Screen.confirm(this);
        Screen.keyboards(this);
        Ui.appear(when, bar, line);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgs, f, Context.RECEIVER_EXPORTED);
        f = new IntentFilter(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(time, f, Context.RECEIVER_EXPORTED);
        getSystemService(AudioManager.class).registerAudioDeviceCallback(devices, h);
        apps();
        sound.restore();
    }

    @Override protected void onDestroy() {
        unregisterReceiver(pkgs);
        unregisterReceiver(time);
        getSystemService(AudioManager.class).unregisterAudioDeviceCallback(devices);
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override protected void onStart() {
        super.onStart();
        h.removeCallbacks(tick);
        tick.run();
        if (panel.isOpen()) panel.refresh();
        wallpaper();
    }

    /** Shows what is chosen in the settings. */
    private void wallpaper() { wall.set(prefs.getBoolean("video", true), true); }

    @Override protected void onStop() {
        opened();
        h.removeCallbacks(tick);
        wall.set(prefs.getBoolean("video", true), false);
        super.onStop();
    }

    /** The Home button: everything folds, the first tile has the focus. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (panel.isOpen()) panel.close();
        if (allOpen) showAll(false);
        first();
    }

    // ---- focus and keys

    private void first() { if (row.getChildCount() > 0) row.getChildAt(0).requestFocus(); }

    private void back(View v) {
        if (v == null || !v.isAttachedToWindow() || !v.requestFocus()) { if (allOpen) firstOfAll(); else first(); }
    }

    /** While a page lies over the home screen, nothing under it can get the focus. */
    private void hold(boolean on) {
        base.setDescendantFocusability(on || allOpen ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        all.setDescendantFocusability(on || !allOpen ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
    }

    private void showPanel(String at) { before = getCurrentFocus(); panel.open(at); hold(true); under(false); }

    /** What lies under the panel goes away, so that only the wallpaper shines through its glass. */
    private void under(boolean on) {
        ((View) gear.getParent()).animate().alpha(on ? 1 : 0).setDuration(240).start();
        for (int i = 0; i < row.getChildCount(); i++) if (on || row.getChildAt(i).getRight() - line.getScrollX() > px(790)) row.getChildAt(i).animate().alpha(on ? 1 : 0).setDuration(240).start();
    }

    /** The focus can get lost (a mouse, an app that went away): the next arrow brings it back. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && getCurrentFocus() == null)
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_TAB:
                    if (panel.isOpen()) panel.open(null); else if (allOpen) firstOfAll(); else first();
                    return true;
                default: break;
            }
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_F1 || k == KeyEvent.KEYCODE_SETTINGS) {
            if (panel.isOpen()) panel.close(); else showPanel(null);
            return true;
        }
        return super.onKeyDown(k, e);
    }

    @Override public void onBackPressed() {
        if (panel.isOpen()) panel.back(); else if (allOpen) showAll(false); else first();
    }

    // ---- top line

    private TextView sign(LinearLayout bar, String icon, String opens) {
        TextView t = Ui.shade(Ui.text(this, "", 20.5f, false));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(px(13), 0, px(13), 0);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.setEnterFadeDuration(140);
        s.setExitFadeDuration(220);
        s.addState(new int[]{android.R.attr.state_focused}, Ui.lit(this, 24));
        s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        t.setBackground(s);
        Ui.icon(t, icon, 28);
        t.setFocusable(true);
        t.setClickable(true);
        t.setDefaultFocusHighlightEnabled(false);
        t.setOnClickListener(v -> showPanel(opens));
        t.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_DPAD_DOWN || e.getAction() != KeyEvent.ACTION_DOWN) return false;
            back(before != null && before.getParent() == row ? before : null);
            return true;
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, px(48));
        p.setMarginStart(px(4));
        bar.addView(t, p);
        return t;
    }

    private void status() {
        Date now = new Date();
        clock.setText(DateFormat.getTimeFormat(this).format(now));
        String s = DateFormat.format("EEEE, d MMMM", now).toString();
        day.setText(s.substring(0, 1).toUpperCase(Locale.getDefault()) + s.substring(1));
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities n = cm.getNetworkCapabilities(cm.getActiveNetwork());
        boolean wifi = n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        Ui.icon(net, wifi ? Ui.WIFI : Ui.LAN, 28);
        net.setText(n == null ? Ui.t("Нет сети", "No network") : "");
        net.setCompoundDrawablePadding(n == null ? px(9) : 0);
        net.setContentDescription(n == null ? Ui.t("Нет сети", "No network") : wifi ? "Wi-Fi" : Ui.t("Кабель", "Ethernet"));
        Display d = getDisplay();
        if (d != null) out.setText(d.getMode().getPhysicalWidth() + " × " + d.getMode().getPhysicalHeight() + " · " + Math.round(d.getMode().getRefreshRate()) + Ui.t(" Гц", " Hz"));
        out.setCompoundDrawablePadding(px(11));
    }

    // ---- apps

    private List<ResolveInfo> query(String category) {
        List<ResolveInfo> l = getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0);
        l.removeIf(r -> r.activityInfo.packageName.equals(getPackageName()));
        return l;
    }

    private static ComponentName name(ResolveInfo r) { return new ComponentName(r.activityInfo.packageName, r.activityInfo.name); }

    private void apps() {
        PackageManager pm = getPackageManager();
        pack = IconPack.load(this, prefs.getString("icons", null));
        Object had = getCurrentFocus() == null ? null : getCurrentFocus().getTag();
        boolean inAll = getCurrentFocus() != null && getCurrentFocus().getParent() != row;
        List<ResolveInfo> t = query(Intent.CATEGORY_LEANBACK_LAUNCHER), rest = query(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : t) seen.add(r.activityInfo.packageName);
        rest.removeIf(r -> seen.contains(r.activityInfo.packageName));
        Comparator<ResolveInfo> abc = Comparator.comparing(r -> r.loadLabel(pm).toString(), String.CASE_INSENSITIVE_ORDER);
        t.sort(abc);
        rest.sort(abc);
        Map<String, ResolveInfo> have = new HashMap<>();
        for (ResolveInfo r : rest) have.putIfAbsent(r.activityInfo.packageName, r);
        for (ResolveInfo r : t) have.put(r.activityInfo.packageName, r);
        row.removeAllViews();
        for (int i = 0; i < chosen().length; i++) {
            String p = chosen()[i];
            if (have.containsKey(p)) row.addView(app(have.get(p), pm, i)); else row.addView(absent(p, i));
        }
        more = new Tile(this).set(Ui.t("Все приложения", "All apps"), dots());
        more.setTag("more");
        more.setOnClickListener(v -> showAll(true));
        up(more);
        row.addView(more);
        fill(tv, tvHead, t, pm);
        fill(other, otherHead, rest, pm);
        View v = had == null ? null : inAll ? find(had) : row.findViewWithTag(had);
        if (v != null) v.requestFocus(); else if (getCurrentFocus() == null && !panel.isOpen()) { if (allOpen) firstOfAll(); else first(); }
    }

    private View find(Object tag) { View v = tv.findViewWithTag(tag); return v != null ? v : other.findViewWithTag(tag); }

    private Drawable dots() {
        Ui.Glyph g = new Ui.Glyph(Ui.GRID, Ui.ink());
        g.p.setStrokeWidth(3.2f);
        return g;
    }

    private String[] chosen() { return prefs.getString("tiles", FIRST).split(" "); }

    private void fill(Shelf s, View head, List<ResolveInfo> l, PackageManager pm) {
        s.removeAllViews();
        for (ResolveInfo r : l) s.addView(app(r, pm, -1));
        head.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** From a tile of the bottom line the arrow up leads to the settings. */
    private void up(Tile t) {
        t.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_DPAD_UP || e.getAction() != KeyEvent.ACTION_DOWN) return false;
            before = v;
            gear.requestFocus();
            return true;
        });
    }

    /** @param at place in the bottom line, or -1 on the page of all apps */
    private Tile app(ResolveInfo r, PackageManager pm, int at) {
        ComponentName c = name(r);
        Drawable packed = pack == null ? null : pack.icon(c);
        String own = packed == null ? OWN.get(c.getPackageName()) : null, label = r.loadLabel(pm).toString();
        if (at >= 0 && NAMES.containsKey(c.getPackageName())) label = NAMES.get(c.getPackageName());
        Tile t = new Tile(this).set(label, packed != null ? packed : own != null ? new Ui.Glyph(own, Ui.ink()) : r.loadIcon(pm));
        t.setTag(c);
        t.setOnClickListener(v -> launch(new Intent(Intent.ACTION_MAIN).setComponent(c), v));
        String title = label;
        t.setOnLongClickListener(v -> { menu(c, title, at); return true; });
        if (at >= 0) up(t);
        return t;
    }

    private Tile absent(String p, int at) {
        String s = NAMES.getOrDefault(p, p);
        Tile t = new Tile(this).set(s, new Ui.Glyph(p.contains("youtube") || p.contains("vlc") ? Ui.PLAY : Ui.UPDATE, Ui.ink()));
        t.setTag(p);
        t.setContentDescription(s + Ui.t(", ещё не установлено", ", not installed yet"));
        t.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(s + Ui.t(" ещё не установлен", " is not installed yet")).setMessage(Ui.t("Открыть его страницу в Google Play?", "Open its page in Google Play?"))
            .setNegativeButton(Ui.t("Отмена", "Cancel"), null).setPositiveButton(Ui.t("Открыть", "Open"), (d, w) -> launch(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + p)), t)).show());
        t.setOnLongClickListener(v -> { choose(at); return true; });
        up(t);
        return t;
    }

    private void menu(ComponentName c, String label, int at) {
        List<String> n = new ArrayList<>(List.of(at >= 0 ? Ui.t("Поставить сюда другое", "Put another app here") : Ui.t("На главный экран", "Add to home screen"), Ui.t("Открывать кнопкой ТВ", "Open with the TV button"), Ui.t("Открывать синей кнопкой", "Open with the blue button"), Ui.t("Набор иконок", "Icon pack"), Ui.t("О приложении", "App info")));
        new AlertDialog.Builder(this).setTitle(label).setItems(n.toArray(new String[0]), (d, x) -> {
            switch (x) {
                case 0: if (at >= 0) choose(at); else place(c.getPackageName()); break;
                case 1: case 2: prefs.edit().putString(x == 1 ? "key_tv" : "key_blue", c.flattenToString()).apply(); break;
                case 3: chooseIcons(); break;
                default: launch(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.getPackageName(), null)), null);
            }
        }).show();
    }

    /** Which app stands in this place of the bottom line. */
    private void choose(int at) {
        PackageManager pm = getPackageManager();
        Map<String, String> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String k : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER})
            for (ResolveInfo r : query(k)) if (!Arrays.asList(chosen()).contains(r.activityInfo.packageName)) m.put(r.loadLabel(pm).toString(), r.activityInfo.packageName);
        String[] n = m.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(Ui.t("Что поставить сюда", "What goes here?")).setItems(n, (d, x) -> put(at, m.get(n[x]))).setNegativeButton(Ui.t("Отмена", "Cancel"), null).show();
    }

    private void place(String p) {
        if (Arrays.asList(chosen()).contains(p)) { Toast.makeText(this, Ui.t("Уже на главном экране", "Already on the home screen"), Toast.LENGTH_SHORT).show(); return; }
        String[] n = new String[chosen().length];
        for (int i = 0; i < n.length; i++) n[i] = Ui.t("Вместо «", "Instead of “") + NAMES.getOrDefault(chosen()[i], label(chosen()[i])) + Ui.t("»", "”");
        new AlertDialog.Builder(this).setTitle(Ui.t("Какое место", "Which place?")).setItems(n, (d, x) -> put(x, p)).setNegativeButton(Ui.t("Отмена", "Cancel"), null).show();
    }

    private String label(String p) {
        try { return getPackageManager().getApplicationInfo(p, 0).loadLabel(getPackageManager()).toString(); } catch (PackageManager.NameNotFoundException e) { return p; }
    }

    private void put(int at, String p) {
        String[] l = chosen();
        l[at] = p;
        prefs.edit().putString("tiles", String.join(" ", l)).apply();
        apps();
        if (!allOpen) row.getChildAt(Math.min(at, row.getChildCount() - 1)).requestFocus();
    }

    private void chooseIcons() {
        Map<String, String> m = IconPack.installed(getPackageManager());
        if (m.isEmpty()) { Toast.makeText(this, Ui.t("Наборов иконок пока нет: установи любой в формате ADW или Nova", "No icon packs yet: install any pack in ADW or Nova format"), Toast.LENGTH_LONG).show(); return; }
        List<String> ids = new ArrayList<>(m.keySet()), names = new ArrayList<>(m.values());
        ids.add(0, null);
        names.add(0, Ui.t("Обычные иконки", "Default icons"));
        new AlertDialog.Builder(this).setTitle(Ui.t("Набор иконок", "Icon pack")).setItems(names.toArray(new String[0]), (d, x) -> {
            if (ids.get(x) == null) prefs.edit().remove("icons").apply(); else prefs.edit().putString("icons", ids.get(x)).apply();
            apps();
        }).show();
    }

    // ---- all apps

    private FrameLayout allApps() {
        FrameLayout f = new FrameLayout(this) {
            @Override public View focusSearch(View from, int dir) {
                View v = super.focusSearch(from, dir);
                for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == this) return v;
                return from;
            }
        };
        f.setBackgroundColor(0xB8050A14);
        f.setVisibility(View.GONE);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false);
        l.setPadding(px(58), px(34), px(58), px(30));
        l.addView(Ui.text(this, Ui.t("Все приложения", "All apps"), 40, true), pad(0, 20));
        l.addView(tvHead = head(Ui.t("Для телевизора", "Made for TV")), pad(0, 8));
        l.addView(tv = new Shelf(this));
        l.addView(otherHead = head(Ui.t("Остальные", "Other")), pad(6, 8));
        l.addView(other = new Shelf(this));
        Glide.Page s = new Glide.Page(this);
        s.addView(l);
        f.addView(s, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private TextView head(String s) { TextView t = Ui.text(this, s, 20, false); t.setTextColor(0xFFC3CCDA); return t; }

    private LinearLayout.LayoutParams pad(int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(px(7), px(top), 0, px(bottom));
        return p;
    }

    private void firstOfAll() { Shelf s = tv.getChildCount() > 0 ? tv : other; if (s.getChildCount() > 0) s.getChildAt(0).requestFocus(); }

    private void showAll(boolean on) {
        allOpen = on;
        if (on) {
            if (all.getVisibility() != View.VISIBLE) { all.setAlpha(0); all.setTranslationY(px(36)); }
            all.setVisibility(View.VISIBLE);
        }
        hold(false);
        if (on) firstOfAll(); else more.requestFocus();
        all.animate().alpha(on ? 1 : 0).translationY(on ? 0 : px(36)).setDuration(on ? 320 : 220).setInterpolator(Ui.EASE)
            .withEndAction(() -> { if (!allOpen) all.setVisibility(View.GONE); }).start();
        base.animate().alpha(on ? 0 : 1).setDuration(on ? 220 : 320).start();
    }

    // ---- updates

    /** Once a day, only here and only when a new version is ready and waits for a restart. */
    private void offerUpdate() {
        Map<String, String> m = Service.state(this);
        String v = Service.get(m, "new"), key = v + " " + System.currentTimeMillis() / 86_400_000L;
        if (!Service.get(m, "status").equals("applied") || key.equals(prefs.getString("later", "")) || panel.isOpen() || allOpen || !hasWindowFocus() || offer != null && offer.isShowing()) return;
        prefs.edit().putString("later", key).apply();
        offer = new AlertDialog.Builder(this).setTitle(Ui.t("Готово обновление ", "Update ready: ") + v)
            .setMessage(Service.get(m, "notes").replace("\\n", "\n") + Ui.t("\n\nПриставка перезагрузится, это около минуты, и откроет то же самое. «Позже»: обновится сама, когда её никто не смотрит.", "\n\nThe box restarts in about a minute and opens what was on the screen. “Later”: it updates by itself when nobody is watching."))
            .setNegativeButton(Ui.t("Позже", "Later"), null).setPositiveButton(Ui.t("Обновить сейчас", "Update now"), (d, w) -> Service.send(this, "reboot")).show();
    }

    // ---- starting apps

    /** A slow program: the bar shows that the press was heard. */
    private final Runnable starting = () -> wait.setVisibility(View.VISIBLE), started = () -> wait.setVisibility(View.GONE);
    private void opened() { h.removeCallbacks(starting); h.removeCallbacks(started); started.run(); }

    private void launch(Intent i, View from) {
        Bundle grow = from == null ? null : ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), grow); h.postDelayed(starting, 350); h.postDelayed(started, 12_000); }
        catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, Ui.t("Не открылось", "Could not open it"), Toast.LENGTH_SHORT).show(); }
    }
}
