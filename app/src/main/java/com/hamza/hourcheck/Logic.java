package com.hamza.hourcheck;

import java.util.*;

/** Plain rules with no Android code, so they can be unit tested. */
public class Logic {
    public static final int MIN_WORDS = 10;
    public static final String[] GROUPS = {"Protein", "Salad & veg", "Slow carbs", "Dairy", "Nuts", "Fruit", "Other"};
    /** Rough times per day for each group ("Other" is never suggested). */
    static final int[] TARGET = {3, 2, 2, 1, 1, 1, 0};

    public static class Food {
        public String name; public int group; public boolean have;
        public Food(String n, int g, boolean h) { name = n; group = g; have = h; }
    }

    static List<String> wordList(String s) {
        List<String> out = new ArrayList<>();
        for (String w : s.trim().toLowerCase(Locale.ROOT).split("\\s+"))
            if (w.codePoints().anyMatch(Character::isLetterOrDigit)) out.add(w);
        return out;
    }
    public static int words(String s) { return wordList(s).size(); }

    /** Null when the answer is good enough, otherwise what is still missing. waste: -1 = not tapped, 0 = no, 1 = a little, 2 = a lot. */
    public static String problem(String ate, String feel, String did, int waste, String better, int energy) {
        if (words(ate) == 0) return "Write what you ate (or \"nothing\")";
        if (words(feel) == 0) return "Write how you feel";
        if (words(did) == 0) return "Write what you did";
        if (waste < 0) return "Tap if you wasted time";
        if (words(better) == 0) return "Write how it could be better";
        List<String> all = wordList(ate + " " + feel + " " + did + " " + better);
        if (all.size() < MIN_WORDS) return (MIN_WORDS - all.size()) + " more word" + (MIN_WORDS - all.size() == 1 ? "" : "s");
        if (new HashSet<>(all).size() < 8) return "Use different words, not the same ones again";
        if (words(did) < 3) return "Say a little more about what you did";
        if (waste > 0 && words(better) < 3) return "You wasted time. Say a little more about what to change";
        if (energy < 1) return "Tap your energy, 1 to 5";
        return null;
    }
    /** The same for the whole-day review. */
    public static String dayProblem(String ate, String day, String comments, int energy) {
        if (words(ate) == 0) return "Write what you ate (or \"nothing\")";
        List<String> all = wordList(day);
        if (all.size() < MIN_WORDS) return "Your day: " + (MIN_WORDS - all.size()) + " more word" + (MIN_WORDS - all.size() == 1 ? "" : "s");
        if (new HashSet<>(all).size() < 8) return "Use different words, not the same ones again";
        if (words(comments) < 3) return "Write your final comments (3 words or more)";
        if (energy < 1) return "Tap your energy, 1 to 5";
        return null;
    }

    static long at(long base, int hour) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(base);
        k.set(Calendar.HOUR_OF_DAY, hour); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** Check-in hours: every 2 hours from the first one, then the whole-day review. Never less than 2 hours apart. */
    public static List<Integer> slots(int first, int review) {
        List<Integer> l = new ArrayList<>();
        for (int h = first; h + 2 <= review; h += 2) l.add(h);
        l.add(review);
        return l;
    }
    /** From the review hour until it closes, the whole-day questions are asked. */
    public static boolean isReview(long now, int review) { return now >= at(now, review); }

    /** Next check-in, or an earlier snooze. */
    public static long next(long now, int start, int end, long snooze) {
        long n = 0;
        for (int h : slots(start, end)) if (n == 0 && at(now, h) > now) n = at(now, h);
        if (n == 0) {
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(now); k.add(Calendar.DAY_OF_YEAR, 1);
            n = at(k.getTimeInMillis(), slots(start, end).get(0));
        }
        return snooze > now && snooze < n ? snooze : n;
    }

    /** The last check-in that should have rung today, or 0 if none yet. */
    public static long previous(long now, int start, int end) {
        long p = 0;
        for (int h : slots(start, end)) if (at(now, h) <= now) p = at(now, h);
        return p;
    }
    /** True when a check-in was due but never shown (phone was off, app was killed). */
    public static boolean overdue(long now, int start, int end, long settled, long snooze) {
        if (snooze > now) return false;
        long p = previous(now, start, end);
        if (p == 0 || now >= at(now, end) + 3600000L) return false;
        return p > settled || (snooze > settled && snooze <= now);
    }
    /** Turning off: 0 = not asked, 1 = waiting 24 hours, 2 = may turn off now (for 2 hours). */
    public static int exit(long now, long asked) {
        if (asked == 0 || now < asked || now >= asked + 26 * 3600000L) return 0;
        return now < asked + 24 * 3600000L ? 1 : 2;
    }
    public static boolean needsAutoStart(String maker) {
        return Arrays.asList("infinix", "tecno", "itel", "transsion", "xiaomi", "redmi", "oppo", "realme", "vivo", "huawei", "honor").stream()
                .anyMatch(maker.toLowerCase(Locale.ROOT)::contains);
    }
    static String norm(String s) { return String.join(" ", wordList(s)); }
    /** The same "what I did" or the same whole answer as last time is not accepted. */
    public static boolean repeated(String ate, String feel, String did, String a0, String f0, String d0) {
        return !norm(did).isEmpty() && norm(did).equals(norm(d0));
    }
    /** Settings pages that could switch the app off. The text is the page's own words, lower case. */
    public static boolean isEscapePage(String page) {
        if (page.contains("24-hour format")) return true;                 // changing the clock
        if (!page.contains("hour check")) return false;
        for (String w : new String[]{"force stop", "uninstall", "clear storage", "clear data", "clear all data", "deactivate", "remove work",
                "use hour check lock", "hour check lock shortcut", "stop hour check", "turn off hour check", "display over other apps", "appear on top"})
            if (page.contains(w)) return true;
        return false;
    }

    /** An unanswered check-in closes one hour after the last one, so it never rings through the night. */
    public static long closesAt(long ringStart, int end) {
        return Math.max(at(ringStart, end) + 3600000L, ringStart + 15 * 60000L);
    }

    public static boolean mentions(String text, String food) {
        String t = " " + String.join(" ", text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}\\p{M}]+")) + " ";
        String f = String.join(" ", food.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}\\p{M}]+")).trim();
        if (f.isEmpty()) return false;
        if (t.contains(" " + f + " ") || t.contains(" " + f + "s ")) return true;
        return f.length() > 3 && f.endsWith("s") && t.contains(" " + f.substring(0, f.length() - 1) + " ");
    }

    /** Next healthy food that is at home: the group you are most behind on, never the group you just ate. */
    public static Food suggest(List<Food> foods, List<String> eatenToday) {
        int[] count = new int[GROUPS.length];
        int lastGroup = -1;
        Map<String, Integer> times = new HashMap<>();
        for (String e : eatenToday) for (Food f : foods) if (f.name.equalsIgnoreCase(e)) {
            count[f.group]++; lastGroup = f.group;
            times.merge(f.name, 1, Integer::sum);
        }
        Food best = null; double bestScore = 0;
        for (Food f : foods) {
            if (!f.have || TARGET[f.group] == 0 || f.group == lastGroup) continue;
            double need = (TARGET[f.group] - count[f.group]) / (double) TARGET[f.group];
            if (need <= 0) continue;
            double score = need * 10 + TARGET[f.group] - times.getOrDefault(f.name, 0) * 5;
            if (best == null || score > bestScore) { best = f; bestScore = score; }
        }
        return best;
    }
}
