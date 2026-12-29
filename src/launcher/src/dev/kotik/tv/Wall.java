package dev.kotik.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import java.io.File;
import java.io.IOException;

/** Background of the home screen: a looped video, or its first frame when the video is off or does not play. */
final class Wall extends FrameLayout implements SurfaceHolder.Callback {
    private static final File VIDEO = new File("/system/etc/tv/wallpaper.mp4"), VIDEO4K = new File("/system/etc/tv/wallpaper4k.mp4");
    private final ArtView art;
    private final SurfaceView video;
    private MediaPlayer player;
    private boolean want, visible, ready, big;
    private long frames, lost;
    private int bad;

    Wall(Context c) {
        super(c);
        video = new SurfaceView(c);
        video.setVisibility(GONE);
        video.getHolder().addCallback(this);
        addView(video, new LayoutParams(-1, -1));
        art = new ArtView(c);
        addView(art, new LayoutParams(-1, -1));
        addView(new Shade(c), new LayoutParams(-1, -1));
    }

    static boolean hasVideo() { return VIDEO.canRead(); }

    /** Video plays only while the home screen is shown: apps need the decoder for themselves. */
    void set(boolean on, boolean shown) {
        want = on && hasVideo();
        visible = shown;
        if (want && visible) video.setVisibility(VISIBLE);
        else { stop(); video.setVisibility(GONE); if (!want) { art.animate().cancel(); art.setAlpha(1); } }
    }

    /** 4K only on a 4K screen and only while the video chip manages it; remembered until the next update. */
    private boolean fits4k() {
        android.view.Display d = getDisplay();
        return d != null && d.getMode().getPhysicalWidth() >= 3840 && VIDEO4K.canRead()
            && (force() || !build().equals(prefs().getString("wall4k_bad", "")));
    }
    private static boolean force() { return android.os.SystemProperties.getBoolean("debug.tv.wall4k", false); }
    private static String build() { return android.os.SystemProperties.get("ro.tv.build"); }
    private android.content.SharedPreferences prefs() { return getContext().getSharedPreferences("home", Context.MODE_PRIVATE); }

    /** Every 5 s: decoded by the processor, or frames lost for long? Then the 1080p file. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            MediaPlayer p = player;
            if (p == null || !big || force()) return;
            new Thread(() -> {
                String s = Clip.stat();
                post(() -> {
                    if (p != player) return;
                    long f = frames, l = lost;
                    try {
                        android.os.PersistableBundle m = p.getMetrics();
                        frames = m.getLong(MediaPlayer.MetricsConstants.FRAMES);
                        lost = m.getLong(MediaPlayer.MetricsConstants.FRAMES_DROPPED);
                    } catch (IllegalStateException e) { return; }
                    boolean slow = frames - f > 30 && (lost - l) * 10 > frames - f;
                    bad = s.contains(Clip.CPU) || slow ? bad + 1 : 0;
                    if (bad < 3) { postDelayed(watch, 5000); return; }
                    Log.w("KotikTv", "wallpaper: 4K is too heavy, using 1080p. " + Clip.line(s, Ui.t("Видео", "Video")) + ", lost " + lost + " of " + frames);
                    prefs().edit().putString("wall4k_bad", build()).apply();
                    surfaceCreated(video.getHolder());
                });
            }).start();
        }
    };

    private void stop() {
        removeCallbacks(watch);
        MediaPlayer p = player;
        player = null;
        ready = false;
        if (p != null) p.release();
    }

    @Override public void surfaceCreated(SurfaceHolder h) {
        if (!want || !visible) return;
        stop();
        MediaPlayer p = new MediaPlayer();
        player = p;
        try {
            big = fits4k();
            frames = lost = bad = 0;
            p.setDataSource((big ? VIDEO4K : VIDEO).getPath());
            if (big) postDelayed(watch, 6000);
            p.setSurface(h.getSurface());
            p.setLooping(true);
            p.setVolume(0, 0);
            p.setOnPreparedListener(x -> { if (x == player) x.start(); });
            p.setOnInfoListener((x, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && x == player) { ready = true; art.animate().alpha(0).setDuration(700).start(); }
                return false;
            });
            p.setOnErrorListener((x, what, extra) -> { Log.w("KotikTv", "wallpaper " + what + " " + extra); if (x != player) return true; boolean was = big; stop(); art.setAlpha(1); if (was) { prefs().edit().putString("wall4k_bad", build()).apply(); post(() -> surfaceCreated(h)); } return true; });
            p.prepareAsync();
        } catch (IOException | IllegalStateException e) { Log.w("KotikTv", "wallpaper " + e); stop(); art.setAlpha(1); }
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int he) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { stop(); }

    boolean playing() { return ready; }

    /** Slight darkening so that white text stays readable on snow. */
    private static final class Shade extends View {
        private final Paint p = new Paint(), q = new Paint();
        Shade(Context c) { super(c); }
        @Override protected void onSizeChanged(int w, int h, int a, int b) {
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x4D000510, 0x0D000510, 0x1A000510, 0x8C000510}, new float[]{0, .3f, .62f, 1}, Shader.TileMode.CLAMP));
            q.setShader(new LinearGradient(0, 0, w * .55f, 0, 0x4D000510, 0, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) { c.drawPaint(p); c.drawPaint(q); }
    }
}
