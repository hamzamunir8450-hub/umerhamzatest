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

    /** Null when the answer is good enough, otherwise what is still missing. */
    public static String problem(String ate, String feel, String did, int energy) {
        if (words(ate) == 0) return "Write what you ate (or \"nothing\")";
        if (words(feel) == 0) return "Write how you feel";
        if (words(did) == 0) return "Write what you did";
        List<String> all = wordList(ate + " " + feel + " " + did);
        if (all.size() < MIN_WORDS) return (MIN_WORDS - all.size()) + " more word" + (MIN_WORDS - all.size() == 1 ? "" : "s");
        if (new HashSet<>(all).size() < MIN_WORDS / 2) return "Please write real words";
        if (energy < 1) return "Tap your energy, 1 to 5";
        return null;
    }

    static long at(long base, int hour) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(base);
        k.set(Calendar.HOUR_OF_DAY, hour); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    /** Next check-in: every full hour from start to end (both included), or an earlier snooze. */
    public static long next(long now, int start, int end, long snooze) {
        long n = 0;
        for (int h = start; h <= end && n == 0; h++) if (at(now, h) > now) n = at(now, h);
        if (n == 0) {
            Calendar k = Calendar.getInstance();
            k.setTimeInMillis(now); k.add(Calendar.DAY_OF_YEAR, 1);
            n = at(k.getTimeInMillis(), start);
        }
        return snooze > now && snooze < n ? snooze : n;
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
