package com.hamza.hourcheck;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;

/** Plays the mild chime and keeps the question screen in front until it is answered. */
public class RingService extends Service {
    final Handler h = new Handler(Looper.getMainLooper());
    Chime chime; PowerManager pm; PowerManager.WakeLock wl;
    long startedAt, firedAt, lastChime; boolean quiet;
    static volatile boolean alive;

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate(); alive = true;
        NotificationChannel ch = new NotificationChannel("check", "Hourly check-in", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null); ch.enableVibration(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("quiet", "Check-in is open", NotificationManager.IMPORTANCE_LOW));
        pm = getSystemService(PowerManager.class);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hourcheck:ring");
        wl.acquire(20 * 60000L);
        try { chime = new Chime(); } catch (Exception e) { }
        startedAt = SystemClock.elapsedRealtime();
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        Notification n = note(false); quiet = false; firedAt = SystemClock.elapsedRealtime();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        h.removeCallbacks(tick); h.post(tick);
        return START_STICKY;
    }
    /** Loud version opens the question screen; the quiet one replaces it so nothing covers the questions. */
    Notification note(boolean calm) {
        PendingIntent pi = PendingIntent.getActivity(this, 3, open(), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, calm ? "quiet" : "check").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Hourly check-in").setContentText("What did you eat, how do you feel, what did you do?")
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
    static boolean onCall(android.content.Context c) {
        int m = c.getSystemService(AudioManager.class).getMode();
        return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION
                || dialing();
    }

    final Runnable tick = new Runnable() { public void run() {
        if (!P.ringing(RingService.this)) { stopSelf(); return; }
        long now = SystemClock.elapsedRealtime();
        if (P.onScreen && !quiet) { quiet = true; getSystemService(NotificationManager.class).notify(1, note(true)); }
        if (onCall(RingService.this)) { if (chime != null) chime.quiet(); }   // calls come first
        else {
            boolean writing = P.listening || System.currentTimeMillis() - P.typedAt < 15000;
            long every = now - startedAt < 10 * 60000L ? 6000 : 60000;        // calmer after 10 minutes, but it doesn't stop
            boolean due = now - lastChime >= every;
            if (due && !writing) {
                lastChime = now;
                audible();
                if (chime != null) chime.play();
                try { getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(150, 80),
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); } catch (Exception e) { }
            }
            // Battery: only the first minute lights the screen up. After that the sound goes on with the screen off,
            // and the questions are in front the moment the phone is picked up.
            boolean light = due && now - firedAt < 60000;
            if (!P.onScreen && (pm.isInteractive() || light)) try { startActivity(open()); } catch (Exception e) { }
        }
        h.postDelayed(this, 1000);
    } };
    @Override public void onDestroy() {
        alive = false;
        h.removeCallbacks(tick);
        if (chime != null) chime.free();
        if (wl.isHeld()) wl.release();
        super.onDestroy();
    }
}
