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
    public boolean done;

    public static LaunchTime parse(String out) {
        LaunchTime t = new LaunchTime();
        if (out == null) return t;
        for (String raw : out.split("\r?\n")) {
            String line = raw.trim();
            if (line.startsWith("BEFORE")) t.before = best(t.before, line);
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

    static String sec(long ms) { return String.format(Locale.ROOT, "%.1f s", ms / 1000.0); }

    /** The result in words, for the app named name. */
    public String summary(String name) {
        if (!compiled()) {
            String why = compile.isEmpty() ? "it didn't finish" : compile;
            return "Couldn't speed up " + name + ": " + why + ".";
        }
        if (before < 0 || after < 0)
            return name + " is now fully compiled, but its start time couldn't be measured to show the difference.";
        long gain = before - after;
        // two cold starts each side still vary by ~5-10%: only claim what clearly exceeds that
        if (gain * 100 < before * 8)
            return name + " is fully compiled now, but it doesn't start measurably faster (" + sec(before) + " before, "
                + sec(after) + " after). It may already have been well optimised; you can undo this to save storage.";
        return name + " now starts in " + sec(after) + " instead of " + sec(before)
            + " (" + (gain * 100 / before) + "% faster).";
    }
}
