import com.clean.stickman.core.Health;
import com.clean.stickman.core.LaunchTime;
import com.clean.stickman.core.NetCheck;
import com.clean.stickman.core.cmd.HealthCmds;
import com.clean.stickman.core.cmd.StatusCmds;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** The Health page's parsers and verdicts, on real Fire TV Stick 4K Max (Fire OS 8.1.8.5) output of 2026-11-19. */
public class HealthTest {
    static String fixture(String n) throws Exception {
        return new String(Files.readAllBytes(Paths.get("tests/fixtures/" + n)), StandardCharsets.UTF_8);
    }

    static String titles(List<Health.Finding> f) {
        StringBuilder sb = new StringBuilder();
        for (Health.Finding x : f) sb.append(x.level).append(':').append(x.title).append('|');
        return sb.toString();
    }

    public void testReportParsesRealStick() throws Exception {
        Health h = Health.parse(fixture("health_report_fireos8.txt"));
        T.eq("AFTMA08C15", h.model, "model");
        T.eq("Fire OS 8.1.8.5 (RS8185/3898)", h.fireOs, "fire os");
        T.eq(30, h.sdk, "sdk");
        T.eq(873987L, h.uptimeSec, "uptime");
        T.eq(1669L, h.memTotalMb, "mem total");
        T.eq(270L, h.memAvailMb, "mem free");
        T.eq(5038L, h.dataTotalMb, "storage total");
        T.eq(2289L, h.dataFreeMb, "storage free");
        T.eq(54.21f, h.temps.get("CPU"), "highest CPU reading of the two sections");
        T.eq(Arrays.asList("CPU", "GPU", "SKIN", "BATTERY"), new java.util.ArrayList<>(h.temps.keySet()), "sensors once each");
        T.eq(-52, h.rssi, "rssi from the status line, not the RSSI_POLL log line");
        T.eq(1201, h.linkMbps, "link");
        T.eq(5260, h.freqMhz, "freq");
        T.eq("2026-11-16", h.recordSince, "record since");
        T.eq(1, h.crashes.size(), "one app");
        Health.Crash c = h.crashes.get(0);
        T.eq("com.stremio.one", c.pkg, "pkg");
        T.eq(1, c.crashes, "crash");
        T.eq(1, c.freezes, "anr");
        T.yes(!c.system, "user app");
        T.eq("2026-11-16 22:29:04", c.last, "newest");
        T.eq("crashed once, froze once", Health.crashWords(c), "words");
    }

    public void testFindingsWorstFirstAndNamed() throws Exception {
        Health h = Health.parse(fixture("health_report_fireos8.txt"));
        T.eq("OK:Memory|OK:Storage|OK:Temperature|OK:Wi-Fi|OK:Stremio|",
            titles(h.findings(p -> p.equals("com.stremio.one") ? "Stremio" : p)), "findings");
        String r = h.reportText("2026-11-19 21:00", p -> "Stremio", Arrays.asList("Stickman 1.11.0"));
        T.yes(r.contains("Device: AFTMA08C15, Fire OS 8.1.8.5 (RS8185/3898) (Android API 30)\n"), r);
        T.yes(r.contains("Up for: 10 days 2 h"), r);
        T.yes(r.contains("  ok  Memory: 270 MB free of 1669 MB"), r);
        T.yes(r.contains("Stremio: crashed once, froze once since 2026-11-16"), r);
        T.yes(r.endsWith("Stickman 1.11.0\n"), r);
    }

    public void testBadThresholdsAndSystemCrashes() {
        Health h = Health.parse("MemTotal: 1000000 kB\nMemAvailable: 50000 kB\nDF /dev/x 4000000 3700000 300000 93% /data\n"
            + "Temperature{mValue=88.0, mType=0, mName=CPU, mStatus=0}\n"
            + "x RSSI: -80, Link speed: 39Mbps, Frequency: 2437MHz\nUP 1300000.0 1\n"
            + "2026-11-18 10:00:00 system_app_crash (text, 1 bytes)\nProcess: com.amazon.tv.launcher:ui\n"
            + "2026-11-18 11:00:00 system_app_crash (text, 1 bytes)\nProcess: com.amazon.tv.launcher\n"
            + "2026-11-18 12:00:00 system_app_anr (text, 1 bytes)\nProcess: com.amazon.tv.launcher\n");
        T.eq("BAD:Memory is nearly full|BAD:Storage is nearly full|BAD:Running hot|BAD:Weak Wi-Fi|"
            + "WARN:com.amazon.tv.launcher|WARN:Not restarted for 15 days|", titles(h.findings(null)), "bad");
        T.yes(h.crashes.get(0).system, "system app: no Clear data");
        T.eq(3, h.crashes.get(0).total(), "sub-process counted under its app");
    }

    public void testEmptyOutputIsSafe() {
        Health h = Health.parse("");
        T.eq("", titles(h.findings(null)), "nothing claimed");
        T.yes(h.reportText("now", null, null).startsWith("Stickman health report, now\nDevice: ?"), "report");
    }

    public void testNetworkRealStickIsFine() throws Exception {
        NetCheck n = NetCheck.parse(fixture("health_network_fireos8.txt"));
        T.eq("192.168.0.1", n.gateway, "gw");
        T.eq(5, n.router.received, "router");
        T.eq(4.032f, n.router.avgMs, "router avg");
        T.eq(23.335f, n.internet.avgMs, "net avg");
        T.eq(Boolean.TRUE, n.dnsOk, "dns");
        T.eq(null, n.privateDnsMode, "\"null\" setting = unset");
        NetCheck.Verdict v = n.verdict();
        T.eq(Health.Level.OK, v.level, "ok");
        T.eq("Your network looks fine", v.headline, "headline");
        T.eq(Arrays.asList("Wi-Fi signal: Good (-52 dBm), 5 GHz, 1201 Mbps link", "Router: answers in 4 ms, nothing lost",
            "Internet: answers in 23 ms, nothing lost", "Website names (DNS): working"), v.measured, "measured");
        n.downMbps = 87;
        T.eq("Your network looks fine (fast enough for 4K)", n.verdict().headline, "with speed");
        n.downMbps = 9;
        T.eq("The connection works but is slow: enough for HD, not for 4K", n.verdict().headline, "slow");
    }

    public void testNetworkVerdictsPointAtTheRightLink() {
        String wifi = "x RSSI: -55, Link speed: 400Mbps, Frequency: 5180MHz\n";
        String ok = "5 packets transmitted, 5 received, 0% packet loss, time 800ms\nrtt min/avg/max/mdev = 1/3/5/1 ms\n";
        String dead = "5 packets transmitted, 0 received, 100% packet loss, time 4000ms\n";
        String lossy = "5 packets transmitted, 3 received, 40% packet loss, time 800ms\nrtt min/avg/max/mdev = 1/90/300/1 ms\n";
        String dnsOk = "DNS\nPING www.google.com (1.2.3.4) 56(84) bytes of data.\n";
        String dnsBad = "DNS\nping: unknown host www.google.com\n";
        T.eq("The stick can't reach your router",
            NetCheck.parse("GW 192.168.0.1\n" + wifi + "PINGGW\n" + dead + "PINGNET\n" + dead + dnsBad).verdict().headline, "no router");
        T.eq("The stick can't reach your router", NetCheck.parse("GW\n" + "PINGNET\n" + dead + dnsBad).verdict().headline, "no route");
        T.eq("Your router works, but the internet behind it doesn't",
            NetCheck.parse("GW 192.168.0.1\n" + wifi + "PINGGW\n" + ok + "PINGNET\n" + dead + dnsBad).verdict().headline, "isp");
        NetCheck d = NetCheck.parse("GW 192.168.0.1\n" + wifi + "PINGGW\n" + ok + "PINGNET\n" + ok + dnsBad
            + "PDNS hostname dns.adguard-dns.com\n");
        T.eq("The internet works, but website names don't (DNS)", d.verdict().headline, "dns");
        T.yes(d.verdict().tips.get(0).contains("dns.adguard-dns.com"), "points at the private DNS");
        NetCheck w = NetCheck.parse("GW 192.168.0.1\nx RSSI: -78, Link speed: 26Mbps, Frequency: 2412MHz\nPINGGW\n" + ok
            + "PINGNET\n" + ok + dnsOk);
        T.eq("Your Wi-Fi is the problem, not your internet", w.verdict().headline, "weak wifi");
        T.yes(w.verdict().tips.get(1).contains("2.4 GHz"), "2.4 GHz tip");
        T.eq("Your Wi-Fi is the problem, not your internet",
            NetCheck.parse("GW 192.168.0.1\n" + wifi + "PINGGW\n" + lossy + "PINGNET\n" + lossy + dnsOk).verdict().headline,
            "lossy router = wifi");
        T.eq("Your Wi-Fi is fine; the internet connection is unstable",
            NetCheck.parse("GW 192.168.0.1\n" + wifi + "PINGGW\n" + ok + "PINGNET\n" + lossy + dnsOk).verdict().headline, "isp unstable");
        NetCheck only = new NetCheck();
        only.downMbps = 3;
        T.eq("The connection works but is slow: too slow for HD video", only.verdict().headline, "speed test alone");
    }

    public void testLaunchComponentsPreferTv() {
        Map<String, String> m = LaunchTime.components("com.a/.TvMain\ncom.clean.stickman/.MainActivity\nnoise\n"
            + "com.a/.PhoneMain\norg.xbmc.kodi/org.xbmc.kodi.Splash\n", "com.clean.stickman");
        T.eq("{com.a=com.a/.TvMain, org.xbmc.kodi=org.xbmc.kodi/org.xbmc.kodi.Splash}", m.toString(), "components");
    }

    public void testSpeedUpResultIsHonest() {
        String run = "WAS run-from-apk\nBEFORE TotalTime: 2100\nBEFORE TotalTime: 1900\nCOMPILE Success\n"
            + "AFTER TotalTime: 1300\nAFTER TotalTime: 1250\nDONE\n";
        LaunchTime t = LaunchTime.parse(run);
        T.eq(1900L, t.before, "best before");
        T.eq(1250L, t.after, "best after");
        T.eq("run-from-apk", t.was, "was");
        T.yes(t.done && t.keep(), "kept");
        T.eq("Kodi now starts in 1.3 s instead of 1.9 s (34% faster).", t.summary("Kodi"), "gain");
        // measured on the stick 2026-11-19: a full compile made Stremio start in 4.0 s instead of 1.25 s
        LaunchTime slow = LaunchTime.parse("WAS run-from-apk\nBEFORE TotalTime: 1758\nBEFORE TotalTime: 1248\n"
            + "COMPILE Success\nAFTER TotalTime: 4371\nAFTER TotalTime: 4052\nDONE");
        T.eq(LaunchTime.Outcome.SLOWER, slow.outcome(), "slower");
        T.yes(!slow.keep(), "a slowdown is never kept");
        T.eq("That made Stremio start slower (4.1 s instead of 1.2 s), so Stickman put it back as it was.",
            slow.summary("Stremio"), "slower words");
        LaunchTime same = LaunchTime.parse("BEFORE TotalTime: 1248\nCOMPILE Success\nAFTER TotalTime: 1234\nDONE");
        T.eq(LaunchTime.Outcome.SAME, same.outcome(), "same");
        T.yes(!same.keep() && same.summary("X").contains("Nothing was changed"), "no gain, no change");
        T.eq("Couldn't speed up X: Failure: package not found.",
            LaunchTime.parse("BEFORE\nCOMPILE Failure: package not found\nAFTER\nDONE").summary("X"), "failure");
        LaunchTime un = LaunchTime.parse("COMPILE Success\nAFTER TotalTime: 900");
        T.yes(!un.keep() && un.summary("X").contains("put it back"), "unmeasured is put back");
    }

    public void testRestoreFilterIsAlwaysARealFilter() {
        T.eq("speed-profile", LaunchTime.restoreFilter("run-from-apk"), "never compiled: Android's normal, not slow verify");
        T.eq("verify", LaunchTime.restoreFilter("verify"), "verify stays verify");
        T.eq("speed-profile", LaunchTime.restoreFilter("speed-profile"), "as it was");
        T.eq("quicken", LaunchTime.restoreFilter("quicken"), "quicken");
        T.eq("speed-profile", LaunchTime.restoreFilter(""), "unknown");
        T.eq("speed-profile", LaunchTime.restoreFilter(null), "none");
        T.eq("speed-profile", LaunchTime.restoreFilter("x; reboot"), "anything else never reaches the shell");
    }

    public void testCommandsAreLongWhereTheyMustBe() {
        T.yes(HealthCmds.isLong(HealthCmds.network()), "network");
        T.yes(HealthCmds.isLong(HealthCmds.speedUp("com.a", "com.a/.M", "com.clean.stickman")), "speed up");
        T.yes(HealthCmds.isLong(HealthCmds.restore("com.a", "verify")), "restore");
        T.yes(HealthCmds.speedUp("com.a", "com.a/.M", "x").contains("compile -m speed-profile -f com.a"), "profile-guided, not a full compile");
        T.yes(!HealthCmds.restore("com.a", "verify").contains("--reset"), "Fire OS 8 refuses --reset to the shell");
        T.yes(!HealthCmds.isLong(HealthCmds.report()), "report is quick");
        T.yes(HealthCmds.report().contains(StatusCmds.wifiLine()), "shared wifi line");
        T.yes(HealthCmds.speedUp("com.a", "com.a/.M", "com.x").endsWith("am start -n com.x/com.clean.stickman.MainActivity >/dev/null 2>&1; echo DONE"),
            "comes back to this edition's package");
    }

    public void testSpeedTestMeasuresAndFailsLoudly() throws Exception {
        com.sun.net.httpserver.HttpServer srv = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        final byte[] chunk = new byte[256 * 1024];
        srv.createContext("/", ex -> {
            ex.sendResponseHeaders(200, chunk.length * 8L);
            try (java.io.OutputStream o = ex.getResponseBody()) { for (int k = 0; k < 8; k++) o.write(chunk); }
            catch (java.io.IOException ignored) {}
        });
        srv.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
        srv.start();
        try {
            final int[] calls = {0};
            double mbps = com.clean.stickman.core.SpeedTest.run("http://127.0.0.1:" + srv.getAddress().getPort() + "/",
                2, 1500, 300, (m, pct) -> calls[0]++);
            T.yes(mbps > 1, "measured something: " + mbps);
            T.yes(calls[0] >= 3, "progress reported");
        } finally {
            srv.stop(0);
        }
        boolean threw = false;
        try { com.clean.stickman.core.SpeedTest.run("http://127.0.0.1:1/", 1, 800, 100, null); }
        catch (java.io.IOException e) { threw = true; }
        T.yes(threw, "nothing arrived: an error, not 0 Mbps");
    }
}
