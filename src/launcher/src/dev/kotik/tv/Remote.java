package dev.kotik.tv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;

/** Teaches the infrared receiver the buttons of any remote, one after another. Works before any button is known. */
public class Remote extends Activity {
    /** Linux input codes: the .kl file in keylayout turns them into Android keys. */
    static final Object[][] KEYS = {
        {"Вверх", 103}, {"Вниз", 108}, {"Влево", 105}, {"Вправо", 106}, {"OK", 352}, {"Назад", 158}, {"Домой", 172},
        {"Меню", 139}, {"ТВ", 377}, {"Синяя", 401}, {"Источник", 241}, {"Громче", 115}, {"Тише", 114}, {"Без звука", 113}, {"Пуск и пауза", 164}, {"Питание", 116}};
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView title, note;
    private Wait bar;
    private volatile boolean stop;
    private volatile Ir ir;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Color.BLACK);
        title = Ui.text(this, "Ищу приёмник", 60, true);
        title.setGravity(Gravity.CENTER);
        note = Ui.text(this, "", 23, false);
        note.setTextColor(Ui.MUTED);
        note.setGravity(Gravity.CENTER);
        note.setPadding(Ui.px(this, 160), Ui.px(this, 22), Ui.px(this, 160), Ui.px(this, 34));
        TextView done = Ui.action(this, null, "Готово", 58, 29);
        done.setOnClickListener(v -> finish());
        l.addView(title);
        l.addView(note);
        bar = new Wait(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.px(this, 520), Wait.height(this));
        p.bottomMargin = Ui.px(this, 34);
        l.addView(bar, p);
        l.addView(done, new LinearLayout.LayoutParams(-2, -2));
        setContentView(l);
        done.requestFocus();
        new Thread(this::learn, "remote").start();
    }

    /** Text without waiting: the bar goes away. */
    private void show(String t, String n) { show(t, n, false); }
    private void show(String t, String n, boolean wait) {
        h.post(() -> { title.setText(t); note.setText(n); bar.setVisibility(wait ? android.view.View.VISIBLE : android.view.View.INVISIBLE); });
    }

    static String name(int code) {
        for (Object[] k : KEYS) if ((int) k[1] == code) return (String) k[0];
        return "другая кнопка";
    }

    private void learn() {
        int ok = 0, misses = 0;
        try (Ir s = new Ir()) {
            ir = s;
            s.connect();
            String r = s.ask("STATUS");
            if (!r.startsWith("READY")) { show("Приёмник не найден", "USB и Bluetooth пульты и клавиатуры работают без настройки. Если приёмник в приставке есть, включи в BIOS Enhanced Consumer IR и перезагрузи её."); return; }
            String out = r.equals("READY 0") ? "" : " «Назад»: выйти.";
            for (int i = 0; i < KEYS.length && !stop; i++) {
                show("Нажми «" + KEYS[i][0] + "»", (i + 1) + " из " + KEYS.length + ". Нет такой кнопки? Подожди 12 секунд, и я её пропущу." + out, true);
                r = s.ask("LEARN " + KEYS[i][1]);
                if (r.startsWith("OK")) { ok++; misses = 0; }
                else if (r.startsWith("DUP")) {
                    String[] p = r.split(" ");
                    if (p[2].equals("158")) { h.post(this::finish); return; }   // the receiver is ours now, so this is the only way out from the remote
                    show("Эта кнопка уже занята", "Она записана как «" + name(Integer.parseInt(p[2])) + "». Попробуй другую.");
                    Thread.sleep(2200);
                    i--;
                } else if (r.equals("TIMEOUT")) {
                    if (++misses == 3 && ok == 0) { show("Пульт не слышно", "Проверь батарейки и тип пульта в BIOS: RC-6, Xbox или Generic. Повторить можно в быстрых настройках."); return; }
                } else { show("Не получилось", r); return; }
            }
            show("Пульт готов", "Запомнено кнопок: " + ok + ". Переучить можно в быстрых настройках.");
        } catch (IOException e) {
            if (!stop) show("Служба пульта не отвечает", "Перезагрузи приставку. Клавиатура пока работает.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override protected void onDestroy() {
        stop = true;
        Ir s = ir;
        if (s != null) s.cancel();
        super.onDestroy();
    }
}
