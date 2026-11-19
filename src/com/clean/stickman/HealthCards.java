package com.clean.stickman;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.clean.stickman.core.B64;
import com.clean.stickman.core.Health;
import com.clean.stickman.core.LaunchTime;
import com.clean.stickman.core.NetCheck;
import com.clean.stickman.core.SpeedTest;
import com.clean.stickman.core.Trouble;
import com.clean.stickman.core.cmd.HealthCmds;
import com.clean.stickman.core.cmd.StatusCmds;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * "Is my stick OK?": a one-tap health report (savable as text), "Why is it buffering?" (network check + speed test
 * turned into one verdict), the apps that keep crashing with a fix for each, and "Speed up an app" with its start time
 * measured before and after. Shown on the Status page (StatusPage forwards onTick / onResult). Parsing and judging live
 * in core (Health, NetCheck, LaunchTime, SpeedTest).
 */
final class HealthCards {
    static final int GOOD = 0xFF8FD18F, BAD = 0xFFFF6B5B;
    static final String SPED_UP = "health.spedUp";

    MainActivity a;
    TextView reportInfo, netInfo, verdict, measured, tips, crashInfo, speedInfo;
    LinearLayout findings, crashRows;
    Button runCheck, showReport, checkNet, speedTest, chooseApp, undoSpeed;
    Health health;
    NetCheck net;
    String reportCmd, netCmd, launchableCmd, speedUpCmd, saveCmd;
    String speedPkg;
    /** Fix commands this page sent and still waits for (force stop, reset app, undo speed-up), each -> its package. */
    final Map<String, String> stops = new java.util.HashMap<>(), resets = new java.util.HashMap<>(), undos = new java.util.HashMap<>(),
        putBacks = new java.util.HashMap<>();
    long reportStartedAt, reportMs = -1;
    boolean testing;
    final Health.Label label = pkg -> ButtonEditor.appLabel(a, pkg);

    /** The cards, in a column to add to the Status page. */
    LinearLayout build(MainActivity act) {
        a = act;
        LinearLayout l = Theme.column(a);

        // ---- health check ----
        LinearLayout hc = Theme.card(a);
        hc.addView(Theme.heading(a, "Health check"));
        LinearLayout r1 = Theme.row(a);
        runCheck = Theme.button(a, "Run health check");
        runCheck.setOnClickListener(v -> runReport());
        showReport = Theme.button(a, "Show / save report");
        showReport.setOnClickListener(v -> showReport());
        showReport.setEnabled(false);
        r1.addView(runCheck);
        r1.addView(showReport);
        hc.addView(r1);
        reportInfo = Theme.text(a, "Memory, storage, temperature, Wi-Fi and crashes, each checked and explained.", 14, Theme.MUTED);
        hc.addView(reportInfo);
        findings = Theme.column(a);
        findings.setPadding(0, Theme.dp(a, 6), 0, 0);
        hc.addView(findings);
        l.addView(hc);

        // ---- network ----
        LinearLayout nc = Theme.card(a);
        nc.addView(Theme.heading(a, "Why is it buffering?"));
        LinearLayout r2 = Theme.row(a);
        checkNet = Theme.button(a, "Check network");
        checkNet.setOnClickListener(v -> runNetwork());
        speedTest = Theme.button(a, "Speed test");
        speedTest.setOnClickListener(v -> runSpeedTest());
        r2.addView(checkNet);
        r2.addView(speedTest);
        nc.addView(r2);
        netInfo = Theme.text(a, "Tests the Wi-Fi, your router, the internet and DNS separately, so you know which one to fix. "
            + "The speed test downloads from Cloudflare's speed-test server for 10 seconds.", 14, Theme.MUTED);
        nc.addView(netInfo);
        verdict = Theme.autoHide(Theme.text(a, "", 18, Theme.TEXT));
        verdict.setPadding(0, Theme.dp(a, 8), 0, Theme.dp(a, 4));
        nc.addView(verdict);
        measured = Theme.autoHide(Theme.text(a, "", 14, Theme.MUTED));
        nc.addView(measured);
        tips = Theme.autoHide(Theme.text(a, "", 15, Theme.TEXT));
        tips.setPadding(0, Theme.dp(a, 6), 0, 0);
        nc.addView(tips);
        l.addView(nc);

        // ---- crashes ----
        LinearLayout cc = Theme.card(a);
        cc.addView(Theme.heading(a, "Crashes"));
        crashInfo = Theme.text(a, "Run the health check to see which apps have crashed or frozen recently.", 14, Theme.MUTED);
        cc.addView(crashInfo);
        crashRows = Theme.column(a);
        cc.addView(crashRows);
        l.addView(cc);

        // ---- speed up an app ----
        LinearLayout sc = Theme.card(a);
        sc.addView(Theme.heading(a, "Speed up an app"));
        sc.addView(Theme.text(a, "Compiles the code an app really uses, as Android does when the TV is idle, and times its start before "
            + "and after. The change stays only if the app really starts faster; otherwise Stickman puts it back.",
            14, Theme.MUTED));
        LinearLayout r3 = Theme.row(a);
        chooseApp = Theme.button(a, "Choose an app…");
        chooseApp.setOnClickListener(v -> loadApps());
        undoSpeed = Theme.button(a, "Undo speed-ups");
        undoSpeed.setOnClickListener(v -> undoSpeedUps());
        r3.addView(chooseApp);
        r3.addView(undoSpeed);
        sc.addView(r3);
        speedInfo = Theme.autoHide(Theme.text(a, "", 15, Theme.TEXT));
        sc.addView(speedInfo);
        String na = HealthCmds.SPEED_UP.unavailableLabel(Build.VERSION.SDK_INT);
        if (na != null) { chooseApp.setEnabled(false); undoSpeed.setEnabled(false); speedInfo.setText(na + "."); }
        l.addView(sc);
        return l;
    }

    /** When the bridge couldn't connect at all, no per-command result comes: release what this page waits for. */
    long sentAt;

    void onTick() {
        if (a == null || Bridge.busy || !Bridge.lastResult.startsWith("FAIL") || Bridge.lastResultAt < sentAt) return;
        if (reportCmd == null && netCmd == null && launchableCmd == null && speedUpCmd == null && saveCmd == null
                && stops.isEmpty() && resets.isEmpty() && undos.isEmpty()) return;
        String why = "Couldn't reach the stick: " + Trouble.shortText(Bridge.lastResult);
        if (reportCmd != null) { reportInfo.setText(why); reportInfo.setTextColor(BAD); }
        if (netCmd != null) netInfo.setText(why);
        if (launchableCmd != null || speedUpCmd != null || !undos.isEmpty()) speedInfo.setText(why);
        if (!stops.isEmpty() || !resets.isEmpty()) crashInfo.setText(why);
        reportCmd = netCmd = launchableCmd = speedUpCmd = saveCmd = null;
        stops.clear(); resets.clear(); undos.clear();
    }

    /** Queues one command for this page (remembering when, for onTick). */
    void go(Runnable onGo, String cmd) {
        a.run(() -> { sentAt = System.currentTimeMillis(); if (onGo != null) onGo.run(); }, cmd);
    }

    // ---- health check ----

    void runReport() {
        reportCmd = HealthCmds.report();
        go(() -> { reportInfo.setText("Checking…"); reportStartedAt = System.currentTimeMillis(); }, reportCmd);
    }

    void renderReport() {
        findings.removeAllViews();
        List<Health.Finding> fs = health.findings(label);
        int bad = 0, warn = 0;
        for (Health.Finding f : fs) {
            if (f.level == Health.Level.BAD) bad++;
            else if (f.level == Health.Level.WARN) warn++;
            // crash entries get their own card
            if (f.pkg != null) continue;
            String mark = f.level == Health.Level.OK ? "✓  " : f.level == Health.Level.WARN ? "!  " : "✗  ";
            TextView t = Theme.text(a, mark + f.title + (f.detail == null ? "" : " — " + f.detail), 15,
                f.level == Health.Level.OK ? Theme.TEXT : f.level == Health.Level.WARN ? Theme.ACCENT : BAD);
            t.setPadding(0, Theme.dp(a, 3), 0, Theme.dp(a, 3));
            findings.addView(t);
        }
        reportInfo.setText((bad > 0 ? bad + " problem" + (bad == 1 ? "" : "s") + " found"
            : warn > 0 ? "Mostly fine, " + warn + " thing" + (warn == 1 ? "" : "s") + " worth a look" : "All good")
            + ". Checked " + time(new Date()) + ".");
        reportInfo.setTextColor(bad > 0 ? BAD : warn > 0 ? Theme.ACCENT : GOOD);
        showReport.setEnabled(true);
        renderCrashes();
    }

    String reportText() {
        List<String> extra = new ArrayList<>();
        String v = "?";
        try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        extra.add("Stickman " + v + (Store.enabled(a) ? "" : " (turned off)"));
        String le = Store.lastEnsure(a);
        if (!le.isEmpty()) {
            extra.add(StatusPage.line("Button remapping", Store.pid(le, "REMAPD")));
            extra.add(StatusPage.line("Background automation", Store.pid(le, "STICKD")));
            String remote = com.clean.stickman.core.RemoteState.describe(le);
            if (remote != null) extra.add(remote);
        }
        if (reportMs >= 0) extra.add(String.format(Locale.ROOT, "Stickman's connection to the stick: answered in %.1f s", reportMs / 1000.0));
        if (net != null) {
            NetCheck.Verdict nv = net.verdict();
            extra.add("Network: " + nv.headline);
            for (String m : nv.measured) extra.add("  " + m);
        }
        return health.reportText(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date()), label, extra);
    }

    void showReport() {
        if (health == null) return;
        final String text = reportText();
        TextView t = Theme.text(a, text, 14, Theme.TEXT);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        ScrollView s = Theme.scroll(a, t);
        s.setFocusable(true);   // the D-pad scrolls a long report
        ThemedDialog d = new ThemedDialog(a).wide().title("Health report").view(s)
            .button("Save to Downloads", () -> {
                saveCmd = HealthCmds.saveReport(B64.encode(text));
                go(() -> reportInfo.setText("Saving…"), saveCmd);
            });
        final Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Stickman health report").putExtra(Intent.EXTRA_TEXT, text);
        if (share.resolveActivity(a.getPackageManager()) != null)
            d.button("Share…", () -> {
                try { a.startActivity(Intent.createChooser(share, "Share the report")); } catch (Exception ignored) {}
            });
        d.cancel("Close").show();
    }

    // ---- crashes ----

    void renderCrashes() {
        crashRows.removeAllViews();
        if (health.crashes.isEmpty()) {
            crashInfo.setText(health.recordSince == null ? "Android keeps no crash record on this stick."
                : "No app has crashed or frozen since " + health.recordSince + ".");
            return;
        }
        crashInfo.setText("Since " + (health.recordSince == null ? "the record began" : health.recordSince)
            + ". Choose an app to stop it, clear its cache or reset it.");
        for (final Health.Crash c : health.crashes) {
            String last = c.last.length() >= 16 ? c.last.substring(5, 16) : c.last;
            Button b = Theme.button(a, label.of(c.pkg) + ":  " + Health.crashWords(c) + "   (last " + last + ")");
            b.setTextColor(c.total() >= 3 ? Theme.ACCENT : Theme.TEXT);
            b.setOnClickListener(v -> crashActions(c));
            crashRows.addView(b);
        }
    }

    void crashActions(final Health.Crash c) {
        final String name = label.of(c.pkg);
        ThemedDialog d = new ThemedDialog(a).title(name)
            .message(name + " " + Health.crashWords(c) + ". Try these in order: stop it, clear its cache (on the app's "
                + "page), and only if it still fails, reset it." + (c.system ? "\n\nThis is part of Fire OS, so Stickman "
                + "won't reset it." : ""))
            .button("Force stop", () -> send(stops, HealthCmds.forceStop(c.pkg), c.pkg, crashInfo, "Stopping " + name + "…"))
            .button("App page (Clear cache)", () -> openAppInfo(c.pkg));
        if (!c.system)
            d.button("Reset app", () -> ThemedDialog.confirm(a, "Reset " + name + "?",
                "This deletes all of " + name + "'s data: you'll be signed out and its settings go back to new. "
                    + "Can't be undone.", "Reset", () -> send(resets, HealthCmds.clearData(c.pkg), c.pkg, crashInfo, "Resetting " + name + "…")));
        d.cancel("Cancel").show();
    }

    void openAppInfo(String pkg) {
        try {
            a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            ThemedDialog.message(a, "Couldn't open it", "Open Settings → Applications → Manage installed applications → "
                + label.of(pkg) + " → Clear cache.");
        }
    }

    // ---- network ----

    void runNetwork() {
        if (netCmd != null) return;   // one at a time; buttons stay enabled so the D-pad focus never jumps away
        final String c = HealthCmds.network();
        go(() -> { netCmd = c; netInfo.setText("Checking Wi-Fi, router, internet and DNS… (a few seconds)"); }, c);
    }

    void runSpeedTest() {
        if (testing) return;
        testing = true;
        speedTest.setText("Testing…");
        netInfo.setText("Speed test: starting…");
        new Thread(() -> {
            String err = null;
            double mbps = -1;
            try {
                mbps = SpeedTest.run(SpeedTest.URL, SpeedTest.STREAMS, SpeedTest.DURATION_MS, SpeedTest.WARMUP_MS,
                    (m, pct) -> a.runOnUiThread(() -> netInfo.setText(String.format(Locale.ROOT,
                        "Speed test: %.0f Mbps so far (%d%%)", m, pct))));
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final double fm = mbps;
            final String fe = err;
            a.runOnUiThread(() -> {
                testing = false;
                speedTest.setText("Speed test");
                if (fe != null) { netInfo.setText("Speed test failed: " + fe + ". Is the stick online? Check network tells you."); return; }
                if (net == null) net = new NetCheck();
                net.downMbps = fm;
                netInfo.setText(String.format(Locale.ROOT, "Download speed: %.0f Mbps, %s. Tested %s.", fm,
                    NetCheck.speedWords(fm), time(new Date())));
                renderVerdict();
            });
        }, "speedtest").start();
    }

    void renderVerdict() {
        NetCheck.Verdict v = net.verdict();
        verdict.setText(v.headline);
        verdict.setTextColor(v.level == Health.Level.OK ? GOOD : v.level == Health.Level.WARN ? Theme.ACCENT : BAD);
        measured.setText(join(v.measured, "\n"));
        List<String> t = new ArrayList<>();
        for (String x : v.tips) t.add("•  " + x);
        tips.setText(join(t, "\n"));
    }

    // ---- speed up an app ----

    /** Sped-up apps: package -> the compiler filter that puts it back (stored as "pkg=filter"; a bare pkg = speed-profile). */
    Map<String, String> spedUp() {
        Map<String, String> m = new java.util.TreeMap<>();
        for (String e : Store.prefs(a).getStringSet(SPED_UP, Collections.<String>emptySet())) {
            int eq = e.indexOf('=');
            m.put(eq < 0 ? e : e.substring(0, eq), LaunchTime.restoreFilter(eq < 0 ? null : e.substring(eq + 1)));
        }
        return m;
    }

    void saveSpedUp(Map<String, String> m) {
        Set<String> s = new HashSet<>();
        for (Map.Entry<String, String> e : m.entrySet()) s.add(e.getKey() + "=" + e.getValue());
        Store.prefs(a).edit().putStringSet(SPED_UP, s).apply();
    }

    void loadApps() {
        if (speedUpCmd != null) { speedInfo.setText("Still working on the last one: Stickman comes back when it's done."); return; }
        launchableCmd = StatusCmds.launchable();
        go(() -> speedInfo.setText("Reading your apps…"), launchableCmd);
    }

    void pickApp(String out) {
        final Map<String, String> comps = LaunchTime.components(out, a.getPackageName(), "com.amazon.tv.launcher",
            "com.amazon.firebat", "com.amazon.tv.settings.v2");
        if (comps.isEmpty()) { speedInfo.setText("Couldn't read the app list. Try again."); return; }
        final List<String> pkgs = new ArrayList<>(comps.keySet());
        Collections.sort(pkgs, (x, y) -> label.of(x).compareToIgnoreCase(label.of(y)));
        String[] names = new String[pkgs.size()];
        Map<String, String> done = spedUp();
        for (int i = 0; i < names.length; i++) names[i] = label.of(pkgs.get(i)) + (done.containsKey(pkgs.get(i)) ? "  (sped up)" : "");
        speedInfo.setText("");
        ThemedDialog.list(a, "Speed up which app?", names, i -> {
            final String pkg = pkgs.get(i), name = label.of(pkg);
            ThemedDialog.confirm(a, "Speed up " + name + "?",
                "Stickman will open " + name + " twice to time it, compile it, then open it twice more to time it again. "
                    + "It keeps the change only if " + name + " really starts faster; otherwise it puts it back.\n\n"
                    + "It takes 1 to 5 minutes; the TV switches to " + name + " a few times and Stickman comes back when it's done. "
                    + "If " + name + " is open now, it will be closed. Don't press anything until Stickman is back.",
                "Start", () -> {
                    speedPkg = pkg;
                    speedUpCmd = HealthCmds.speedUp(pkg, comps.get(pkg), a.getPackageName());
                    go(() -> speedInfo.setText("Speeding up " + name + "… measuring, compiling, measuring again."), speedUpCmd);
                });
        });
    }

    void undoSpeedUps() {
        final Map<String, String> s = spedUp();
        if (s.isEmpty()) { speedInfo.setText("Nothing to undo: no app has been sped up."); return; }
        List<String> names = new ArrayList<>();
        for (String p : s.keySet()) names.add(label.of(p));
        Collections.sort(names);
        ThemedDialog.confirm(a, "Undo speed-ups?", "Puts " + join(names, ", ") + " back the way "
            + (s.size() == 1 ? "it was" : "they were") + " before Stickman sped " + (s.size() == 1 ? "it" : "them") + " up.",
            "Undo", () -> {
                for (Map.Entry<String, String> e : s.entrySet())
                    send(undos, HealthCmds.restore(e.getKey(), e.getValue()), e.getKey(), speedInfo, "Undoing…");
            });
    }

    /** Sends a fix command and remembers which app it was for. */
    void send(final Map<String, String> pending, final String cmd, final String pkg, final TextView info, final String working) {
        go(() -> { pending.put(cmd, pkg); info.setText(working); }, cmd);
    }

    // ---- results ----

    void onResult(String cmd, String output, boolean ok) {
        if (a == null || cmd == null) return;
        String fail = ok ? null : "Couldn't reach the stick: " + Trouble.shortText(output);
        if (cmd.equals(reportCmd)) {
            reportMs = System.currentTimeMillis() - reportStartedAt;
            if (fail != null) { reportInfo.setText(fail); reportInfo.setTextColor(BAD); return; }
            health = Health.parse(output);
            renderReport();
        } else if (cmd.equals(netCmd)) {
            netCmd = null;
            if (fail != null) { netInfo.setText(fail); return; }
            double down = net == null ? -1 : net.downMbps;
            net = NetCheck.parse(output);
            net.downMbps = down;
            netInfo.setText("Checked " + time(new Date()) + (down < 0 ? ". Run the speed test too, to check the speed." : "."));
            renderVerdict();
        } else if (cmd.equals(launchableCmd)) {
            launchableCmd = null;
            if (fail != null) { speedInfo.setText(fail); return; }
            pickApp(output);
        } else if (cmd.equals(speedUpCmd)) {
            speedUpCmd = null;
            if (fail != null) { speedInfo.setText(fail); return; }
            LaunchTime t = LaunchTime.parse(output);
            String name = label.of(speedPkg);
            String back = LaunchTime.restoreFilter(t.was);
            if (t.keep()) {
                Map<String, String> m = spedUp();
                if (!m.containsKey(speedPkg)) m.put(speedPkg, back);   // a second speed-up keeps the first original
                saveSpedUp(m);
            } else if (t.compiled()) {
                // no real gain (or slower): don't leave the change behind
                send(putBacks, HealthCmds.restore(speedPkg, back), speedPkg, speedInfo, t.summary(name));
            }
            speedInfo.setText(t.summary(name));
            ThemedDialog.message(a, t.keep() ? name + " sped up" : "Speed up " + name, t.summary(name));
        } else if (putBacks.containsKey(cmd)) {
            String pkg = putBacks.remove(cmd);
            if (!(ok && output.contains("Success")))
                speedInfo.setText("Couldn't put " + label.of(pkg) + " back: " + (fail != null ? fail : output)
                    + ". Settings → Applications → " + label.of(pkg) + " → Clear cache also undoes it.");
        } else if (cmd.equals(saveCmd)) {
            saveCmd = null;
            boolean saved = ok && output.contains("SAVED");
            reportInfo.setText(saved ? "Report saved to Download/stickman-health.txt." : "Couldn't save the report"
                + (fail != null ? ": " + fail : "."));
        } else if (undos.containsKey(cmd)) {
            String pkg = undos.remove(cmd);
            if (ok && output.contains("Success")) {
                Map<String, String> m = spedUp();
                m.remove(pkg);
                saveSpedUp(m);
                speedInfo.setText(label.of(pkg) + " is back to normal.");
            } else {
                speedInfo.setText("Couldn't undo " + label.of(pkg) + ": " + (fail != null ? fail : output));
            }
        } else if (stops.containsKey(cmd)) {
            String pkg = stops.remove(cmd);
            crashInfo.setText(ok ? label.of(pkg) + " stopped. Open it again to see if it behaves." : fail);
        } else if (resets.containsKey(cmd)) {
            String pkg = resets.remove(cmd);
            crashInfo.setText(ok && output.contains("Success") ? label.of(pkg) + " was reset: it starts fresh next time."
                : "Couldn't reset " + label.of(pkg) + ": " + (fail != null ? fail : output));
        }
    }

    static String time(Date d) { return new SimpleDateFormat("HH:mm", Locale.ROOT).format(d); }

    static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) { if (sb.length() > 0) sb.append(sep); sb.append(s); }
        return sb.toString();
    }
}
