package com.hamza.wakewalk;

/** Plain rules with no Android code, so they can be unit tested. */
public class Rules {
    static final long HOUR = 3600000L, DAY = 24 * HOUR;

    /** Turning WakeWalk off: 0 = not asked, 1 = waiting 24 hours, 2 = may turn off now (for 2 hours). */
    public static int exit(long now, long asked) {
        if (asked == 0 || now < asked || now >= asked + DAY + 2 * HOUR) return 0;
        return now < asked + DAY ? 1 : 2;
    }

    /** A later alarm time only starts after 24 hours; an earlier one starts at once. */
    public static boolean laterTime(int oldH, int oldM, int newH, int newM) { return newH * 60 + newM > oldH * 60 + oldM; }

    /** For "I'm not at home": the location must be real (not faked) and fresh (under 3 minutes old). */
    public static boolean trustLocation(boolean mock, long fixTime, long now) { return !mock && now - fixTime < 3 * 60000L && fixTime <= now + 60000L; }

    /** Settings pages that could switch WakeWalk off. The text is the page's own words, lower case. */
    public static boolean isEscapePage(String page) {
        if (page.contains("24-hour format") || page.contains("automatic date") || page.contains("set time")) return true;  // the clock
        if (!page.contains("wakewalk")) return false;
        for (String w : new String[]{"force stop", "uninstall", "clear storage", "clear data", "clear all data", "clear cache", "deactivate", "disable",
                "use wakewalk", "wakewalk power-off block shortcut", "stop wakewalk", "turn off wakewalk", "display over other apps", "appear on top",
                "battery", "notifications", "permissions", "alarms & reminders", "alarms and reminders", "full screen"})
            if (page.contains(w)) return true;
        return false;
    }

    /** Apps that must always work while the alarm rings: calls and emergency. */
    public static boolean isPhoneApp(String p, String dialer, boolean dialing) {
        return p.contains("incallui") || p.contains("telecom") || p.contains("emergency") || p.equals("com.android.phone")
                || (dialing && (p.contains("dialer") || p.contains("contacts") || p.equals(dialer)));
    }
}
