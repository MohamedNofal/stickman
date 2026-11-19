package com.clean.stickman.core.cmd;

/**
 * The Health page: the one-tap health report, the network check behind "Why is it buffering?", the crash digest's
 * fixes, and "Speed up an app" (launch time measured before and after compiling it). Parsed by core/Health,
 * core/NetCheck and core/LaunchTime.
 */
public final class HealthCmds {
    private HealthCmds() {}

    /**
     * Marks a command the bridge may wait {@link #LONG_MS} for instead of the usual 20 s (BridgeWorker): the network
     * check pings for several seconds, a launch is timed until the app has drawn, and compiling a big app takes minutes.
     * ":" is the shell's no-op, so the prefix changes nothing on the stick.
     */
    public static final String LONG = ": long; ";
    public static final long LONG_MS = 600_000;
    public static boolean isLong(String cmd) { return cmd != null && cmd.startsWith(LONG); }

    /** The dropbox tags the crash digest reads: app crashes and "isn't responding" freezes, user and system apps. */
    static final String[] CRASH_TAGS = { "data_app_crash", "data_app_anr", "system_app_crash", "system_app_anr" };

    /**
     * The health report's facts, one tagged line each (Health.parse): model, Fire OS, memory, storage, temperatures,
     * Wi-Fi, the crash and freeze entries Android kept (header line + "Process:" line each; DBFIRST = the oldest entry
     * of any kind, i.e. how far back the record goes).
     * Temperatures exist only on Fire OS 8 (guarded, like StatusCmds.cpuTemp).
     */
    public static final Cmd REPORT = Cmd.def("health.report", "Health", 22,
        "getprop cat grep df tail dumpsys:wifi dumpsys:dropbox");
    public static String report() {
        StringBuilder sb = new StringBuilder();
        sb.append("echo MODEL $(getprop ro.product.model); echo MAKER $(getprop ro.product.manufacturer); ")
          .append("echo OS $(getprop ro.build.version.name); echo SDK $(getprop ro.build.version.sdk); ")
          .append("echo UP $(cat /proc/uptime); grep -E 'MemTotal|MemAvailable' /proc/meminfo; ")
          .append("echo DF $(df -k /data | tail -1); ")
          .append("dumpsys thermalservice 2>/dev/null | grep 'Temperature{' | head -16; ")
          .append(StatusCmds.wifiLine()).append("; ")
          .append("echo DBFIRST $(dumpsys dropbox 2>/dev/null | grep -m1 -E '^[0-9]{4}-[0-9]{2}-[0-9]{2} '); ")
          .append("for t in");
        for (String t : CRASH_TAGS) sb.append(' ').append(t);
        sb.append("; do dumpsys dropbox --print $t 2>/dev/null")
          .append(" | grep -E '^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9:]+ [a-z_]+ \\(|^Process: '; done");
        return sb.toString();
    }

    /**
     * "Why is it buffering?": the router (gateway of the route to 1.1.1.1), the internet (1.1.1.1) and DNS
     * (www.google.com) each pinged, plus the Wi-Fi line and the private DNS setting (Android 9+, guarded).
     * Sections are tagged for NetCheck.parse; ping's summary lines carry loss and round-trip times.
     */
    public static final Cmd NETWORK = Cmd.def("health.network", "Health", 22, "ip grep cut ping tail head dumpsys:wifi settings");
    public static String network() {
        return LONG + "GW=$(ip route get 1.1.1.1 2>/dev/null | grep -o 'via [0-9.]*' | cut -d' ' -f2); echo GW $GW; "
            + StatusCmds.wifiLine() + "; "
            + "if [ -n \"$GW\" ]; then echo PINGGW; ping -c 5 -i 0.2 -W 2 $GW 2>&1 | tail -2; fi; "
            + "echo PINGNET; ping -c 5 -i 0.2 -W 2 1.1.1.1 2>&1 | tail -2; "
            + "echo DNS; ping -c 1 -W 2 www.google.com 2>&1 | head -1; "
            + "echo PDNS $(settings get global private_dns_mode 2>/dev/null) $(settings get global private_dns_specifier 2>/dev/null)";
    }

    /**
     * "Speed up an app", as one script so it can't stop half-way: records how the app is compiled now (WAS, from
     * dumpsys package dexopt; empty where that dump is missing), two timed cold starts (-S stops the app first, -W
     * waits until its first frame: "TotalTime: N" ms), a profile-guided compile (speed-profile: the code the app
     * really uses, as Android itself does when the TV is idle), two more timed cold starts, then the app is closed
     * and Stickman brought back. The app keeps the compile only when it starts measurably faster; otherwise it
     * restores WAS (LaunchTime.restoreFilter, {@link #restore}).
     *
     * Not "-m speed": measured on a Fire TV Stick 4K Max (2026-11-19), compiling all of Stremio made it start in
     * 4.0 s instead of 1.25 s (a far bigger file to load on a 1.7 GB stick), while speed-profile kept 1.24 s.
     * Tagged lines for LaunchTime.parse: WAS / BEFORE / COMPILE / AFTER / DONE. component: "pkg/activity" from
     * query-activities; self: this edition's package.
     */
    public static final Cmd SPEED_UP = Cmd.def("health.speed_up", "Health", 25,
        "dumpsys:package am:start am:force-stop cmd:package grep cut tail sleep timeout echo");
    public static String speedUp(String pkg, String component, String self) {
        String launch = "am start -W -S -n " + component + " 2>&1 | grep -m1 TotalTime";
        return LONG + "echo WAS $(dumpsys package dexopt 2>/dev/null | grep -A3 '^  \\[" + pkg + "\\]'"
            + " | grep -m1 -o 'status=[a-z-]*' | cut -d= -f2); "
            + "for i in 1 2; do echo BEFORE $(" + launch + "); sleep 2; done; "
            + "echo COMPILE $(timeout 400 cmd package compile -m speed-profile -f " + pkg + " 2>&1 | tail -1); "
            + "for i in 1 2; do echo AFTER $(" + launch + "); sleep 2; done; "
            + "am force-stop " + pkg + "; am start -n " + self + "/com.clean.stickman.MainActivity >/dev/null 2>&1; echo DONE";
    }

    /**
     * Puts an app back to how it was compiled (filter: LaunchTime.restoreFilter, a known compiler-filter name only).
     * Used when a speed-up didn't help, and by Undo. Not "compile --reset": Fire OS 8 refuses that to the shell
     * ("Only the system can clear all profile data"). Prints "Success".
     */
    public static final Cmd RESTORE = Cmd.def("health.restore", "Health", 25, "cmd:package timeout tail");
    public static String restore(String pkg, String filter) {
        return LONG + "timeout 400 cmd package compile -m " + filter + " -f " + pkg + " 2>&1 | tail -1";
    }

    /** Crash digest: stops a misbehaving app. */
    public static final Cmd FORCE_STOP = Cmd.def("health.force_stop", "Health", 22, "am:force-stop echo");
    public static String forceStop(String pkg) { return "am force-stop " + pkg + " && echo STOPPED " + pkg; }

    /** Crash digest: deletes an app's data and cache (sign-ins and settings too; the UI asks first). Prints "Success". */
    public static final Cmd CLEAR_DATA = Cmd.def("health.clear_data", "Health", 22, "pm:clear");
    public static String clearData(String pkg) { return "pm clear " + pkg + " 2>&1"; }

    /** The report's text file, readable with any file manager or by the Fire TV's "Send files" apps. */
    public static final String REPORT_FILE = "/sdcard/Download/stickman-health.txt";
    public static final Cmd SAVE_REPORT = Cmd.def("health.save_report", "Health", 22, "mkdir echo base64");
    /** b64: the report, base64 (B64.encode). Prints SAVED when written. */
    public static String saveReport(String b64) {
        return "mkdir -p /sdcard/Download && echo " + b64 + " | base64 -d > " + REPORT_FILE + " && echo SAVED";
    }
}
