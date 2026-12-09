package com.hamza.wakewalk;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Rings, counts steps, and keeps bringing the alarm screen back. */
public class AlarmService extends Service implements SensorEventListener {
    Tone tone;
    Vibrator vib;
    SensorManager sm;
    PowerManager.WakeLock wl;
    final Handler h = new Handler(Looper.getMainLooper());
    boolean sounding, stepOn;
    float last = -1;
    long lastStepAt;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("alarm", "Alarm", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.setBypassDnd(true);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        vib = getSystemService(Vibrator.class);
        sm = getSystemService(SensorManager.class);
        wl = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wakewalk:ring");
        wl.acquire(P.MAX_RING_MS);
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        Notification n = notif();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    final Runnable tick = new Runnable() {
        public void run() {
            if (!P.ringing(AlarmService.this)) { stopSelf(); return; }
            boolean walking = P.sp(AlarmService.this).getBoolean("walking", false);
            if (walking && !stepOn) startSteps();
            boolean quiet = walking && lastStepAt > 0 && System.currentTimeMillis() - lastStepAt < 30000;
            if (quiet) silence(); else sound();
            if (!P.onScreen && !P.scanning) showScreen();
            h.postDelayed(this, 1000);
        }
    };

    void showScreen() {
        try {
            startActivity(new Intent(this, AlarmActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (Exception e) { }
    }

    void setVolume() {
        try {
            AudioManager am = getSystemService(AudioManager.class);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            am.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, Math.round(max * 0.5f)), 0);
        } catch (Exception e) { }
    }

    void sound() {
        setVolume();
        if (sounding) return;
        tone = Tone.start();
        try {
            vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 400}, 0),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        } catch (Exception e) { }
        sounding = true;
    }

    void silence() {
        if (!sounding) return;
        if (tone != null) tone.stop();
        tone = null;
        try { vib.cancel(); } catch (Exception e) { }
        sounding = false;
    }

    void startSteps() {
        if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return; // try again next tick
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        if (s == null) return;
        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST, 0);
        stepOn = true;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        int add = 0;
        if (e.sensor.getType() == Sensor.TYPE_STEP_COUNTER) {
            float v = e.values[0];
            if (last >= 0 && v >= last) add = (int) (v - last);
            last = v;
        } else {
            add = 1;
        }
        if (add <= 0) return;
        lastStepAt = System.currentTimeMillis();
        SharedPreferences s = P.sp(this);
        int done = s.getInt("stepsDone", 0) + add;
        s.edit().putInt("stepsDone", done).apply();
        if (done >= P.STEPS) P.stopRinging(this);
        else h.post(tick); // go quiet straight away
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    Notification notif() {
        Intent a = new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 3, a,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "alarm")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("WakeWalk: Wake up!")
                .setContentText("Scan your home barcode or walk " + P.STEPS + " steps")
                .setCategory(Notification.CATEGORY_ALARM)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        h.removeCallbacks(tick);
        silence();
        try { sm.unregisterListener(this); } catch (Exception e) { }
        try { if (wl.isHeld()) wl.release(); } catch (Exception e) { }
        super.onDestroy();
    }
}
