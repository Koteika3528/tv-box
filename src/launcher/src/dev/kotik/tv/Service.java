package dev.kotik.tv;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/** Talk with the root service update.sh: commands go through files/cmd, answers are in files/state. */
final class Service {
    private Service() {}

    static boolean send(Context c, String s) {
        try {
            File t = new File(c.getFilesDir(), "cmd.tmp");
            Files.write(t.toPath(), s.getBytes(StandardCharsets.US_ASCII));
            return t.renameTo(new File(c.getFilesDir(), "cmd"));
        } catch (IOException e) { return false; }
    }

    static boolean waiting(Context c) { return new File(c.getFilesDir(), "cmd").exists(); }

    static Map<String, String> state(Context c) {
        Map<String, String> m = new HashMap<>();
        try {
            for (String s : Files.readAllLines(new File(c.getFilesDir(), "state").toPath())) {
                int i = s.indexOf('=');
                if (i > 0) m.put(s.substring(0, i), s.substring(i + 1));
            }
        } catch (IOException e) { /* the service has not written anything yet */ }
        return m;
    }

    static String get(Map<String, String> m, String k) { String v = m.get(k); return v == null ? "" : v; }
}
