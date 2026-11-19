package com.clean.stickman.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Download speed test for the Health page: several parallel downloads from Cloudflare's speed-test server for a fixed
 * time, counting only what arrives after a ramp-up (TCP slow start would understate a fast line). Runs in the app,
 * not through ADB. Plain Java (no android.*) so a local server can test it. Blocking: call off the UI thread.
 */
public final class SpeedTest {
    private SpeedTest() {}

    /** Cloudflare's public speed-test endpoint: sends the asked number of bytes, no account, nothing stored. */
    public static final String URL = "https://speed.cloudflare.com/__down?bytes=25000000";
    public static final int STREAMS = 4;
    public static final long DURATION_MS = 10_000, WARMUP_MS = 2_000;

    public interface Progress { void on(double mbps, int pct); }

    /**
     * Mbit/s measured between warmupMs and durationMs. progress (may be null) gets the running figure about every
     * 250 ms, from the calling thread. Throws when nothing at all arrived.
     */
    public static double run(final String url, int streams, final long durationMs, long warmupMs, Progress progress)
            throws IOException {
        final AtomicLong bytes = new AtomicLong();
        final AtomicReference<IOException> err = new AtomicReference<>();
        final long start = System.currentTimeMillis();
        final long end = start + durationMs;
        Thread[] ts = new Thread[streams];
        for (int i = 0; i < streams; i++) {
            ts[i] = new Thread(() -> {
                byte[] buf = new byte[64 * 1024];
                while (System.currentTimeMillis() < end) {
                    HttpURLConnection c = null;
                    try {
                        c = (HttpURLConnection) new URL(url).openConnection();
                        c.setConnectTimeout(5000);
                        c.setReadTimeout(5000);
                        c.setUseCaches(false);
                        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                        InputStream in = c.getInputStream();
                        int n;
                        while (System.currentTimeMillis() < end && (n = in.read(buf)) > 0) bytes.addAndGet(n);
                    } catch (IOException e) {
                        err.compareAndSet(null, e);
                        try { Thread.sleep(300); } catch (InterruptedException ie) { return; }
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }, "speedtest-" + i);
            ts[i].setDaemon(true);
            ts[i].start();
        }
        long baseBytes = -1, baseAt = 0;
        double mbps = 0;
        while (true) {
            long now = System.currentTimeMillis();
            if (now >= end) break;
            try { Thread.sleep(250); } catch (InterruptedException e) { break; }
            now = System.currentTimeMillis();
            long b = bytes.get();
            if (baseBytes < 0 && now - start >= warmupMs) { baseBytes = b; baseAt = now; }
            if (baseBytes >= 0 && now > baseAt) mbps = (b - baseBytes) * 8.0 / (now - baseAt) / 1000.0;
            else if (now > start) mbps = b * 8.0 / (now - start) / 1000.0;
            if (progress != null) progress.on(mbps, (int) Math.min(100, (now - start) * 100 / durationMs));
        }
        for (Thread t : ts) try { t.join(6000); } catch (InterruptedException ignored) {}
        if (bytes.get() == 0) {
            IOException e = err.get();
            throw e != null ? e : new IOException("no data");
        }
        return mbps;
    }
}
