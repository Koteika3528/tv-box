package dev.kotik.tv;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Connection to irmapd, the service that owns the infrared receiver. */
final class Ir implements Closeable {
    private final LocalSocket s = new LocalSocket();
    private BufferedReader in;

    void connect() throws IOException {
        s.connect(new LocalSocketAddress("irmapd", LocalSocketAddress.Namespace.RESERVED));
        in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
    }

    String ask(String q) throws IOException {
        s.getOutputStream().write((q + "\n").getBytes(StandardCharsets.US_ASCII));
        String r = in.readLine();
        if (r == null) throw new EOFException();
        return r;
    }

    /** Stops a pending question from another thread. */
    void cancel() {
        try { s.shutdownInput(); s.shutdownOutput(); } catch (IOException e) { /* already closed */ }
    }

    @Override public void close() throws IOException { s.close(); }

    static void power(Runnable failed) {
        new Thread(() -> {
            try (Ir i = new Ir()) {
                i.connect();
                if (!i.ask("POWER").equals("OK")) failed.run();
            } catch (IOException e) { failed.run(); }
        }, "power").start();
    }
}
