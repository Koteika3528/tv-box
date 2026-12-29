package dev.kotik.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioDeviceAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.audiopolicy.AudioProductStrategy;
import android.os.SystemProperties;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Chooses where media sound goes. The choice is remembered and applied again when the device comes back. */
final class Sound {
    /** id: auto, jack, hdmi.CARD.DEVICE (all three are for audio.sh), BT or USB */
    record Out(String id, String label) {}

    static final String AUTO = "auto";
    private final AudioManager am;
    private final SharedPreferences prefs;

    Sound(Context c) {
        am = c.getSystemService(AudioManager.class);
        prefs = c.getSharedPreferences("sound", Context.MODE_PRIVATE);
    }

    private static String kind(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLE_HEADSET: case AudioDeviceInfo.TYPE_BLE_SPEAKER: return "BT";
            case AudioDeviceInfo.TYPE_USB_DEVICE: case AudioDeviceInfo.TYPE_USB_HEADSET: return "USB";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "own";
            default: return "";
        }
    }

    private AudioDeviceInfo find(String kind) {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (kind(d.getType()).equals(kind)) return d;
        return null;
    }

    private Out out(String id) {
        if (id.equals(AUTO)) return new Out(AUTO, Ui.t("Автоматически", "Automatic"));
        if (id.startsWith("jack")) return new Out("jack", Ui.t("Наушники", "Headphones"));
        if (id.startsWith("hdmi")) {
            String n = SystemProperties.get("sys.tv.audio.name" + id.substring(4));
            return new Out(id, n.isEmpty() ? "HDMI" : "HDMI, " + n);
        }
        AudioDeviceInfo d = find(id);
        return new Out(id, id.equals("BT") && d != null && d.getProductName().length() > 0 ? d.getProductName().toString() : id.equals("BT") ? "Bluetooth" : "USB");
    }

    /** What there is to choose from: automatic first, then every output, also the chosen one that is not there now. */
    List<Out> available() {
        List<Out> l = new ArrayList<>(List.of(out(AUTO)));
        for (String id : SystemProperties.get("sys.tv.audio.list").split(" ")) if (!id.isEmpty()) l.add(out(id));   // written by audio.sh
        for (String k : new String[]{"BT", "USB"}) if (find(k) != null) l.add(out(k));
        String c = chosen();
        for (Out o : l) if (o.id.equals(c)) return l;
        l.add(new Out(c, out(c).label + Ui.t(" (не подключено)", " (not connected)")));
        return l;
    }

    private static AudioAttributes media() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build();
    }

    String chosen() {
        String s = prefs.getString("out", AUTO);
        return s.equals("HDMI") ? AUTO : s.equals("JACK") ? "jack" : s;   // as earlier versions wrote it
    }

    /** What really plays now, as the system reports it. */
    Out current() {
        try {
            for (AudioDeviceAttributes a : am.getDevicesForAttributes(media())) {
                String k = kind(a.getType());
                if (k.equals("BT") || k.equals("USB")) return out(k);
            }
        } catch (SecurityException e) { Log.w("KotikTv", "routing not allowed: " + e.getMessage()); }
        String now = SystemProperties.get("sys.tv.audio");
        return now.isEmpty() ? null : out(now);
    }

    boolean choose(Out o) {
        if (!route(o.id)) return false;
        prefs.edit().putString("out", o.id).apply();
        return true;
    }

    /** Called at start and whenever an output appears or goes. A chosen device that is not there: the system decides until it is back. */
    void restore() { if (!route(chosen())) prefer(null); }

    private boolean route(String id) {
        boolean own = id.equals("jack") || id.startsWith("hdmi");
        AudioDeviceInfo d = id.equals(AUTO) ? null : find(own ? "own" : id);
        if (!own && !id.equals(AUTO)) return d != null && prefer(d);
        try { if (!SystemProperties.get("persist.tv.audio").equals(id)) SystemProperties.set("persist.tv.audio", id); }   // the built-in card: the HAL is pointed at the right port
        catch (RuntimeException e) { Log.w("KotikTv", "output: " + e.getMessage()); return false; }
        return prefer(d);
    }

    /** null: as the system decides, Bluetooth headphones first. */
    private boolean prefer(AudioDeviceInfo d) {
        try {
            for (AudioProductStrategy s : AudioManager.getAudioProductStrategies())
                if (s.supportsAudioAttributes(media())) {
                    if (d != null) return am.setPreferredDeviceForStrategy(s, new AudioDeviceAttributes(d));
                    am.removePreferredDeviceForStrategy(s);
                }
            return d == null;
        } catch (SecurityException e) { Log.w("KotikTv", "routing not allowed: " + e.getMessage()); return false; }
    }

    /** Two short soft notes, only when the person asks. */
    static void test() {
        new Thread(() -> {
            int rate = 48000, n = rate * 9 / 10;
            short[] b = new short[n * 2];
            for (int i = 0; i < n; i++) {
                double t = i / (double) rate, v = 0;
                for (int k = 0; k < 2; k++) { double x = t - k * 0.3; if (x > 0) v += Math.sin(2 * Math.PI * (k == 0 ? 523.25 : 783.99) * x) * Math.min(1, x * 80) * Math.exp(-x * 6); }
                b[2 * i] = b[2 * i + 1] = (short) (v * 9000 * Math.min(1, (n - i) / 2000.0));
            }
            android.media.AudioTrack a = new android.media.AudioTrack.Builder().setAudioAttributes(media())
                .setAudioFormat(new android.media.AudioFormat.Builder().setSampleRate(rate).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(b.length * 2).setTransferMode(android.media.AudioTrack.MODE_STATIC).build();
            a.write(b, 0, b.length);
            a.play();
            try { Thread.sleep(1500); } catch (InterruptedException e) { /* the end */ }
            a.release();
        }).start();
    }

    int percent() {
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        return max == 0 ? 0 : Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max);
    }

    boolean fixed() { return am.isVolumeFixed(); }

    void step(int dir) {
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
    }
}
