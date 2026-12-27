package com.hamza.hourcheck;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;

/**
 * Plays the mild chime and keeps the question screen in front until it is answered.
 * Battery: it rings for 2 minutes, then lets the phone sleep. After that there is only a short reminder every
 * 10 minutes, and the questions come up the moment the screen is turned on.
 */
public class RingService extends Service {
    static final long LOUD = 120000, REMINDER = 13000, LIGHT = 30000;
    final Handler h = new Handler(Looper.getMainLooper());
    Chime chime; PowerManager pm; PowerManager.WakeLock wl;
    long firedAt, loudUntil, lastChime; boolean quiet, lightUp, resting;
    static volatile boolean alive;

    /** The phone was picked up. */
    final BroadcastReceiver screen = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { again(0); } };

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate(); alive = true;
        NotificationChannel ch = new NotificationChannel("check", "Check-in", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null); ch.enableVibration(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("quiet", "Check-in is open", NotificationManager.IMPORTANCE_LOW));
        pm = getSystemService(PowerManager.class);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hourcheck:ring");
        wl.setReferenceCounted(false);
        registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        boolean reminder = i == null || AlarmReceiver.REMIND.equals(i.getAction());   // null: Android restarted us, so stay calm
        firedAt = SystemClock.elapsedRealtime(); lastChime = 0;
        loudUntil = firedAt + (reminder ? REMINDER : LOUD);
        lightUp = !reminder; resting = false;
        quiet = reminder || P.onScreen;   // the questions are already open: no pop-up on top of them
        wl.acquire(loudUntil - firedAt + 5000);
        Notification n = note(quiet);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        again(0);
        return START_STICKY;
    }
    /** Loud version opens the question screen; the quiet one replaces it so nothing covers the questions. */
    Notification note(boolean calm) {
        PendingIntent pi = PendingIntent.getActivity(this, 3, open(), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean day = P.reviewTime(this);
        Notification.Builder b = new Notification.Builder(this, calm ? "quiet" : "check").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(day ? "Your day review" : "Time to check in")
                .setContentText(day ? "Describe your whole day and add your final comments." : "6 short questions about your last 2 hours.")
                .setContentIntent(pi).setOngoing(true);
        if (!calm) b.setCategory(Notification.CATEGORY_ALARM).setFullScreenIntent(pi, true);
        return b.build();
    }
    Intent open() { return new Intent(this, CheckActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); }

    static boolean dialing() { return System.currentTimeMillis() < P.callUntil; }
    /** A muted alarm volume is lifted to a low 30%, so it stays mild but can be heard. */
    void audible() {
        try {
            AudioManager a = getSystemService(AudioManager.class);
            int low = Math.max(1, Math.round(a.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.3f));
            if (a.getStreamVolume(AudioManager.STREAM_ALARM) < low) a.setStreamVolume(AudioManager.STREAM_ALARM, low, 0);
        } catch (Exception e) { }
    }
    static boolean onCall(Context c) {
        int m = c.getSystemService(AudioManager.class).getMode();
        return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION
                || dialing();
    }

    void again(long ms) { h.removeCallbacks(tick); h.postDelayed(tick, ms); }
    void sound() {
        lastChime = SystemClock.elapsedRealtime();
        audible();
        if (chime == null) try { chime = new Chime(); } catch (Exception e) { }
        if (chime != null) chime.play();
        try { getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(150, 80),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); } catch (Exception e) { }
    }
    /** The loud part is over: give everything back and let the phone sleep. */
    void rest() {
        resting = true;
        if (chime != null) { chime.free(); chime = null; }
        P.remindLater(this);
        if (wl.isHeld()) wl.release();
    }

    final Runnable tick = new Runnable() { public void run() {
        if (!P.ringing(RingService.this)) { stopSelf(); return; }
        long now = SystemClock.elapsedRealtime();
        boolean loud = now < loudUntil, awake = pm.isInteractive(), call = onCall(RingService.this);
        if (P.onScreen && !quiet) { quiet = true; getSystemService(NotificationManager.class).notify(1, note(true)); }
        if (call) { if (chime != null) chime.quiet(); }   // calls come first
        else {
            boolean writing = P.listening || System.currentTimeMillis() - P.typedAt < 15000;
            boolean due = loud && (lastChime == 0 || now - lastChime >= 6000);
            if (due && !writing) sound();
            // Only the first half minute may turn the screen on by itself.
            if (!P.onScreen && (awake || (due && lightUp && now - firedAt < LIGHT))) try { startActivity(open()); } catch (Exception e) { }
        }
        if (!loud && !resting) rest();
        if (loud) again(1000);
        else if (awake || call) again(2000);   // someone is using the phone; with the screen off nothing runs at all
    } };
    @Override public void onDestroy() {
        alive = false;
        h.removeCallbacks(tick);
        try { unregisterReceiver(screen); } catch (Exception e) { }
        if (chime != null) chime.free();
        if (wl.isHeld()) wl.release();
        super.onDestroy();
    }
}
