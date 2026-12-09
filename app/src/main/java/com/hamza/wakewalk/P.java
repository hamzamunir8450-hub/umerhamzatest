package com.hamza.wakewalk;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Calendar;

/** Shared settings and helpers. */
public class P {
    public static final int STEPS = 500;
    /** Fixed alarm time: 6:00 AM every day. Cannot be changed. */
    public static final int HOUR = 6, MINUTE = 0;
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
        k.set(Calendar.HOUR_OF_DAY, HOUR);
        k.set(Calendar.MINUTE, MINUTE);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis() + 1000) k.add(Calendar.DAY_OF_YEAR, 1);
        return k.getTimeInMillis();
    }

    public static void schedule(Context c) {
        // Always ON: the daily 6:00 AM alarm cannot be turned off.
        setAt(c, nextDaily(c));
    }
}
