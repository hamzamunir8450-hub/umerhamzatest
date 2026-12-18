package com.hamza.wakewalk;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

/** The ringing screen. You can't leave until the task is done. */
public class AlarmActivity extends Activity {
    TextView prog;
    final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!P.ringing(this)) { finish(); return; }

        SharedPreferences s = P.sp(this);
        String mode = s.getString("mode", "both");
        boolean hasCode = s.getString("code", null) != null;
        boolean showScan = hasCode && !mode.equals("steps");
        boolean showWalk = !mode.equals("barcode") || !hasCode;

        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(50, 50, 50, 50);
        l.setBackgroundColor(Color.rgb(25, 25, 35));

        TextView t = new TextView(this);
        t.setText("⏰ WAKE UP" + (s.getString("name", "").isEmpty() ? "" : ", " + s.getString("name", "")) + "!");
        t.setTextSize(34);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        l.addView(t);

        TextView info = new TextView(this);
        info.setText("\nTo stop the alarm:\n");
        info.setTextSize(18);
        info.setTextColor(Color.LTGRAY);
        info.setGravity(Gravity.CENTER);
        l.addView(info);

        if (showScan) l.addView(btn("📷 Scan home barcode", v -> scan()));
        if (showWalk) l.addView(btn("🚶 Walk " + P.STEPS + " steps", v -> walk()));
        l.addView(btn("✈ I'm not at home – be quiet", v -> away()));
        l.addView(btn("📞 Phone / emergency call", v -> {
            P.callUntil = System.currentTimeMillis() + 60000;   // one minute to dial; a running call keeps the phone free
            try { startActivity(new Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { P.callUntil = 0; }
        }));

        prog = new TextView(this);
        prog.setTextSize(18);
        prog.setTextColor(Color.YELLOW);
        prog.setGravity(Gravity.CENTER);
        prog.setPadding(0, 40, 0, 0);
        l.addView(prog);
        setContentView(l);
    }

    Button btn(String text, android.view.View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(20);
        b.setAllCaps(false);
        b.setOnClickListener(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 15, 0, 15);
        b.setLayoutParams(lp);
        return b;
    }

    final Runnable upd = new Runnable() {
        public void run() {
            if (!P.ringing(AlarmActivity.this)) { finish(); return; }
            SharedPreferences s = P.sp(AlarmActivity.this);
            if (s.getBoolean("walking", false)) {
                prog.setText("Steps: " + s.getInt("stepsDone", 0) + " / " + P.STEPS
                        + "\nWalk steadily. Shaking the phone doesn't count.\nThe alarm is quiet while you walk.\nStop for 30 sec and it rings again!");
            }
            h.postDelayed(this, 500);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        P.onScreen = true;
        P.scanning = false;
        h.post(upd);
    }

    @Override
    protected void onPause() {
        super.onPause();
        P.onScreen = false;
        h.removeCallbacks(upd);
    }

    void walk() {
        if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, 7);
        }
        P.sp(this).edit().putBoolean("walking", true).apply();
        prog.setText("Start walking! Steps: " + P.sp(this).getInt("stepsDone", 0) + " / " + P.STEPS);
        startForegroundService(new Intent(this, AlarmService.class));
    }

    void scan() {
        P.scanning = true;
        IntentIntegrator ii = new IntentIntegrator(this);
        ii.setCaptureActivity(Scan.class);
        ii.setPrompt("Scan your HOME barcode");
        ii.setBeepEnabled(false);
        ii.setOrientationLocked(false);
        ii.initiateScan();
    }

    @Override
    protected void onActivityResult(int rq, int rc, Intent data) {
        P.scanning = false;
        IntentResult r = IntentIntegrator.parseActivityResult(rq, rc, data);
        if (r == null) { super.onActivityResult(rq, rc, data); return; }
        String code = r.getContents();
        if (code == null) return;
        if (code.equals(P.sp(this).getString("code", null))) {
            P.stopRinging(this);
            Toast.makeText(this, "Good morning! ☀", Toast.LENGTH_LONG).show();
            finish();
        } else {
            Toast.makeText(this, "Wrong barcode! Scan your HOME barcode.", Toast.LENGTH_LONG).show();
        }
    }

    void away() {
        SharedPreferences s = P.sp(this);
        if (!s.contains("lat")) {
            prog.setText("No home location saved. Scan or walk instead.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 5);
            return;
        }
        prog.setText("Checking your location…");
        Loc.get(this, this::checkAway);
    }

    void checkAway(Location loc) {
        boolean mock = loc != null && (Build.VERSION.SDK_INT >= 31 ? loc.isMock() : loc.isFromMockProvider());
        if (loc == null || !Rules.trustLocation(mock, loc.getTime(), System.currentTimeMillis())) {
            prog.setText(mock ? "Fake location is not accepted. Scan or walk." : "Couldn't get a fresh location. Go outside or near a window, or scan or walk.");
            return;
        }
        SharedPreferences s = P.sp(this);
        float[] d = new float[1];
        Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), s.getFloat("lat", 0), s.getFloat("lon", 0), d);
        if (d[0] > P.HOME_RADIUS_M) {
            P.stopRinging(this);
            Toast.makeText(this, "You're not at home. Alarm off. Have a good trip!", Toast.LENGTH_LONG).show();
            finish();
        } else {
            prog.setText("You are at home (" + (int) d[0] + " m away). Scan or walk to stop.");
        }
    }

    @Override public void onBackPressed() { /* blocked */ }

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP
                || k == KeyEvent.KEYCODE_VOLUME_MUTE || k == KeyEvent.KEYCODE_BACK) return true;
        return super.onKeyDown(k, e);
    }
}
