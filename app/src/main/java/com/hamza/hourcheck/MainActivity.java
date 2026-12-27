package com.hamza.hourcheck;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** Four simple tabs: Today, Food (at home), Market (to buy), Review. */
public class MainActivity extends Activity {
    static final String[] TABS = {"Today", "Food", "Market", "Review"};
    int tab; LinearLayout body, bar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) tab = b.getInt("tab");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Ui.BG); Ui.insets(root);
        ScrollView s = new ScrollView(this);
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 24));
        s.addView(body);
        root.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        bar = new LinearLayout(this); bar.setBackgroundColor(0xFFFFFFFF); bar.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        root.addView(bar);
        setContentView(root);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }
    @Override protected void onResume() {
        super.onResume();
        P.catchUp(this); P.schedule(this);
        show();
    }
    void add(View v, int top) { body.addView(v, Ui.lp(this, top)); }
    void title(String t, String sub) { add(Ui.text(this, t, 26, Ui.INK, true), 0); add(Ui.text(this, sub, 15, Ui.GREY, false), 4); }

    void show() {
        body.removeAllViews(); bar.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            Button b = Ui.button(this, TABS[i], false, v -> { tab = k; show(); });
            b.setTextSize(14); b.setPadding(0, 0, 0, 0); b.setSelected(k == tab);
            b.setBackground(Ui.round(this, k == tab ? Ui.MINT : 0xFFFFFFFF, 12)); b.setTextColor(k == tab ? Ui.GREEN : Ui.GREY);
            bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (tab == 0) today(); else if (tab == 1) food(); else if (tab == 2) market(); else review();
    }

    // ---- Today ----
    void today() {
        title("Today", P.on(this) ? "Next check-in: " + P.fmt(P.nextAt(this), "EEE h:mm a") : "Check-ins are off");
        List<String[]> need = missing();
        if (!need.isEmpty()) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "Finish setup (" + need.size() + " left)", 18, Ui.INK, true));
            for (String[] n : need) c.addView(Ui.button(this, n[1], false, v -> fix(n[0])), Ui.lp(this, 8));
            add(c, 16);
        }
        if (!P.on(this)) add(Ui.button(this, "Start check-ins", true, v -> {
            if (!need.isEmpty()) { Toast.makeText(this, "Finish the setup steps first", Toast.LENGTH_LONG).show(); return; }
            new AlertDialog.Builder(this).setTitle("Start and lock?").setMessage("After this you can't switch it off at once. Turning it off takes a 24-hour wait. Calls always work.")
                    .setNegativeButton("Not yet", null).setPositiveButton("Start", (d, w) -> {
                        P.sp(this).edit().putBoolean("on", true).putLong("settled", System.currentTimeMillis()).putLong("exitAsked", 0).putLong("snooze", 0).commit(); P.schedule(this); show();
                    }).show();
        }), 16);
        LinearLayout n = Ui.card(this);
        n.addView(Ui.text(this, P.nextFood(this), 18, Ui.GREEN, true));
        add(n, 16);
        add(Ui.button(this, "Write a note", true, v -> note()), 12);
        List<JSONObject> l = P.since(this, P.dayStart(0));
        if (l.isEmpty()) add(Ui.text(this, "Your answers will show here.", 15, Ui.GREY, false), 16);
        for (int i = l.size() - 1; i >= 0; i--) {
            JSONObject o = l.get(i);
            LinearLayout c = Ui.card(this);
            boolean ok = "check".equals(o.optString("kind"));
            boolean own = "note".equals(o.optString("kind")), whole = "day".equals(o.optString("kind"));
            String extra = (o.optInt("waste", -1) < 0 ? "" : "\nWasted time: " + P.wasted(o.optInt("waste"))) + (o.optString("better").isEmpty() ? "" : "\nBetter: " + o.optString("better"));
            if (own) c.setOnLongClickListener(v -> { new AlertDialog.Builder(this).setMessage("Delete this note?").setNegativeButton("Keep", null)
                    .setPositiveButton("Delete", (d, w) -> { P.removeNote(this, o.optLong("t")); show(); }).show(); return true; });
            c.addView(Ui.text(this, P.fmt(o.optLong("t"), "h:mm a") + (own ? "   Note" : whole ? "   Whole day   Energy " + o.optInt("energy") + "/5" : ok ? "   Energy " + o.optInt("energy") + "/5" : ""), 15, Ui.GREEN, true));
            c.addView(Ui.text(this, ok ? "Ate: " + o.optString("ate") + "\nFelt: " + o.optString("feel") + "\nDid: " + o.optString("did") + extra
                    : whole ? o.optString("did") + "\nAte: " + o.optString("ate") + "\nFinal comments: " + o.optString("better") : o.optString("did"), 15, Ui.INK, false), Ui.lp(this, 4));
            add(c, 10);
        }
        add(Ui.button(this, "Every 2 hours from " + hr(P.start(this)) + ", day review " + hr(P.end(this)), false, v -> hours()), 20);
        if (P.on(this)) {
            add(Ui.button(this, "Test the alarm (rings in 1 minute)", false, v -> {
                P.test(this); show();
                Toast.makeText(this, "Lock your phone now and wait 1 minute", Toast.LENGTH_LONG).show();
            }), 10);
            turnOff();
        }
    }
    /** A free comment at any time: no questions, no minimum words. */
    void note() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
        EditText e = Ui.input(this, "Anything you want to remember"); e.setMinLines(3); e.setGravity(Gravity.TOP);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        l.addView(e);
        new AlertDialog.Builder(this).setTitle("Your note").setView(l).setCancelable(false).setNegativeButton("Cancel", null).setPositiveButton("Save note", (d, w) -> {
            String t = e.getText().toString().trim(); if (t.isEmpty()) return;
            P.add(this, "note", "", "", t, 0); show();
        }).show();
    }
    void turnOff() {
        int x = P.exit(this); long asked = P.sp(this).getLong("exitAsked", 0);
        if (x == 0) add(Ui.button(this, "Ask to turn off (24-hour wait)", false, v -> new AlertDialog.Builder(this)
                .setMessage("You can turn it off 24 hours from now. Until then the check-ins go on.").setNegativeButton("Keep going", null)
                .setPositiveButton("Ask", (d, w) -> { P.sp(this).edit().putLong("exitAsked", System.currentTimeMillis()).commit(); show(); }).show()), 10);
        else {
            if (x == 1) add(Ui.text(this, "You can turn it off at " + P.fmt(asked + 24 * 3600000L, "EEE h:mm a") + ", for 2 hours.", 15, Ui.GREY, false), 12);
            else add(Ui.button(this, "Turn off check-ins now", false, v -> {
                P.sp(this).edit().putBoolean("on", false).putLong("exitAsked", 0).putBoolean("ringing", false).commit();
                stopService(new Intent(this, RingService.class)); P.schedule(this);
                try { getSystemService(android.app.admin.DevicePolicyManager.class).removeActiveAdmin(new ComponentName(this, Admin.class)); } catch (Exception e) { }
                show();
            }), 10);
            add(Ui.button(this, "Cancel, keep going", true, v -> { P.sp(this).edit().putLong("exitAsked", 0).commit(); show(); }), 10);
        }
    }
    static String hr(int h) { return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM"); }
    void hours() {
        NumberPicker a = pick(P.start(this)), z = pick(P.end(this));
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); r.addView(a); r.addView(Ui.text(this, "  to  ", 16, Ui.INK, false)); r.addView(z);
        new AlertDialog.Builder(this).setTitle("First check-in and day review").setView(r).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            if (a.getValue() > z.getValue()) { Toast.makeText(this, "The day review must be after the first check-in", Toast.LENGTH_LONG).show(); return; }
            if (P.on(this) && P.exit(this) != 2 && (a.getValue() > P.start(this) || z.getValue() < P.end(this))) {
                Toast.makeText(this, "While it's on you can add hours, not remove them", Toast.LENGTH_LONG).show(); return; }
            P.sp(this).edit().putInt("first", a.getValue()).putInt("review", z.getValue()).commit(); P.schedule(this); show();
        }).show();
    }
    NumberPicker pick(int v) {
        NumberPicker n = new NumberPicker(this); String[] s = new String[24];
        for (int i = 0; i < 24; i++) s[i] = hr(i);
        n.setMinValue(0); n.setMaxValue(23); n.setDisplayedValues(s); n.setValue(v); return n;
    }

    // ---- setup ----
    List<String[]> missing() {
        List<String[]> l = new ArrayList<>();
        if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) l.add(new String[]{"n", "Allow notifications"});
        if (!Settings.canDrawOverlays(this)) l.add(new String[]{"o", "Allow showing over other apps"});
        if (Build.VERSION.SDK_INT >= 34 && !getSystemService(NotificationManager.class).canUseFullScreenIntent()) l.add(new String[]{"f", "Allow full-screen alarm"});
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) l.add(new String[]{"b", "Allow running in the background"});
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) l.add(new String[]{"m", "Allow the microphone (to speak answers)"});
        String a = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (a == null || !a.contains(getPackageName() + "/")) l.add(new String[]{"a", "Turn on \"Hour Check lock\" in Accessibility"});
        if (!getSystemService(android.app.admin.DevicePolicyManager.class).isAdminActive(new ComponentName(this, Admin.class))) l.add(new String[]{"u", "Protect from uninstalling"});
        // Some brands stop apps in the background. Android can't tell us, so this is asked once.
        if (Logic.needsAutoStart(Build.MANUFACTURER) && !P.sp(this).getBoolean("autoStart", false)) l.add(new String[]{"s", "Allow Auto-start"});
        return l;
    }
    void autoStart() {
        new AlertDialog.Builder(this).setTitle("Allow Auto-start").setMessage("Your phone may stop Hour Check in the background.\n\n1. Open Phone Master or Settings.\n2. Find Auto-start.\n3. Turn on Hour Check.\n4. Come back and tap Done.")
                .setNeutralButton("Open", (d, w) -> {
                    P.setupUntil = System.currentTimeMillis() + 120000;
                    Intent i = getPackageManager().getLaunchIntentForPackage("com.transsion.phonemaster");
                    try { startActivity(i != null ? i : new Intent(Settings.ACTION_SETTINGS)); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                }).setPositiveButton("Done", (d, w) -> { P.sp(this).edit().putBoolean("autoStart", true).commit(); show(); }).show();
    }
    void fix(String k) {
        P.setupUntil = System.currentTimeMillis() + 120000;   // the setup pages stay open for 2 minutes
        Uri u = Uri.parse("package:" + getPackageName());
        try {
            switch (k) {
                case "n": if (Build.VERSION.SDK_INT >= 33 && !P.sp(this).getBoolean("askedN", false)) {
                        P.sp(this).edit().putBoolean("askedN", true).apply();
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                    } else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); break;
                case "m": if (!P.sp(this).getBoolean("askedM", false)) {
                        P.sp(this).edit().putBoolean("askedM", true).apply();
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
                    } else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u)); break;
                case "o": startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, u)); break;
                case "f": startActivity(new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", u)); break;
                case "b": startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, u)); break;
                case "u": startActivity(new Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(this, Admin.class))
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Hour Check from being uninstalled in one tap. It gets no other powers.")); break;
                case "s": autoStart(); break;
                case "a": startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); break;
            }
        } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { show(); }

    // ---- Food and Market ----
    void food() {
        title("Food at home", "Tick what you have. The rest goes to your market list.");
        List<Logic.Food> all = P.foods(this);
        for (int g = 0; g < Logic.GROUPS.length; g++) {
            LinearLayout c = null;
            for (Logic.Food f : all) if (f.group == g) {
                if (c == null) { c = Ui.card(this); c.addView(Ui.text(this, Logic.GROUPS[g], 15, Ui.GREEN, true)); }
                CheckBox x = new CheckBox(this);
                x.setText(f.name); x.setTextSize(17); x.setTextColor(Ui.INK); x.setMinHeight(Ui.dp(this, 46)); x.setChecked(f.have);
                x.setOnCheckedChangeListener((v, on) -> { f.have = on; P.saveFoods(this, all); });
                x.setOnLongClickListener(v -> { new AlertDialog.Builder(this).setMessage("Remove " + f.name + " from your foods?").setNegativeButton("Keep", null)
                        .setPositiveButton("Remove", (d, w) -> { all.remove(f); P.saveFoods(this, all); show(); }).show(); return true; });
                c.addView(x, Ui.lp(this, 2));
            }
            if (c != null) add(c, 12);
        }
        add(Ui.button(this, "Add a food", true, v -> addFood(true)), 16);
        add(Ui.text(this, "Hold a food to remove it.", 14, Ui.GREY, false), 8);
    }
    void market() {
        List<Logic.Food> all = P.foods(this);
        int n = 0; for (Logic.Food f : all) if (!f.have) n++;
        title("Market list", n == 0 ? "Nothing to buy. You have everything." : n + " to buy. Tick it when it's in your bag.");
        if (n > 0) {
            LinearLayout c = Ui.card(this);
            for (Logic.Food f : all) if (!f.have) {
                CheckBox x = new CheckBox(this);
                x.setText(f.name); x.setTextSize(18); x.setTextColor(Ui.INK); x.setMinHeight(Ui.dp(this, 50));
                x.setOnCheckedChangeListener((v, on) -> { f.have = on; P.saveFoods(this, all); v.setAlpha(on ? .5f : 1); });
                c.addView(x, Ui.lp(this, 0));
            }
            add(c, 16);
        }
        add(Ui.button(this, "Add something to buy", true, v -> addFood(false)), 16);
    }
    void addFood(boolean have) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
        EditText e = Ui.input(this, "Name, e.g. Chanay"); e.setSingleLine(true); l.addView(e);
        Spinner s = new Spinner(this); s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Logic.GROUPS)); l.addView(s, Ui.lp(this, 10));
        new AlertDialog.Builder(this).setTitle("Add a food").setView(l).setNegativeButton("Cancel", null).setPositiveButton("Add", (d, w) -> {
            String n = e.getText().toString().trim(); if (n.isEmpty()) return;
            List<Logic.Food> all = P.foods(this);
            Logic.Food same = null; for (Logic.Food f : all) if (f.name.equalsIgnoreCase(n)) same = f;
            if (same != null) same.have = have; else all.add(new Logic.Food(n, s.getSelectedItemPosition(), have));
            P.saveFoods(this, all); show();
        }).show();
    }

    // ---- Review ----
    void review() {
        title("Review", "Send your answers to Claude, then save its advice here.");
        List<JSONObject> w = P.since(this, P.dayStart(6));
        int n = 0, sum = 0, miss = 0, asked = 0, lot = 0, little = 0; Map<String, int[]> by = new TreeMap<>();
        int notes = 0;
        for (JSONObject o : w) {
            if ("note".equals(o.optString("kind")) || "day".equals(o.optString("kind"))) { notes++; continue; }
            if (!"check".equals(o.optString("kind"))) { miss++; continue; }
            n++; sum += o.optInt("energy");
            int ws = o.optInt("waste", -1); if (ws >= 0) asked++; if (ws == 1) little++; if (ws == 2) lot++;
            for (int i = 0; i < o.optJSONArray("foods").length(); i++) {
                int[] x = by.computeIfAbsent(o.optJSONArray("foods").optString(i), k -> new int[2]); x[0]++; x[1] += o.optInt("energy");
            }
        }
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "Last 7 days", 18, Ui.INK, true));
        StringBuilder t = new StringBuilder(n == 0 ? "No answers yet." : n + " answers, " + miss + " skipped or missed\nAverage energy " + String.format(Locale.US, "%.1f", sum / (float) n) + "/5");
        if (asked > 0) t.append("\nWasted time: a lot ").append(lot).append(", a little ").append(little).append(", none ").append(asked - lot - little);
        for (Map.Entry<String, int[]> x : by.entrySet()) if (x.getValue()[0] >= 2)
            t.append("\nAfter ").append(x.getKey()).append(": ").append(String.format(Locale.US, "%.1f", x.getValue()[1] / (float) x.getValue()[0])).append("/5");
        c.addView(Ui.text(this, t.toString(), 16, Ui.INK, false), Ui.lp(this, 6));
        add(c, 16);
        final boolean any = n + notes > 0;
        add(Ui.button(this, "Send today to Claude", true, v -> send(1, any)), 16);
        add(Ui.button(this, "Send 7 days to Claude", false, v -> send(7, any)), 10);
        add(Ui.button(this, "Save copied advice here", false, v -> {
            ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence s = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(this);
            if (s == null || s.toString().trim().isEmpty()) { Toast.makeText(this, "Copy Claude's answer first", Toast.LENGTH_LONG).show(); return; }
            P.sp(this).edit().putString("advice", s.toString().trim()).putLong("adviceAt", System.currentTimeMillis()).apply(); show();
        }), 10);
        String a = P.sp(this).getString("advice", "");
        if (!a.isEmpty()) {
            LinearLayout k = Ui.card(this);
            k.addView(Ui.text(this, "Claude's advice, " + P.fmt(P.sp(this).getLong("adviceAt", 0), "d MMM"), 15, Ui.GREEN, true));
            TextView x = Ui.text(this, a, 16, Ui.INK, false); x.setTextIsSelectable(true); k.addView(x, Ui.lp(this, 6));
            add(k, 16);
        }
    }
    void send(int days, boolean any) {
        if (!any) { Toast.makeText(this, "Answer a check-in or write a note first", Toast.LENGTH_LONG).show(); return; }
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, P.forClaude(this, days));
        try { startActivity(new Intent(i).setPackage("com.anthropic.claude")); }
        catch (ActivityNotFoundException e) { startActivity(Intent.createChooser(i, "Send to Claude")); }
    }
}
