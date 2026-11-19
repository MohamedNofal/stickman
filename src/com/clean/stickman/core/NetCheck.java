package com.clean.stickman.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Why is it buffering?": parses HealthCmds.network output, takes the speed test's result, and turns it into one
 * verdict (which link is the problem) with the measurements in words and what to try. Plain Java, no android.*.
 */
public final class NetCheck {
    /** One ping run's summary. */
    public static final class Ping {
        public int sent, received;
        public float avgMs = -1, maxMs = -1;
        public boolean ran() { return sent > 0; }
        public int lossPct() { return sent == 0 ? 100 : (sent - received) * 100 / sent; }
        public boolean dead() { return ran() && received == 0; }
    }

    public static final class Verdict {
        public final Health.Level level;
        public final String headline;
        public final List<String> measured = new ArrayList<>(), tips = new ArrayList<>();
        Verdict(Health.Level level, String headline) { this.level = level; this.headline = headline; }
    }

    private static final Pattern SENT = Pattern.compile("(\\d+) packets transmitted, (\\d+) (?:packets )?received");
    private static final Pattern RTT = Pattern.compile("= ([0-9.]+)/([0-9.]+)/([0-9.]+)");
    private static final Pattern RSSI = Pattern.compile("RSSI:\\s*(-?\\d+)");
    private static final Pattern LINK = Pattern.compile("Link speed:\\s*(\\d+)\\s*Mbps");
    private static final Pattern FREQ = Pattern.compile("Frequency:\\s*(\\d+)\\s*MHz");
    private static final Pattern RESOLVED = Pattern.compile("^PING \\S+ \\(([0-9a-fA-F.:]+)\\)");

    public String gateway, privateDnsMode, privateDnsHost;
    public int rssi, linkMbps = -1, freqMhz = -1;
    public final Ping router = new Ping(), internet = new Ping();
    /** null = not tested. */
    public Boolean dnsOk;
    /** Download speed from the speed test, Mbit/s; negative = not run or failed. */
    public double downMbps = -1;

    public static NetCheck parse(String out) {
        NetCheck n = new NetCheck();
        if (out == null) return n;
        Ping cur = null;
        boolean dns = false;
        for (String raw : out.split("\r?\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m;
            if (line.startsWith("GW")) { String g = line.substring(2).trim(); n.gateway = g.isEmpty() ? null : g; continue; }
            if (line.equals("PINGGW")) { cur = n.router; dns = false; continue; }
            if (line.equals("PINGNET")) { cur = n.internet; dns = false; continue; }
            if (line.equals("DNS")) { cur = null; dns = true; n.dnsOk = false; continue; }
            if (line.startsWith("PDNS")) {
                String[] f = line.substring(4).trim().split("\\s+");
                if (f.length > 0 && !f[0].isEmpty() && !"null".equals(f[0])) n.privateDnsMode = f[0];
                if (f.length > 1 && !"null".equals(f[1])) n.privateDnsHost = f[1];
                continue;
            }
            if (dns) {
                if (RESOLVED.matcher(line).find()) n.dnsOk = true;
                continue;
            }
            if ((m = RSSI.matcher(line)).find()) {
                n.rssi = Integer.parseInt(m.group(1));
                Matcher x;
                if ((x = LINK.matcher(line)).find()) n.linkMbps = Integer.parseInt(x.group(1));
                if ((x = FREQ.matcher(line)).find()) n.freqMhz = Integer.parseInt(x.group(1));
                continue;
            }
            if (cur == null) continue;
            if ((m = SENT.matcher(line)).find()) {
                cur.sent = Integer.parseInt(m.group(1));
                cur.received = Integer.parseInt(m.group(2));
            } else if ((m = RTT.matcher(line)).find()) {
                cur.avgMs = Float.parseFloat(m.group(2));
                cur.maxMs = Float.parseFloat(m.group(3));
            }
        }
        return n;
    }

    /** Private DNS pointing at a named server (Stickman's DNS setting, or the user's). */
    public boolean customDns() { return "hostname".equals(privateDnsMode) && privateDnsHost != null; }

    static String ms(float v) { return v < 0 ? "?" : String.format(Locale.ROOT, "%.0f ms", v); }

    static String ping(String what, Ping p) {
        if (!p.ran()) return what + ": not tested";
        if (p.dead()) return what + ": no answer";
        return what + ": answers in " + ms(p.avgMs) + (p.lossPct() == 0 ? ", nothing lost" : ", " + p.lossPct() + "% lost");
    }

    /** What streaming this speed is good for. */
    public static String speedWords(double mbps) {
        if (mbps < 5) return "too slow for HD video";
        if (mbps < 15) return "enough for HD, not for 4K";
        if (mbps < 25) return "fine for HD; 4K may buffer";
        return "fast enough for 4K";
    }

    public Verdict verdict() {
        boolean weakWifi = rssi != 0 && rssi < -72;
        boolean routerBad = router.ran() && !router.dead() && (router.lossPct() >= 10 || router.avgMs > 40);
        boolean netBad = internet.ran() && !internet.dead() && (internet.lossPct() >= 20 || internet.avgMs > 150);
        boolean slow = downMbps >= 0 && downMbps < 15;
        Verdict v;
        if (internet.dead() && Boolean.FALSE.equals(dnsOk)) {
            if (gateway == null || router.dead()) {
                v = new Verdict(Health.Level.BAD, "The stick can't reach your router");
                v.tips.add("Check the stick is on the right Wi-Fi (Settings → Network).");
                v.tips.add("Restart the router, then the stick.");
            } else {
                v = new Verdict(Health.Level.BAD, "Your router works, but the internet behind it doesn't");
                v.tips.add("Restart the router; if it stays down, the problem is with your internet provider.");
            }
        } else if (Boolean.FALSE.equals(dnsOk)) {
            v = new Verdict(Health.Level.BAD, "The internet works, but website names don't (DNS)");
            if (customDns()) v.tips.add("Private DNS is set to " + privateDnsHost + ": switch it off in Privacy and test again.");
            else v.tips.add("Restart the router; it usually provides DNS.");
        } else if (weakWifi || routerBad) {
            v = new Verdict(Health.Level.BAD, "Your Wi-Fi is the problem, not your internet");
            v.tips.add("Move the router and the stick closer, or out from behind the TV (an HDMI extender helps).");
            if (freqMhz > 0 && freqMhz < 4900) v.tips.add("You're on 2.4 GHz: use your router's 5 GHz network if it has one.");
            v.tips.add("For the steadiest picture, use Amazon's Ethernet adapter.");
        } else if (netBad) {
            v = new Verdict(Health.Level.BAD, "Your Wi-Fi is fine; the internet connection is unstable");
            v.tips.add("Something else may be using the connection heavily (downloads, video calls).");
            v.tips.add("Restart the router; if it keeps happening, check with your internet provider.");
        } else if (slow) {
            v = new Verdict(Health.Level.WARN, "The connection works but is slow: " + speedWords(downMbps));
            v.tips.add("Pick a lower quality in the app, or pause other downloads.");
            if (freqMhz > 0 && freqMhz < 4900) v.tips.add("You're on 2.4 GHz: 5 GHz is usually much faster.");
        } else {
            v = new Verdict(Health.Level.OK, downMbps >= 0
                ? "Your network looks fine (" + speedWords(downMbps) + ")"
                : "Your network looks fine");
            v.tips.add("If a video still buffers, it's likely the app or the stream's source: try another source.");
            v.tips.add("Press Boost to free memory, and check Crashes for an app that keeps failing.");
            if (downMbps < 0) v.tips.add("Run the speed test to check the connection is fast enough.");
        }
        if (rssi != 0) {
            StringBuilder w = new StringBuilder("Wi-Fi signal: ").append(DeviceInfo.signal(rssi)).append(" (").append(rssi).append(" dBm)");
            if (freqMhz > 0) w.append(", ").append(freqMhz >= 4900 ? "5 GHz" : "2.4 GHz");
            if (linkMbps > 0) w.append(", ").append(linkMbps).append(" Mbps link");
            v.measured.add(w.toString());
        }
        if (gateway != null) v.measured.add(ping("Router", router));
        v.measured.add(ping("Internet", internet));
        if (dnsOk != null) v.measured.add("Website names (DNS): " + (dnsOk ? "working" : "not working")
            + (customDns() ? " (private DNS " + privateDnsHost + ")" : ""));
        if (downMbps >= 0) v.measured.add(String.format(Locale.ROOT, "Download speed: %.0f Mbps", downMbps));
        return v;
    }
}
