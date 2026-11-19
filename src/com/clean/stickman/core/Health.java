package com.clean.stickman.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Health page's report: parses HealthCmds.report output, judges each part (findings, worst first) and writes the
 * shareable text. Plain Java, no android.*.
 */
public final class Health {
    public interface Label { String of(String pkg); }

    /** How a finding reads: fine, worth a look, or the likely cause of trouble. */
    public enum Level { OK, WARN, BAD }

    public static final class Finding {
        public final Level level;
        public final String title, detail;
        /** The app of a crash finding; null for the others. */
        public final String pkg;
        Finding(Level level, String title, String detail) { this(level, title, detail, null); }
        Finding(Level level, String title, String detail, String pkg) {
            this.level = level; this.title = title; this.detail = detail; this.pkg = pkg;
        }
        @Override public String toString() { return level + " " + title + (detail == null ? "" : ": " + detail); }
    }

    /** One app's crashes and freezes ("isn't responding") in Android's record. */
    public static final class Crash {
        public final String pkg;
        public int crashes, freezes;
        /** A system (Amazon / Android) app: no Clear data offered. */
        public boolean system;
        /** Newest entry, "yyyy-MM-dd HH:mm:ss". */
        public String last = "";
        Crash(String pkg) { this.pkg = pkg; }
        public int total() { return crashes + freezes; }
    }

    private static final Pattern MEM = Pattern.compile("^(MemTotal|MemAvailable):\\s+(\\d+)\\s*kB");
    private static final Pattern TEMP = Pattern.compile("mValue=(-?[0-9.]+).*?mName=([A-Za-z0-9_\\-]+)");
    private static final Pattern RSSI = Pattern.compile("RSSI:\\s*(-?\\d+)");
    private static final Pattern LINK = Pattern.compile("Link speed:\\s*(\\d+)\\s*Mbps");
    private static final Pattern FREQ = Pattern.compile("Frequency:\\s*(\\d+)\\s*MHz");
    private static final Pattern SSID = Pattern.compile("SSID:\\s*\"([^\"]*)\"");
    private static final Pattern DROP = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2} [0-9:]+) (data|system)_app_(crash|anr) \\(");
    private static final Pattern DATE = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})");

    public String model, maker, fireOs, kodi, recordSince, ssid;
    public int sdk, rssi, linkMbps = -1, freqMhz = -1;
    public long uptimeSec = -1, memTotalMb, memAvailMb, dataTotalMb = -1, dataFreeMb = -1;
    /** Highest reading per sensor (CPU, GPU, SKIN...), in the order first seen. */
    public final Map<String, Float> temps = new LinkedHashMap<>();
    /** Apps with crashes or freezes, most first. */
    public final List<Crash> crashes = new ArrayList<>();

    public static Health parse(String out) {
        Health h = new Health();
        if (out == null) return h;
        Map<String, Crash> byPkg = new LinkedHashMap<>();
        String[] pending = null;   // {time, kind, system} of a dropbox header waiting for its Process: line
        for (String raw : out.split("\r?\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m;
            if (line.startsWith("MODEL ")) h.model = rest(line);
            else if (line.startsWith("MAKER ")) h.maker = rest(line);
            else if (line.startsWith("OS ")) h.fireOs = rest(line);
            else if (line.startsWith("SDK ")) h.sdk = num(rest(line));
            else if (line.startsWith("UP ")) {
                String r = rest(line);
                int sp = r.indexOf(' ');
                try { h.uptimeSec = (long) Double.parseDouble(sp < 0 ? r : r.substring(0, sp)); } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("DF ")) {
                // DF <fs> <1K-blocks> <used> <available> <use%> <mount>
                String[] f = rest(line).split("\\s+");
                if (f.length >= 4) {
                    long total = num(f[1]), avail = num(f[3]);
                    if (total > 0) { h.dataTotalMb = total / 1024; h.dataFreeMb = avail / 1024; }
                }
            } else if (line.startsWith("DBFIRST")) {
                Matcher d = DATE.matcher(line);
                if (d.find()) h.recordSince = d.group(1);
            } else if (line.startsWith("KODI ")) h.kodi = rest(line);
            else if ((m = MEM.matcher(line)).find()) {
                long mb = Long.parseLong(m.group(2)) / 1024;
                if (m.group(1).equals("MemTotal")) h.memTotalMb = mb; else h.memAvailMb = mb;
            } else if ((m = TEMP.matcher(line)).find()) {
                try {
                    float v = Float.parseFloat(m.group(1));
                    Float old = h.temps.get(m.group(2));
                    if (v > -40 && v < 200 && (old == null || v > old)) h.temps.put(m.group(2), v);
                } catch (NumberFormatException ignored) {}
            } else if ((m = RSSI.matcher(line)).find()) {
                h.rssi = Integer.parseInt(m.group(1));
                Matcher x;
                if ((x = LINK.matcher(line)).find()) h.linkMbps = Integer.parseInt(x.group(1));
                if ((x = FREQ.matcher(line)).find()) h.freqMhz = Integer.parseInt(x.group(1));
                if ((x = SSID.matcher(line)).find()) h.ssid = x.group(1);
            } else if ((m = DROP.matcher(line)).find()) {
                pending = new String[] { m.group(1), m.group(3), m.group(2) };
            } else if (line.startsWith("Process: ") && pending != null) {
                String pkg = rest(line);
                int c = pkg.indexOf(':');   // "com.app:service" is still com.app
                if (c > 0) pkg = pkg.substring(0, c);
                if (!pkg.isEmpty()) {
                    Crash cr = byPkg.get(pkg);
                    if (cr == null) byPkg.put(pkg, cr = new Crash(pkg));
                    if ("crash".equals(pending[1])) cr.crashes++; else cr.freezes++;
                    if ("system".equals(pending[2])) cr.system = true;
                    if (pending[0].compareTo(cr.last) > 0) cr.last = pending[0];
                }
                pending = null;
            }
        }
        h.crashes.addAll(byPkg.values());
        Collections.sort(h.crashes, (a, b) -> b.total() != a.total() ? b.total() - a.total() : b.last.compareTo(a.last));
        return h;
    }

    private static String rest(String line) {
        int sp = line.indexOf(' ');
        return sp < 0 ? "" : line.substring(sp + 1).trim();
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    /** Highest CPU reading, or the highest of any sensor when there is no CPU one; NaN when none. */
    public float cpuTemp() {
        Float c = temps.get("CPU");
        if (c != null) return c;
        float max = Float.NaN;
        for (float v : temps.values()) if (Float.isNaN(max) || v > max) max = v;
        return max;
    }

    /** Each part judged, worst first (BAD, then WARN, then OK; stable within a level). */
    public List<Finding> findings(Label label) {
        List<Finding> f = new ArrayList<>();
        if (memTotalMb > 0) {
            long pct = memAvailMb * 100 / memTotalMb;
            String d = memAvailMb + " MB free of " + memTotalMb + " MB";
            if (pct < 8) f.add(new Finding(Level.BAD, "Memory is nearly full", d + ". Apps reload and stutter: press Boost."));
            else if (pct < 15) f.add(new Finding(Level.WARN, "Memory is getting low", d + ". Boost frees some."));
            else f.add(new Finding(Level.OK, "Memory", d));
        }
        if (dataTotalMb > 0) {
            String d = Units.mb(dataFreeMb * 1024) + " free of " + Units.mb(dataTotalMb * 1024);
            if (dataFreeMb < 500) f.add(new Finding(Level.BAD, "Storage is nearly full", d + ". Apps can't update or cache video: uninstall what you don't use."));
            else if (dataFreeMb < 1024) f.add(new Finding(Level.WARN, "Storage is getting full", d + "."));
            else f.add(new Finding(Level.OK, "Storage", d));
        }
        float t = cpuTemp();
        if (!Float.isNaN(t)) {
            String d = String.format(Locale.ROOT, "%.0f °C", t);
            if (t >= 85) f.add(new Finding(Level.BAD, "Running hot", d + ". The stick slows itself down: give it air (an HDMI extender helps)."));
            else if (t >= 75) f.add(new Finding(Level.WARN, "Running warm", d + "."));
            else f.add(new Finding(Level.OK, "Temperature", d));
        }
        if (rssi != 0) {
            StringBuilder d = new StringBuilder(DeviceInfo.signal(rssi)).append(" (").append(rssi).append(" dBm)");
            if (freqMhz > 0) d.append(", ").append(freqMhz >= 4900 ? "5 GHz" : "2.4 GHz");
            if (linkMbps > 0) d.append(", ").append(linkMbps).append(" Mbps link");
            if (rssi < -75) f.add(new Finding(Level.BAD, "Weak Wi-Fi", d + ". Expect buffering: move the router or the stick closer."));
            else if (rssi < -67) f.add(new Finding(Level.WARN, "Wi-Fi could be better", d + "."));
            else f.add(new Finding(Level.OK, "Wi-Fi", d.toString()));
        }
        for (Crash c : crashes) {
            String name = label == null ? c.pkg : label.of(c.pkg);
            String d = crashWords(c) + since();
            f.add(new Finding(c.total() >= 3 ? Level.WARN : Level.OK, name, d, c.pkg));
        }
        if (crashes.isEmpty() && recordSince != null) f.add(new Finding(Level.OK, "No app crashes", "none recorded" + since()));
        if (uptimeSec >= 14L * 86400)
            f.add(new Finding(Level.WARN, "Not restarted for " + (uptimeSec / 86400) + " days",
                "Sleep isn't a restart: Settings → My Fire TV → Restart clears built-up slowness."));
        if ("on".equals(kodi)) f.add(new Finding(Level.OK, "Kodi remote control", "on"));
        else if ("off".equals(kodi)) f.add(new Finding(Level.OK, "Kodi remote control", "not answering (Kodi is closed, or its remote control is off)"));
        List<Finding> out = new ArrayList<>();
        for (Level l : new Level[] { Level.BAD, Level.WARN, Level.OK })
            for (Finding x : f) if (x.level == l) out.add(x);
        return out;
    }

    /** "crashed 3 times, froze once". */
    public static String crashWords(Crash c) {
        StringBuilder sb = new StringBuilder();
        if (c.crashes > 0) sb.append("crashed ").append(times(c.crashes));
        if (c.freezes > 0) sb.append(sb.length() > 0 ? ", " : "").append("froze ").append(times(c.freezes));
        return sb.toString();
    }

    static String times(int n) { return n == 1 ? "once" : n == 2 ? "twice" : n + " times"; }

    private String since() { return recordSince == null ? "" : " since " + recordSince; }

    /** Uptime in words: "3 days 4 h", "5 h 12 min". */
    public static String uptime(long sec) {
        if (sec < 0) return "–";
        long d = sec / 86400, h = sec % 86400 / 3600, m = sec % 3600 / 60;
        if (d > 0) return d + (d == 1 ? " day " : " days ") + h + " h";
        return h + " h " + m + " min";
    }

    /**
     * The shareable report: device facts, the findings, then the caller's own lines (Stickman version, its
     * services and connection time). when: a timestamp string.
     */
    public String reportText(String when, Label label, List<String> extra) {
        StringBuilder sb = new StringBuilder("Stickman health report, ").append(when).append('\n');
        sb.append("Device: ").append(model == null ? "?" : model);
        if (fireOs != null) sb.append(fireOs.startsWith("Fire OS") ? ", " : ", Fire OS ").append(fireOs);
        if (sdk > 0) sb.append(" (Android API ").append(sdk).append(')');
        sb.append('\n');
        sb.append("Up for: ").append(uptime(uptimeSec)).append('\n');
        if (!temps.isEmpty()) {
            sb.append("Temperatures:");
            for (Map.Entry<String, Float> e : temps.entrySet())
                sb.append(' ').append(e.getKey()).append(String.format(Locale.ROOT, " %.0f°C", e.getValue()));
            sb.append('\n');
        }
        sb.append('\n');
        for (Finding x : findings(label))
            sb.append(x.level == Level.OK ? "  ok  " : x.level == Level.WARN ? "  !   " : "  !!  ")
              .append(x.title).append(x.detail == null ? "" : ": " + x.detail).append('\n');
        if (extra != null && !extra.isEmpty()) {
            sb.append('\n');
            for (String e : extra) sb.append(e).append('\n');
        }
        return sb.toString();
    }
}
