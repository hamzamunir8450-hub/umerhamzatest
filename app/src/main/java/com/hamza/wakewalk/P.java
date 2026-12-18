package com.hamza.wakewalk;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Calendar;

/** Shared settings and helpers. */
public class P {
    public static final int STEPS = 700;
    /** Daily alarm time, 8:00 AM unless the user picks another time. */
    public static int hour(Context c) { applyPending(c); return sp(c).getInt("hour", 8); }
    /** A later time waits 24 hours before it starts (so it can't be moved at night to skip the morning). */
    static void applyPending(Context c) {
        SharedPreferences s = sp(c);
        long at = s.getLong("pendAt", 0);
        if (at > 0 && System.currentTimeMillis() >= at)
            s.edit().putInt("hour", s.getInt("pendH", 8)).putInt("minute", s.getInt("pendM", 0)).remove("pendAt").commit();
    }
    public static void setTime(Context c, int h, int m) {
        SharedPreferences s = sp(c);
        if (s.getBoolean("off", false) || !Rules.laterTime(hour(c), minute(c), h, m))
            s.edit().putInt("hour", h).putInt("minute", m).remove("pendAt").commit();
        else s.edit().putInt("pendH", h).putInt("pendM", m).putLong("pendAt", System.currentTimeMillis() + 24 * 3600000L).commit();
        schedule(c);
    }
    public static volatile long callUntil, setupUntil;
    public static boolean dialing() { return System.currentTimeMillis() < callUntil; }
    public static boolean onCall(Context c) {
        int m = c.getSystemService(android.media.AudioManager.class).getMode();
        return m == android.media.AudioManager.MODE_RINGTONE || m == android.media.AudioManager.MODE_IN_CALL
                || m == android.media.AudioManager.MODE_IN_COMMUNICATION;
    }
    public static int exit(Context c) { return Rules.exit(System.currentTimeMillis(), sp(c).getLong("exitAsked", 0)); }
    /** Settings pages that could stop WakeWalk are closed while it is on (not during setup, not after the 24-hour wait). */
    public static boolean guarded(Context c) {
        return !sp(c).getBoolean("off", false) && exit(c) != 2 && System.currentTimeMillis() > setupUntil;
    }
    public static int minute(Context c) { return sp(c).getInt("minute", 0); }
    public static String timeText(Context c) {
        int h = hour(c);
        return (h % 12 == 0 ? 12 : h % 12) + ":" + String.format(java.util.Locale.US, "%02d", minute(c)) + (h < 12 ? " AM" : " PM");
    }
    public static final float HOME_RADIUS_M = 500f;
    /** Safety valve: alarm and all blocking stop by themselves after 60 minutes. */
    public static final long MAX_RING_MS = 60L * 60 * 1000;

    public static volatile boolean onScreen;   // alarm screen visible
    public static volatile boolean scanning;   // barcode screen open

    public static SharedPreferences sp(Context c) {
        // Device-protected storage so the alarm also works right after a restart, before unlock.
        return c.createDeviceProtectedStorageContext().getSharedPreferences("ww", Context.MODE_PRIVATE);
    }

    public static boolean ringing(Context c) {
        SharedPreferences s = sp(c);
        if (!s.getBoolean("ringing", false)) return false;
        if (System.currentTimeMillis() - s.getLong("ringStart", 0) > MAX_RING_MS) {
            s.edit().putBoolean("ringing", false).putBoolean("walking", false).apply();
            return false;
        }
        return true;
    }

    public static void startRinging(Context c) {
        if (!ringing(c)) {
            sp(c).edit().putBoolean("ringing", true).putLong("ringStart", System.currentTimeMillis())
                    .putInt("stepsDone", 0).putBoolean("walking", false).apply();
        }
        c.startForegroundService(new Intent(c, AlarmService.class));
    }

    public static void stopRinging(Context c) {
        sp(c).edit().putBoolean("ringing", false).putBoolean("walking", false).putInt("stepsDone", 0).apply();
        c.stopService(new Intent(c, AlarmService.class));
    }

    static PendingIntent firePi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(AlarmReceiver.FIRE);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent showPi(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        return PendingIntent.getActivity(c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void setAt(Context c, long t) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, showPi(c)), firePi(c));
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, firePi(c));
        }
    }

    public static long nextDaily(Context c) {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, hour(c));
        k.set(Calendar.MINUTE, minute(c));
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis() + 1000) k.add(Calendar.DAY_OF_YEAR, 1);
        return k.getTimeInMillis();
    }

    public static void schedule(Context c) {
        if (sp(c).getBoolean("off", false)) { c.getSystemService(AlarmManager.class).cancel(firePi(c)); return; }
        setAt(c, nextDaily(c));
    }
}
