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
        {Ui.t("Вверх", "Up"), 103}, {Ui.t("Вниз", "Down"), 108}, {Ui.t("Влево", "Left"), 105}, {Ui.t("Вправо", "Right"), 106}, {"OK", 352}, {Ui.t("Назад", "Back"), 158}, {Ui.t("Домой", "Home"), 172},
        {Ui.t("Меню", "Menu"), 139}, {Ui.t("ТВ", "TV"), 377}, {Ui.t("Синяя", "Blue"), 401}, {Ui.t("Источник", "Source"), 241}, {Ui.t("Громче", "Volume up"), 115}, {Ui.t("Тише", "Volume down"), 114}, {Ui.t("Без звука", "Muted"), 113}, {Ui.t("Пуск и пауза", "Play / pause"), 164}, {Ui.t("Питание", "Power"), 116}};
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
        title = Ui.text(this, Ui.t("Ищу приёмник", "Looking for the receiver"), 60, true);
        title.setGravity(Gravity.CENTER);
        note = Ui.text(this, "", 23, false);
        note.setTextColor(Ui.MUTED);
        note.setGravity(Gravity.CENTER);
        note.setPadding(Ui.px(this, 160), Ui.px(this, 22), Ui.px(this, 160), Ui.px(this, 34));
        TextView done = Ui.action(this, null, Ui.t("Готово", "Done"), 58, 29);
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
        return Ui.t("другая кнопка", "another button");
    }

    private void learn() {
        int ok = 0, misses = 0;
        try (Ir s = new Ir()) {
            ir = s;
            s.connect();
            String r = s.ask("STATUS");
            if (!r.startsWith("READY")) { show(Ui.t("Приёмник не найден", "No receiver found"), Ui.t("USB и Bluetooth пульты и клавиатуры работают без настройки. Если приёмник в приставке есть, включи в BIOS Enhanced Consumer IR и перезагрузи её.", "USB and Bluetooth remotes and keyboards work without any setup. If the box has a receiver, turn on Enhanced Consumer IR in the BIOS and restart it.")); return; }
            String out = r.equals("READY 0") ? "" : Ui.t(" «Назад»: выйти.", " “Back” to leave.");
            for (int i = 0; i < KEYS.length && !stop; i++) {
                show(Ui.t("Нажми «", "Press “") + KEYS[i][0] + Ui.t("»", "”"), (i + 1) + Ui.t(" из ", " of ") + KEYS.length + Ui.t(". Нет такой кнопки? Подожди 12 секунд, и я её пропущу.", ". No such button? Wait 12 seconds and it is skipped.") + out, true);
                r = s.ask("LEARN " + KEYS[i][1]);
                if (r.startsWith("OK")) { ok++; misses = 0; }
                else if (r.startsWith("DUP")) {
                    String[] p = r.split(" ");
                    if (p[2].equals("158")) { h.post(this::finish); return; }   // the receiver is ours now, so this is the only way out from the remote
                    show(Ui.t("Эта кнопка уже занята", "This button is taken"), Ui.t("Она записана как «", "It is saved as “") + name(Integer.parseInt(p[2])) + Ui.t("». Попробуй другую.", "”. Try another one."));
                    Thread.sleep(2200);
                    i--;
                } else if (r.equals("TIMEOUT")) {
                    if (++misses == 3 && ok == 0) { show(Ui.t("Пульт не слышно", "Cannot hear the remote"), Ui.t("Проверь батарейки и тип пульта в BIOS: RC-6, Xbox или Generic. Повторить можно в быстрых настройках.", "Check the batteries and the remote type in the BIOS: RC-6, Xbox or Generic. You can try again from quick settings.")); return; }
                } else { show(Ui.t("Не получилось", "That did not work"), r); return; }
            }
            show(Ui.t("Пульт готов", "The remote is ready"), Ui.t("Запомнено кнопок: ", "Buttons learned: ") + ok + Ui.t(". Переучить можно в быстрых настройках.", ". You can teach it again from quick settings."));
        } catch (IOException e) {
            if (!stop) show(Ui.t("Служба пульта не отвечает", "The remote service does not answer"), Ui.t("Перезагрузи приставку. Клавиатура пока работает.", "Restart the box. A keyboard still works."));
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
