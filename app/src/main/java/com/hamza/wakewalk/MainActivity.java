package com.hamza.wakewalk;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.admin.DevicePolicyManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import java.util.ArrayList;

public class MainActivity extends Activity {
    EditText name;
    TextView homeTxt, codeTxt, timeTxt;
    LinearLayout offBox;
    LinearLayout permBox;

    SharedPreferences s() { return P.sp(this); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 30, 40, 60);
        sv.addView(l);

        head(l, "1. You");
        name = new EditText(this);
        name.setHint("Your name");
        name.setText(s().getString("name", ""));
        l.addView(name);
        l.addView(btn("📍 Save HOME location (stand at home)", v -> saveHome()));
        homeTxt = txt(l);
        l.addView(btn("📷 Save HOME barcode", v -> scanHome()));
        codeTxt = txt(l);

        head(l, "2. How to stop the alarm");
        RadioGroup rg = new RadioGroup(this);
        String[][] modes = {{"both", "Barcode OR " + P.STEPS + " steps"}, {"barcode", "Barcode only"}, {"steps", P.STEPS + " steps only"}};
        String cur = s().getString("mode", "both");
        for (int i = 0; i < modes.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(100 + i);
            r.setText(modes[i][1]);
            rg.addView(r);
            if (modes[i][0].equals(cur)) r.setChecked(true);
        }
        rg.setOnCheckedChangeListener((g, id) -> s().edit().putString("mode", modes[id - 100][0]).apply());
        l.addView(rg);

        head(l, "3. Alarm");
        timeTxt = txt(l);
        timeTxt.setTextSize(20);
        l.addView(btn("🕗 Change alarm time", v -> pickTime()));
        P.schedule(this);
        l.addView(btn("🔔 Test alarm (rings in 10 sec)", v -> {
            P.setAt(this, System.currentTimeMillis() + 10000);
            Toast.makeText(this, "Rings in 10 seconds. Lock your phone now.", Toast.LENGTH_LONG).show();
        }));

        offBox = new LinearLayout(this);
        offBox.setOrientation(LinearLayout.VERTICAL);
        l.addView(offBox);

        head(l, "4. Setup (make every button ✅)");
        permBox = new LinearLayout(this);
        permBox.setOrientation(LinearLayout.VERTICAL);
        l.addView(permBox);

        TextView note = txt(l);
        note.setText("\nVersion " + ver() + " • " + P.STEPS + " steps • home radius " + (int) P.HOME_RADIUS_M
                + " m\nSafety: the alarm and all blocking stop by themselves after 60 minutes.");
        setContentView(sv);
    }

    String ver() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (P.ringing(this)) {
            startActivity(new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        s().edit().putString("name", name.getText().toString().trim()).apply();
    }

    void pickTime() {
        new android.app.TimePickerDialog(this, (tp, h, m) -> {
            boolean later = !s().getBoolean("off", false) && Rules.laterTime(P.hour(this), P.minute(this), h, m);
            P.setTime(this, h, m);
            refresh();
            Toast.makeText(this, later ? "A later time starts in 24 hours. Until then: " + P.timeText(this)
                    : "Alarm set for " + P.timeText(this) + " every day", Toast.LENGTH_LONG).show();
        }, P.hour(this), P.minute(this), false).show();
    }

    void refresh() {
        SharedPreferences s = s();
        String pend = "";
        if (s.getLong("pendAt", 0) > 0) pend = "\nChanges to " + (s.getInt("pendH", 8) % 12 == 0 ? 12 : s.getInt("pendH", 8) % 12) + ":"
                + String.format(java.util.Locale.US, "%02d", s.getInt("pendM", 0)) + (s.getInt("pendH", 8) < 12 ? " AM" : " PM")
                + " on " + new java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.US).format(new java.util.Date(s.getLong("pendAt", 0)));
        timeTxt.setText(s.getBoolean("off", false) ? "⏰ WakeWalk is OFF" : "⏰ Daily alarm: " + P.timeText(this) + " (always ON)" + pend);
        offBox.removeAllViews();
        int x = P.exit(this);
        if (s.getBoolean("off", false)) offBox.addView(btn("▶ Turn WakeWalk on again", v -> {
            s().edit().putBoolean("off", false).putLong("exitAsked", 0).commit(); P.schedule(this); refresh(); }));
        else if (x == 0) offBox.addView(btn("Ask to turn off WakeWalk (24-hour wait)", v -> new android.app.AlertDialog.Builder(this)
                .setMessage("You can turn it off 24 hours from now. Until then the alarm and protection stay on.").setNegativeButton("Keep it on", null)
                .setPositiveButton("Ask", (d, w) -> { s().edit().putLong("exitAsked", System.currentTimeMillis()).commit(); refresh(); }).show()));
        else {
            TextView t = new TextView(this);
            t.setText(x == 1 ? "You can turn it off at " + new java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.US)
                    .format(new java.util.Date(s.getLong("exitAsked", 0) + 24 * 3600000L)) + ", for 2 hours." : "You can turn it off now (for 2 hours).");
            offBox.addView(t);
            if (x == 2) offBox.addView(btn("Turn off WakeWalk now", v -> {
                s().edit().putBoolean("off", true).putLong("exitAsked", 0).commit(); P.schedule(this);
                try { getSystemService(DevicePolicyManager.class).removeActiveAdmin(Admin.cn(this)); } catch (Exception e) { }
                refresh(); }));
            offBox.addView(btn("Cancel, keep it on", v -> { s().edit().putLong("exitAsked", 0).commit(); refresh(); }));
        }
        homeTxt.setText(s.contains("lat") ? "✅ Home location saved" : "❌ Home location not saved");
        codeTxt.setText(s.getString("code", null) != null ? "✅ Home barcode saved" : "❌ Home barcode not saved");

        permBox.removeAllViews();
        String pkg = getPackageName();
        addPerm(runtimeOk(), "Allow camera, location, steps, notifications", v -> askRuntime());
        addPerm(Settings.canDrawOverlays(this), "Allow \"Display over other apps\"",
                v -> go(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + pkg))));
        if (Build.VERSION.SDK_INT >= 34) {
            addPerm(getSystemService(NotificationManager.class).canUseFullScreenIntent(), "Allow full-screen alarm",
                    v -> go(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + pkg))));
        }
        addPerm(accessOn(), "Turn on power-off block", v -> {
            Toast.makeText(this, "Find \"WakeWalk power-off block\" and turn it ON", Toast.LENGTH_LONG).show();
            go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        addPerm(Admin.on(this), "Turn on uninstall protection", v -> go(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Admin.cn(this))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops the app being uninstalled while the alarm rings.")));
        addPerm(getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(pkg), "Don't let battery saver kill the alarm",
                v -> go(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + pkg))));
    }

    boolean accessOn() {
        String v = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return v != null && v.contains(getPackageName() + "/");
    }

    String[] runtimePerms() {
        ArrayList<String> p = new ArrayList<>();
        p.add(Manifest.permission.CAMERA);
        p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        p.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 29) p.add(Manifest.permission.ACTIVITY_RECOGNITION);
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS);
        return p.toArray(new String[0]);
    }

    boolean runtimeOk() {
        for (String p : runtimePerms()) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    void askRuntime() { requestPermissions(runtimePerms(), 1); }

    @Override
    public void onRequestPermissionsResult(int rq, String[] p, int[] r) { refresh(); }

    void go(Intent i) {
        P.setupUntil = System.currentTimeMillis() + 120000;   // setup pages stay open for 2 minutes
        try { startActivity(i); }
        catch (Exception e) { Toast.makeText(this, "Open this in your phone Settings", Toast.LENGTH_LONG).show(); }
    }

    void addPerm(boolean ok, String label, android.view.View.OnClickListener c) {
        Button b = btn((ok ? "✅ " : "❌ ") + label, c);
        if (!ok) b.setTextColor(Color.rgb(200, 0, 0));
        permBox.addView(b);
    }

    void saveHome() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askRuntime();
            return;
        }
        homeTxt.setText("Getting location…");
        Loc.get(this, loc -> {
            if (loc == null) {
                Toast.makeText(this, "Couldn't get location. Turn on Location and try again.", Toast.LENGTH_LONG).show();
            } else {
                s().edit().putFloat("lat", (float) loc.getLatitude()).putFloat("lon", (float) loc.getLongitude()).apply();
                Toast.makeText(this, "Home location saved", Toast.LENGTH_SHORT).show();
            }
            refresh();
        });
    }

    void scanHome() {
        IntentIntegrator ii = new IntentIntegrator(this);
        ii.setCaptureActivity(Scan.class);
        ii.setPrompt("Scan the barcode you will keep OUTSIDE your room");
        ii.setBeepEnabled(false);
        ii.setOrientationLocked(false);
        ii.initiateScan();
    }

    @Override
    protected void onActivityResult(int rq, int rc, Intent data) {
        IntentResult r = IntentIntegrator.parseActivityResult(rq, rc, data);
        if (r == null) { super.onActivityResult(rq, rc, data); return; }
        if (r.getContents() != null) {
            s().edit().putString("code", r.getContents()).apply();
            Toast.makeText(this, "Home barcode saved", Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    void head(LinearLayout l, String t) {
        TextView v = new TextView(this);
        v.setText("\n" + t);
        v.setTextSize(20);
        v.setTextColor(Color.rgb(30, 60, 160));
        l.addView(v);
    }

    TextView txt(LinearLayout l) {
        TextView v = new TextView(this);
        v.setTextSize(15);
        l.addView(v);
        return v;
    }

    Button btn(String text, android.view.View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(c);
        return b;
    }
}
