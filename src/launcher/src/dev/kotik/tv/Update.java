package dev.kotik.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

/** Software update screen. It installs nothing itself: writes files/cmd, the root service update.sh answers in files/state. */
public class Update extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private static final String[] WHEN = {"night", "day", "any", "off"};
    private TextView head, text, ver, btn, name, when;
    private Wait bar;
    private String act = "";
    private long sent;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Color.BLACK);
        l.setPadding(Ui.px(this, 180), 0, Ui.px(this, 180), 0);
        head = Ui.text(this, Ui.t("Обновление", "Update"), 46, true);
        head.setGravity(Gravity.CENTER);
        text = Ui.text(this, "", 23, false);
        text.setTextColor(Ui.MUTED);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, Ui.px(this, 20), 0, Ui.px(this, 26));
        bar = new Wait(this);
        btn = Ui.action(this, null, Ui.t("Проверить", "Check"), 58, 29);
        btn.setOnClickListener(v -> click());
        ver = Ui.text(this, "", 18, false);
        ver.setTextColor(Ui.MUTED);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, Ui.px(this, 34), 0, 0);
        l.addView(head);
        l.addView(text);
        l.addView(bar, new LinearLayout.LayoutParams(Ui.px(this, 520), Wait.height(this)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = Ui.px(this, 22);
        l.addView(btn, p);
        l.addView(ver);
        name = Ui.action(this, null, Ui.t("Имя", "Name"), 46, 23);
        name.setMaxWidth(Ui.px(this, 420));
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setOnClickListener(v -> rename());
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        tools.setClipChildren(false);
        tools.setClipToPadding(false);
        TextView clip = Ui.action(this, null, Ui.t("Проверка видео", "Video test"), 46, 23);
        clip.setOnClickListener(v -> startActivity(new android.content.Intent(this, Clip.class)));
        when = Ui.action(this, null, Ui.t("Обновлять", "Schedule"), 46, 23);
        when.setOnClickListener(v -> {
            AlertDialog d = new AlertDialog.Builder(this).setTitle(Ui.t("Когда обновлять самой", "When to update by itself"))
            .setItems(new String[]{Ui.t("Ночью, с 3 до 7", "At night, 3 to 7 am"), Ui.t("Днём, с 10 до 16", "During the day, 10 am to 4 pm"), Ui.t("В любое время, когда не смотрят", "Any time nobody is watching"), Ui.t("Только вручную", "Only by hand")}, (x, i) -> { send("when " + WHEN[i]); when.setText("…"); })
            .setNegativeButton(Ui.t("Отмена", "Cancel"), null).show();
            int at = java.util.Arrays.asList(WHEN).indexOf(get(state(), "when")); if (at > 0) d.getListView().post(() -> d.getListView().setSelection(at));
        });
        for (TextView t : new TextView[]{name, when, clip}) {
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.setMargins(Ui.px(this, 8), 0, Ui.px(this, 8), 0);
            tools.addView(t, tp);
        }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = Ui.px(this, 26);
        l.setClipChildren(false);
        l.addView(tools, rp);
        setContentView(l);
        btn.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        String s = get(state(), "status");
        if (s.equals("none") || s.equals("error")) send("check");
        tick.run();
    }

    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private final Runnable tick = new Runnable() { @Override public void run() { draw(); h.postDelayed(this, 700); } };

    /** Phones in the home network see this name in the list of screens. */
    private void rename() {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);   // with suggestions the on-screen keyboard wipes what is there
        e.setSingleLine();
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        String was = get(state(), "name"); e.setText(was); e.setSelection(e.length());
        AlertDialog d = new AlertDialog.Builder(this).setTitle(Ui.t("Имя приставки", "Name of the box")).setMessage(Ui.t("Под ним её видят телефоны в домашней сети", "Phones in the home network see it under this name")).setView(e)
            .setNegativeButton(Ui.t("Отмена", "Cancel"), null).setPositiveButton(Ui.t("Сохранить", "Save"), (x, w) -> {
                String s = e.getText().toString().trim();
                if (s.isEmpty()) return;
                try { Files.write(new File(getFilesDir(), "name.new").toPath(), s.getBytes(StandardCharsets.UTF_8)); send("name"); }
                catch (IOException ex) { text.setText(ex.toString()); }
            }).create();
        d.show();
        e.postDelayed(() -> { if (e.length() == 0) { e.setText(was); e.setSelection(e.length()); } }, 700);
    }

    private void send(String c) { if (Service.send(this, c)) sent = SystemClock.elapsedRealtime(); else text.setText(Ui.t("Не получилось записать команду", "Could not write the command")); }
    private Map<String, String> state() { return Service.state(this); }

    private static String get(Map<String, String> m, String k) { String v = m.get(k); return v == null ? "" : v; }
    private static int num(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; } }

    private void show(String t, String n, int progress, String button, String action) {
        if (!t.contentEquals(head.getText())) head.setText(t);
        if (!n.contentEquals(text.getText())) text.setText(n);
        bar.setVisibility(progress == -2 ? View.INVISIBLE : View.VISIBLE);
        if (progress >= -1) bar.set(progress);
        boolean back = btn.getVisibility() != View.VISIBLE;   // it was away, and the focus went to a neighbour
        btn.setVisibility(button == null ? View.INVISIBLE : View.VISIBLE);
        if (button != null) { btn.setText(button); if (back || getCurrentFocus() == null) btn.requestFocus(); }
        act = action;
    }

    private static String message(String m) {
        String[] p = m.split(":", 2);
        String v = p.length > 1 ? p[1] : "";
        switch (p[0]) {
            case "done": return Ui.t("Обновление установлено: ", "Update installed: ") + v + ".";
            case "back": return Ui.t("Новая версия не запустилась, возвращена прежняя: ", "The new version did not start, the previous one is back: ") + v + ".";
            case "net": return Ui.t("Сервер обновлений не отвечает. Проверь интернет и попробуй ещё раз.", "The update server does not answer. Check the internet and try again.");
            case "sign": return Ui.t("Подпись обновления не сошлась. Оно не будет установлено.", "The signature of the update is wrong. It will not be installed.");
            case "base": return Ui.t("Обновление предназначено для другой версии.", "This update is for another version.");
            case "space": return Ui.t("Мало свободного места. Удали что-нибудь и попробуй ещё раз.", "Not enough free space. Delete something and try again.");
            case "file": case "unpack": case "part": return Ui.t("Файл обновления скачался с ошибкой. Попробуй ещё раз.", "The update file is damaged. Try again.");
            case "apply": return Ui.t("Установить не удалось. Текущая система не изменилась.", "The installation failed. The running system has not changed.");
            default: return m;
        }
    }

    private void draw() {
        Map<String, String> m = state();
        String st = get(m, "status"), nw = get(m, "new"), notes = get(m, "notes").replace("\\n", "\n");
        ver.setText(Ui.t("Установлена версия ", "Installed version ") + (get(m, "cur").isEmpty() ? "…" : get(m, "cur")));
        name.setText(Ui.t("Имя: ", "Name: ") + get(m, "name"));
        String wh = get(m, "when");
        when.setText(wh.equals("off") ? Ui.t("Обновлять: вручную", "Updates: by hand") : wh.equals("day") ? Ui.t("Обновлять: днём", "Updates: during the day") : wh.equals("any") ? Ui.t("Обновлять: когда не смотрят", "Updates: when nobody watches") : Ui.t("Обновлять: ночью", "Updates: at night"));
        boolean wait = sent > 0 && SystemClock.elapsedRealtime() - sent < 12000 && new File(getFilesDir(), "cmd").exists();
        if (wait || st.equals("checking")) { show(Ui.t("Ищу обновление", "Looking for updates"), "", -1, null, ""); return; }
        switch (st) {
            case "available": {
                String size = "";
                try { size = "\n\n" + Formatter.formatShortFileSize(this, Long.parseLong(get(m, "size"))); } catch (NumberFormatException e) { /* no size */ }
                show(Ui.t("Есть обновление ", "Update available: ") + nw, notes + size, -2, Ui.t("Скачать", "Download"), "download"); break;
            }
            case "downloading": show(Ui.t("Скачиваю ", "Downloading ") + nw, Ui.t("Приставкой можно пользоваться", "You can keep using the box"), num(get(m, "progress")), null, ""); break;
            case "ready": show(Ui.t("Обновление ", "Update ") + nw + Ui.t(" готово", " is ready"), notes, -2, Ui.t("Установить", "Install"), "install"); break;
            case "installing": show(Ui.t("Устанавливаю ", "Installing ") + nw, Ui.t("Приставкой можно пользоваться. Останется только перезагрузка.", "You can keep using the box. Only a restart will be left."), num(get(m, "progress")), null, ""); break;
            case "applied": show(Ui.t("Обновление ", "Update ") + nw + Ui.t(" установлено", " is installed"), wh.equals("off") ? Ui.t("Включится после перезагрузки. Приставка откроет то же, что было.", "It starts after a restart. The box opens what was on the screen.") : Ui.t("Включится после перезагрузки. Она пройдёт сама, когда приставку не смотрят, и откроет то же, что было.", "It starts after a restart. The box restarts by itself when nobody is watching and opens what was on the screen."), -2, Ui.t("Перезагрузить", "Restart"), "reboot"); break;
            case "off": show(Ui.t("Обновления не настроены", "Updates are not set up"), Ui.t("В этой сборке нет адреса сервера обновлений или ключа подписи.", "This build has no update server address or signing key."), -2, null, ""); break;
            case "restart": show(Ui.t("Перезагружаюсь", "Restarting"), "", -1, null, ""); break;
            case "error": show(Ui.t("Не получилось", "That did not work"), message(get(m, "msg")), -2, Ui.t("Повторить", "Try again"), "check"); break;
            case "none": {
                String s = get(m, "msg"), c = get(m, "checked");
                show(Ui.t("Установлена последняя версия", "You have the latest version"), (s.isEmpty() ? "" : message(s) + "\n") + (c.isEmpty() ? "" : Ui.t("Проверено ", "Checked ") + c), -2, Ui.t("Проверить", "Check"), "check"); break;
            }
            default: show(Ui.t("Служба обновлений запускается", "The update service is starting"), Ui.t("Обычно это меньше минуты", "It usually takes less than a minute"), -1, null, "");
        }
    }

    private void click() {
        if (act.equals("install"))
            new AlertDialog.Builder(this).setTitle(Ui.t("Установить обновление?", "Install the update?"))
                .setMessage(Ui.t("Займёт пару минут, потом приставка перезагрузится и откроет то же, что было. Если новая версия не запустится, вернётся прежняя.", "It takes a couple of minutes, then the box restarts and opens what was on the screen. If the new version does not start, the previous one comes back."))
                .setNegativeButton(Ui.t("Позже", "Later"), null).setPositiveButton(Ui.t("Установить", "Install"), (d, w) -> send("install")).show();
        else if (!act.isEmpty()) send(act);
    }
}
