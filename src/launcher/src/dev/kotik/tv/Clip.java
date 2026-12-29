package dev.kotik.tv;

import android.app.Activity;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Video check: plays 1080p60 clips from the image and says who decodes them, how many frames were lost and what the load was. */
public class Clip extends Activity implements SurfaceHolder.Callback {
    private static final String[][] CLIPS = {{"H.264, 1080p60", "test-h264.mp4"}, {"VP9, 1080p60", "test-vp9.webm"}};
    private static final int SECONDS = 12;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder done = new StringBuilder();
    private SurfaceView video;
    private TextView text, close;
    private MediaPlayer player;
    private volatile String load = "";
    private int at = -1;
    private boolean chip;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new SurfaceView(this);
        video.getHolder().addCallback(this);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.px(this, 28), Ui.px(this, 24), Ui.px(this, 28), Ui.px(this, 24));
        l.setBackground(Ui.box(this, 0xF00C0C0F, 0x1FFFFFFF, 36));
        text = Ui.text(this, "", 21, false);
        text.setLineSpacing(0, 1.3f);
        close = Ui.action(this, null, "Готово", 52, 26);
        close.setOnClickListener(v -> finish());
        l.addView(text);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = Ui.px(this, 18);
        l.addView(close, p);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.px(this, 620), -2, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(Ui.px(this, 40), 0, 0, Ui.px(this, 40));
        root.addView(l, lp);
        setContentView(root);
        close.requestFocus();
    }

    @Override public void surfaceCreated(SurfaceHolder s) { next(); }
    @Override public void surfaceChanged(SurfaceHolder s, int f, int w, int he) { }
    @Override public void surfaceDestroyed(SurfaceHolder s) { stop(); finish(); }
    private void stop() { h.removeCallbacksAndMessages(null); if (player != null) player.release(); player = null; }

    private void next() {
        if (++at >= CLIPS.length) { text.setText(done.toString().trim()); video.setVisibility(View.INVISIBLE); return; }
        text.setText(done + CLIPS[at][0] + "\nИграю " + SECONDS + " секунд…");
        MediaPlayer p = player = new MediaPlayer();
        chip = false;
        try {
            p.setDataSource("/system/etc/tv/" + CLIPS[at][1]);
            p.setSurface(video.getHolder().getSurface());
            p.setLooping(true);
            p.setVolume(0, 0);
            p.setOnErrorListener((x, a, c) -> { result("не играет (" + a + ")"); return true; });
            p.setOnPreparedListener(x -> { x.start(); look(); h.postDelayed(() -> result(null), SECONDS * 1000L); });
            p.prepareAsync();
        } catch (IOException | IllegalStateException e) { result("не играет: " + e.getMessage()); }
    }

    private void look() {
        new Thread(() -> { load = stat(); if (load.contains("декодер чипа")) chip = true; }).start();
        h.postDelayed(this::look, 2000);
    }

    private void result(String bad) {
        MediaPlayer p = player;
        if (p == null) return;
        String s = bad;
        if (s == null) {
            PersistableBundle m = p.getMetrics();
            long all = m.getLong(MediaPlayer.MetricsConstants.FRAMES), lost = m.getLong(MediaPlayer.MetricsConstants.FRAMES_DROPPED);
            s = (chip ? "Видеочип" : "Только процессор") + ", потеряно кадров: " + lost + " из " + all + "\n" + line(load, "ЦП") + "\nДекодер: " + m.getString(MediaPlayer.MetricsConstants.CODEC_VIDEO);
        }
        done.append(CLIPS[at][0]).append('\n').append(s).append("\n\n");
        stop();
        next();
    }

    static String line(String all, String start) { for (String s : all.split("\n")) if (s.startsWith(start)) return s; return ""; }

    /** One reading of the load since the last one; blocks, so never on the main thread. */
    static String stat() {
        try (LocalSocket k = new LocalSocket()) {
            k.connect(new LocalSocketAddress("tvstat", LocalSocketAddress.Namespace.RESERVED));
            return new String(k.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) { return ""; }
    }
}
