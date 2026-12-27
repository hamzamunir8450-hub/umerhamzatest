package com.hamza.hourcheck;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Saved data (only on this phone) and the alarm schedule. */
public class P {
    public static final int SNOOZES = 3, SKIPS = 2;
    public static volatile boolean onScreen, listening;
    public static volatile long callUntil, typedAt, setupUntil;

    public static SharedPreferences sp(Context c) { return c.getSharedPreferences("hc", Context.MODE_PRIVATE); }
    /** Drafts have their own small file: typing must not rewrite the whole log each time. */
    public static SharedPreferences draft(Context c) { return c.getSharedPreferences("draft", Context.MODE_PRIVATE); }
    /** First check-in, and the whole-day review. New names, so an update from the hourly version starts at 10 AM too. */
    public static int start(Context c) { return sp(c).getInt("first", 10); }
    public static int end(Context c) { return sp(c).getInt("review", 22); }
    public static boolean reviewTime(Context c) { return Logic.isReview(System.currentTimeMillis(), end(c)); }
    public static boolean on(Context c) { return sp(c).getBoolean("on", false); }
    static String day(long t) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(t)); }
    static String fmt(long t, String f) { return new SimpleDateFormat(f, Locale.US).format(new Date(t)); }

    // ---- check-ins ----
    public static synchronized JSONArray log(Context c) {
        try { return new JSONArray(sp(c).getString("log", "[]")); } catch (JSONException e) { return new JSONArray(); }
    }
    public static void add(Context c, String kind, String ate, String feel, String did, int energy) { add(c, kind, ate, feel, did, -1, "", energy); }
    /** kind: check, day (whole-day review: did = the day, better = final comments), note, skip or missed. */
    public static void add(Context c, String kind, String ate, String feel, String did, int waste, String better, int energy) {
        add(c, System.currentTimeMillis(), kind, ate, feel, did, waste, better, energy);
    }
    static synchronized void add(Context c, long at, String kind, String ate, String feel, String did, int waste, String better, int energy) {
        try {
            JSONArray foods = new JSONArray();
            for (Logic.Food f : foods(c)) if (Logic.mentions(ate, f.name)) foods.put(f.name);
            JSONArray a = log(c);
            a.put(new JSONObject().put("t", at).put("kind", kind).put("ate", ate)
                    .put("feel", feel).put("did", did).put("waste", waste).put("better", better)
                    .put("energy", energy).put("foods", foods));
            while (a.length() > 1500) a.remove(0);
            sp(c).edit().putString("log", a.toString()).commit();
        } catch (JSONException e) { throw new RuntimeException(e); }
    }
    public static List<JSONObject> since(Context c, long from) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = log(c);
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && o.optLong("t") >= from) out.add(o); }
        return out;
    }
    static long dayStart(int daysBack) {
        Calendar k = Calendar.getInstance();
        k.add(Calendar.DAY_OF_YEAR, -daysBack);
        return Logic.at(k.getTimeInMillis(), 0);
    }
    static List<String> eatenToday(Context c) {
        List<String> out = new ArrayList<>();
        for (JSONObject o : since(c, dayStart(0))) {
            JSONArray f = o.optJSONArray("foods");
            for (int i = 0; f != null && i < f.length(); i++) out.add(f.optString(i));
        }
        return out;
    }
    static String nextFood(Context c) {
        Logic.Food f = Logic.suggest(foods(c), eatenToday(c));
        if (f != null) return "If you're hungry, next: " + f.name;
        for (Logic.Food x : foods(c)) if (x.have) return "You've had a good mix today. Drink water.";
        return "Add what you have at home in the Food tab.";
    }

    // ---- foods ----
    static final String[] DEFAULTS = {"Eggs|0", "Chicken|0", "Fish|0", "Daal|0", "Salad|1", "Vegetables|1", "Oats|2",
            "Whole wheat roti|2", "Bran bread|2", "Yogurt|3", "Milk|3", "Almonds|4", "Walnuts|4", "Fruit|5", "Figs|5"};
    public static List<Logic.Food> foods(Context c) {
        List<Logic.Food> out = new ArrayList<>();
        String s = sp(c).getString("foods", null);
        if (s == null) {
            for (String d : DEFAULTS) out.add(new Logic.Food(d.split("\\|")[0], Integer.parseInt(d.split("\\|")[1]), false));
            return out;
        }
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Logic.Food(o.getString("n"), o.getInt("g"), o.getBoolean("h")));
            }
        } catch (JSONException e) { }
        return out;
    }
    public static void saveFoods(Context c, List<Logic.Food> l) {
        try {
            JSONArray a = new JSONArray();
            for (Logic.Food f : l) a.put(new JSONObject().put("n", f.name).put("g", f.group).put("h", f.have));
            sp(c).edit().putString("foods", a.toString()).apply();
        } catch (JSONException e) { }
    }

    // ---- text for Claude ----
    public static String forClaude(Context c, int days) {
        StringBuilder b = new StringBuilder();
        b.append(days == 1 ? "Review my day from my check-ins below (every 2 hours)." : "Review my last " + days + " days from my check-ins below (every 2 hours).");
        b.append(" My goals: a calm mind, steady energy with no crashes, and becoming an essentialist (less but better work).\n")
         .append("Use simple words and keep it short. Tell me:\n1. Which foods or habits were followed by good energy, and which by crashes\n")
         .append("2. Which work really mattered, and what to drop\n3. Where I wasted time, and how to stop it\n4. ").append(days == 1 ? "One small change for tomorrow" : "Three rules for next week")
         .append("\n5. What to eat next from my home list, and what to buy\nBe honest if there is too little data to be sure.\n");
        String d = "";
        for (JSONObject o : since(c, dayStart(days - 1))) {
            long t = o.optLong("t");
            String x = fmt(t, "EEE d MMM");
            if (!x.equals(d)) { b.append("\n").append(x).append("\n"); d = x; }
            b.append(fmt(t, "h:mm a")).append(" - ");
            if ("check".equals(o.optString("kind"))) b.append("Ate: ").append(o.optString("ate")).append(" | Feel: ").append(o.optString("feel"))
                    .append(" | Energy ").append(o.optInt("energy")).append("/5 | Did: ").append(o.optString("did"))
                    .append(o.optInt("waste", -1) < 0 ? "" : " | Wasted time: " + wasted(o.optInt("waste")))
                    .append(o.optString("better").isEmpty() ? "" : " | Could be better: " + o.optString("better")).append("\n");
            else if ("day".equals(o.optString("kind"))) b.append("MY WHOLE DAY: ").append(o.optString("did")).append(" | Ate: ").append(o.optString("ate"))
                    .append(" | Energy for the day ").append(o.optInt("energy")).append("/5 | Final comments: ").append(o.optString("better")).append("\n");
            else b.append("note".equals(o.optString("kind")) ? "My note: " : "").append(o.optString("did")).append("\n");
        }
        StringBuilder h = new StringBuilder(), m = new StringBuilder();
        for (Logic.Food f : foods(c)) (f.have ? h : m).append(f.name).append(", ");
        b.append("\nAt home: ").append(h.length() == 0 ? "nothing ticked" : h.substring(0, h.length() - 2));
        b.append("\nMarket list: ").append(m.length() == 0 ? "empty" : m.substring(0, m.length() - 2));
        return b.toString();
    }

    static final String[] WASTE = {"No", "A little", "A lot"};
    static String wasted(int w) { return w < 0 || w > 2 ? "" : WASTE[w].toLowerCase(Locale.ROOT); }

    // ---- ringing ----
    public static boolean ringing(Context c) {
        SharedPreferences s = sp(c);
        if (!s.getBoolean("ringing", false)) return false;
        long closes = Logic.closesAt(s.getLong("ringStart", 0), end(c));
        if (System.currentTimeMillis() > closes) {
            s.edit().putBoolean("ringing", false).commit();
            draft(c).edit().clear().apply();
            add(c, closes, "missed", "", "", "Missed the day review", -1, "", 0);   // it only ever closes after the review
            return false;
        }
        return true;
    }
    public static void ring(Context c) {
        if (!ringing(c)) sp(c).edit().putBoolean("ringing", true).putLong("ringStart", System.currentTimeMillis()).putLong("snooze", 0).commit();
        c.startForegroundService(new Intent(c, RingService.class));
    }
    public static void stop(Context c) {
        sp(c).edit().putBoolean("ringing", false).commit();
        sp(c).edit().putLong("settled", System.currentTimeMillis()).commit();
        c.stopService(new Intent(c, RingService.class));
        c.getSystemService(AlarmManager.class).cancel(pending(c, 4, AlarmReceiver.REMIND));
        schedule(c);
    }
    /** Nobody answered: one short reminder in 10 minutes. The phone can sleep until then. */
    public static void remindLater(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        long t = SystemClock.elapsedRealtime() + 10 * 60000L;
        try { am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, t, pending(c, 4, AlarmReceiver.REMIND)); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, t, pending(c, 4, AlarmReceiver.REMIND)); }
    }
    /** Ring again if a check-in was missed because the phone was off or the app was killed. */
    public static void catchUp(Context c) {
        if (!on(c)) return;
        SharedPreferences s = sp(c);
        if (ringing(c)) { if (!RingService.alive) ring(c); return; }   // already ringing: don't light the screen up again
        if (Logic.overdue(System.currentTimeMillis(), start(c), end(c), s.getLong("settled", 0), s.getLong("snooze", 0))) ring(c);
    }
    public static int exit(Context c) { return Logic.exit(System.currentTimeMillis(), sp(c).getLong("exitAsked", 0)); }
    /** Settings pages that could stop the app are closed while it is on. */
    public static boolean guarded(Context c) { return on(c) && exit(c) != 2 && System.currentTimeMillis() > setupUntil; }
    public static int skipsLeft(Context c) {
        return day(System.currentTimeMillis()).equals(sp(c).getString("skDay", "")) ? Math.max(0, SKIPS - sp(c).getInt("skUsed", 0)) : SKIPS;
    }
    public static void skip(Context c) {
        boolean extra = skipsLeft(c) == 0;
        sp(c).edit().putString("skDay", day(System.currentTimeMillis())).putInt("skUsed", SKIPS - skipsLeft(c) + 1).commit();
        add(c, "skip", "", "", "Skipped: driving (held 20 seconds)", 0);
        draft(c).edit().clear().apply();
        stop(c);
    }
    public static int snoozesLeft(Context c) {
        return day(System.currentTimeMillis()).equals(sp(c).getString("snDay", "")) ? Math.max(0, SNOOZES - sp(c).getInt("snUsed", 0)) : SNOOZES;
    }
    public static void snooze(Context c) {
        int used = SNOOZES - snoozesLeft(c) + 1;
        sp(c).edit().putString("snDay", day(System.currentTimeMillis())).putInt("snUsed", used)
                .putLong("snooze", System.currentTimeMillis() + 15 * 60000L).commit();
        stop(c);
    }

    /** A real alarm one minute from now, to prove the phone lets the app ring. */
    public static void test(Context c) {
        sp(c).edit().putLong("snooze", System.currentTimeMillis() + 60000L).commit();
        schedule(c);
    }
    public static synchronized void removeNote(Context c, long t) {
        JSONArray a = log(c);
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("t") == t && "note".equals(o.optString("kind"))) a.remove(i);
        }
        sp(c).edit().putString("log", a.toString()).commit();
    }

    static PendingIntent fire(Context c) { return pending(c, 1, AlarmReceiver.FIRE); }
    static PendingIntent pending(Context c, int id, String action) {
        return PendingIntent.getBroadcast(c, id, new Intent(c, AlarmReceiver.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    public static long nextAt(Context c) { return Logic.next(System.currentTimeMillis(), start(c), end(c), sp(c).getLong("snooze", 0)); }
    public static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (!on(c)) { am.cancel(fire(c)); return; }
        long t = nextAt(c);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE)), fire(c));
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, fire(c)); }
    }
}
