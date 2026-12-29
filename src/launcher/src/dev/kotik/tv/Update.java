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
        head = Ui.text(this, "Обновление", 46, true);
        head.setGravity(Gravity.CENTER);
        text = Ui.text(this, "", 23, false);
        text.setTextColor(Ui.MUTED);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, Ui.px(this, 20), 0, Ui.px(this, 26));
        bar = new Wait(this);
        btn = Ui.action(this, null, "Проверить", 58, 29);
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
        name = Ui.action(this, null, "Имя", 46, 23);
        name.setMaxWidth(Ui.px(this, 420));
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setOnClickListener(v -> rename());
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        tools.setClipChildren(false);
        tools.setClipToPadding(false);
        TextView clip = Ui.action(this, null, "Проверка видео", 46, 23);
        clip.setOnClickListener(v -> startActivity(new android.content.Intent(this, Clip.class)));
        when = Ui.action(this, null, "Обновлять", 46, 23);
        when.setOnClickListener(v -> {
            AlertDialog d = new AlertDialog.Builder(this).setTitle("Когда обновлять самой")
            .setItems(new String[]{"Ночью, с 3 до 7", "Днём, с 10 до 16", "В любое время, когда не смотрят", "Только вручную"}, (x, i) -> { send("when " + WHEN[i]); when.setText("…"); })
            .setNegativeButton("Отмена", null).show();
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
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Имя приставки").setMessage("Под ним её видят телефоны в домашней сети").setView(e)
            .setNegativeButton("Отмена", null).setPositiveButton("Сохранить", (x, w) -> {
                String s = e.getText().toString().trim();
                if (s.isEmpty()) return;
                try { Files.write(new File(getFilesDir(), "name.new").toPath(), s.getBytes(StandardCharsets.UTF_8)); send("name"); }
                catch (IOException ex) { text.setText(ex.toString()); }
            }).create();
        d.show();
        e.postDelayed(() -> { if (e.length() == 0) { e.setText(was); e.setSelection(e.length()); } }, 700);
    }

    private void send(String c) { if (Service.send(this, c)) sent = SystemClock.elapsedRealtime(); else text.setText("Не получилось записать команду"); }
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
            case "done": return "Обновление установлено: " + v + ".";
            case "back": return "Новая версия не запустилась, возвращена прежняя: " + v + ".";
            case "net": return "Сервер обновлений не отвечает. Проверь интернет и попробуй ещё раз.";
            case "sign": return "Подпись обновления не сошлась. Оно не будет установлено.";
            case "base": return "Обновление предназначено для другой версии.";
            case "space": return "Мало свободного места. Удали что-нибудь и попробуй ещё раз.";
            case "file": case "unpack": case "part": return "Файл обновления скачался с ошибкой. Попробуй ещё раз.";
            case "apply": return "Установить не удалось. Текущая система не изменилась.";
            default: return m;
        }
    }

    private void draw() {
        Map<String, String> m = state();
        String st = get(m, "status"), nw = get(m, "new"), notes = get(m, "notes").replace("\\n", "\n");
        ver.setText("Установлена версия " + (get(m, "cur").isEmpty() ? "…" : get(m, "cur")));
        name.setText("Имя: " + get(m, "name"));
        String wh = get(m, "when");
        when.setText(wh.equals("off") ? "Обновлять: вручную" : wh.equals("day") ? "Обновлять: днём" : wh.equals("any") ? "Обновлять: когда не смотрят" : "Обновлять: ночью");
        boolean wait = sent > 0 && SystemClock.elapsedRealtime() - sent < 12000 && new File(getFilesDir(), "cmd").exists();
        if (wait || st.equals("checking")) { show("Ищу обновление", "", -1, null, ""); return; }
        switch (st) {
            case "available": {
                String size = "";
                try { size = "\n\n" + Formatter.formatShortFileSize(this, Long.parseLong(get(m, "size"))); } catch (NumberFormatException e) { /* no size */ }
                show("Есть обновление " + nw, notes + size, -2, "Скачать", "download"); break;
            }
            case "downloading": show("Скачиваю " + nw, "Приставкой можно пользоваться", num(get(m, "progress")), null, ""); break;
            case "ready": show("Обновление " + nw + " готово", notes, -2, "Установить", "install"); break;
            case "installing": show("Устанавливаю " + nw, "Приставкой можно пользоваться. Останется только перезагрузка.", num(get(m, "progress")), null, ""); break;
            case "applied": show("Обновление " + nw + " установлено", wh.equals("off") ? "Включится после перезагрузки. Приставка откроет то же, что было." : "Включится после перезагрузки. Она пройдёт сама, когда приставку не смотрят, и откроет то же, что было.", -2, "Перезагрузить", "reboot"); break;
            case "off": show("Обновления не настроены", "В этой сборке нет адреса сервера обновлений или ключа подписи.", -2, null, ""); break;
            case "restart": show("Перезагружаюсь", "", -1, null, ""); break;
            case "error": show("Не получилось", message(get(m, "msg")), -2, "Повторить", "check"); break;
            case "none": {
                String s = get(m, "msg"), c = get(m, "checked");
                show("Установлена последняя версия", (s.isEmpty() ? "" : message(s) + "\n") + (c.isEmpty() ? "" : "Проверено " + c), -2, "Проверить", "check"); break;
            }
            default: show("Служба обновлений запускается", "Обычно это меньше минуты", -1, null, "");
        }
    }

    private void click() {
        if (act.equals("install"))
            new AlertDialog.Builder(this).setTitle("Установить обновление?")
                .setMessage("Займёт пару минут, потом приставка перезагрузится и откроет то же, что было. Если новая версия не запустится, вернётся прежняя.")
                .setNegativeButton("Позже", null).setPositiveButton("Установить", (d, w) -> send("install")).show();
        else if (!act.isEmpty()) send(act);
    }
}
