package com.clean.stickman.core;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Speed up an app": the launchable apps' start components, and the before/after result of HealthCmds.speedUp told
 * honestly (best of two cold starts each side; no claim when the difference is within noise). Plain Java.
 */
public final class LaunchTime {
    private static final Pattern COMPONENT =
        Pattern.compile("^\\s*([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/([A-Za-z0-9_.$]+)\\s*$");
    private static final Pattern TOTAL = Pattern.compile("TotalTime:\\s*(\\d+)");

    /**
     * pkg -> "pkg/activity" from query-activities output (StatusCmds.launchable: TV launcher entries first, so a
     * package's TV activity wins over its phone one). Excludes the given packages (Stickman itself).
     */
    public static Map<String, String> components(String out, String... exclude) {
        Map<String, String> m = new LinkedHashMap<>();
        if (out == null) return m;
        outer:
        for (String l : out.split("\n")) {
            Matcher x = COMPONENT.matcher(l);
            if (!x.find()) continue;
            for (String e : exclude) if (x.group(1).equals(e)) continue outer;
            if (!m.containsKey(x.group(1))) m.put(x.group(1), x.group(1) + "/" + x.group(2));
        }
        return m;
    }

    /** Best (lowest) start time of the BEFORE and AFTER lines in ms (-1 = none measured), the compile line, DONE. */
    public long before = -1, after = -1;
    public String compile = "";
    /** How the app was compiled before (dumpsys dexopt status, e.g. "speed-profile", "run-from-apk"); "" = unknown. */
    public String was = "";
    public boolean done;

    /** What the speed-up did; only FASTER is kept, everything else is put back (restoreFilter). */
    public enum Outcome { FASTER, SAME, SLOWER, UNMEASURED, FAILED }

    /** Compiler filters cmd package compile -m accepts (Android 7-11): the only names restore() is ever given. */
    static final java.util.Set<String> FILTERS = new java.util.HashSet<>(java.util.Arrays.asList(
        "assume-verified", "extract", "verify", "quicken", "space-profile", "space", "speed-profile", "speed",
        "everything-profile", "everything"));

    public static LaunchTime parse(String out) {
        LaunchTime t = new LaunchTime();
        if (out == null) return t;
        for (String raw : out.split("\r?\n")) {
            String line = raw.trim();
            if (line.startsWith("WAS")) t.was = line.substring(3).trim();
            else if (line.startsWith("BEFORE")) t.before = best(t.before, line);
            else if (line.startsWith("AFTER")) t.after = best(t.after, line);
            else if (line.startsWith("COMPILE")) t.compile = line.substring(7).trim();
            else if (line.equals("DONE")) t.done = true;
        }
        return t;
    }

    private static long best(long cur, String line) {
        Matcher m = TOTAL.matcher(line);
        if (!m.find()) return cur;
        long v = Long.parseLong(m.group(1));
        return cur < 0 || v < cur ? v : cur;
    }

    public boolean compiled() { return compile.contains("Success"); }

    /** Two cold starts each side still vary by ~5-10%: only a change beyond 8% counts. */
    public Outcome outcome() {
        if (!compiled()) return Outcome.FAILED;
        if (before < 0 || after < 0) return Outcome.UNMEASURED;
        if ((before - after) * 100 >= before * 8) return Outcome.FASTER;
        if ((after - before) * 100 >= before * 8) return Outcome.SLOWER;
        return Outcome.SAME;
    }

    /** Whether the compile stays (only a real gain is kept; anything else is put back). */
    public boolean keep() { return outcome() == Outcome.FASTER; }

    /**
     * The compiler filter that puts the app back: its old status when that is a filter name, else speed-profile
     * (Android's own normal state). An app that was never compiled (run-from-apk) can't be put back exactly without
     * deleting its compiled files, which Fire OS 8 refuses to the shell; "verify" would be the literal match but is
     * far slower (Stremio on a 4K Max, 2026-11-19: run-from-apk 1.25 s, verify 5.2 s, speed-profile 1.24 s).
     */
    public static String restoreFilter(String was) {
        return was != null && FILTERS.contains(was) ? was : "speed-profile";
    }

    static String sec(long ms) { return String.format(Locale.ROOT, "%.1f s", ms / 1000.0); }

    /** The result in words, for the app named name (after the put-back, when there was one). */
    public String summary(String name) {
        switch (outcome()) {
            case FAILED:
                return "Couldn't speed up " + name + ": " + (compile.isEmpty() ? "it didn't finish" : compile) + ".";
            case UNMEASURED:
                return "Couldn't time " + name + "'s start, so there's no proof it helped: Stickman put it back as it was.";
            case FASTER:
                return name + " now starts in " + sec(after) + " instead of " + sec(before)
                    + " (" + ((before - after) * 100 / before) + "% faster).";
            case SLOWER:
                return "That made " + name + " start slower (" + sec(after) + " instead of " + sec(before)
                    + "), so Stickman put it back as it was.";
            default:
                return name + " starts about the same either way (" + sec(before) + " before, " + sec(after)
                    + " after): it's already as quick as compiling can make it. Nothing was changed.";
        }
    }
}
