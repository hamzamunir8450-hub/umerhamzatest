package com.hamza.hourcheck;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class LogicTest {
    static long t(int d, int h, int m) { Calendar k = Calendar.getInstance(); k.clear(); k.set(2026, Calendar.DECEMBER, d, h, m); return k.getTimeInMillis(); }

    @Test public void tenWordsNeeded() {
        assertEquals("1 more word", Logic.problem("oats and milk", "calm and light", "finished client report", 4));
        assertNull(Logic.problem("oats and milk", "calm and light", "finished one client report", 4));
        assertNotNull(Logic.problem("a a a a", "a a a", "a a a", 4));
        assertNotNull(Logic.problem("", "calm calm calm calm calm", "did one two three four five", 4));
        assertNotNull(Logic.problem("oats and milk", "calm and light", "finished one client report", 0));
        assertEquals(0, Logic.words(" . , !! "));
        assertEquals(3, Logic.words("میں نے کھایا"));
    }
    @Test public void hourlyFromEightToTen() {
        assertEquals(t(18, 8, 0), Logic.next(t(18, 0, 15), 8, 22, 0));
        assertEquals(t(18, 9, 0), Logic.next(t(18, 8, 0), 8, 22, 0));
        assertEquals(t(18, 22, 0), Logic.next(t(18, 21, 30), 8, 22, 0));
        assertEquals(t(19, 8, 0), Logic.next(t(18, 22, 0), 8, 22, 0));
    }
    @Test public void snooze() {
        assertEquals(t(18, 9, 16), Logic.next(t(18, 9, 1), 8, 22, t(18, 9, 16)));
        assertEquals(t(18, 22, 20), Logic.next(t(18, 22, 5), 8, 22, t(18, 22, 20)));
        assertEquals(t(18, 10, 0), Logic.next(t(18, 9, 30), 8, 22, t(18, 9, 16)));
    }
    @Test public void neverRingsThroughTheNight() {
        assertEquals(t(18, 23, 0), Logic.closesAt(t(18, 9, 0), 22));
        assertEquals(t(18, 23, 10), Logic.closesAt(t(18, 22, 55), 22));
    }
    @Test public void nextFoodIsAtHomeAndDifferent() {
        List<Logic.Food> f = new ArrayList<>();
        f.add(new Logic.Food("Oats", 2, true)); f.add(new Logic.Food("Chicken", 0, true));
        f.add(new Logic.Food("Fish", 0, false)); f.add(new Logic.Food("Yogurt", 3, true));
        assertEquals("Chicken", Logic.suggest(f, Arrays.asList("Oats")).name);
        assertEquals("Oats", Logic.suggest(f, Arrays.asList("Chicken")).name);
        assertNotEquals("Chicken", Logic.suggest(f, Arrays.asList("Oats", "Chicken")).name);
        f.get(0).have = f.get(1).have = f.get(3).have = false;
        assertNull(Logic.suggest(f, new ArrayList<>()));
    }
    @Test public void findsFoodInText() {
        assertTrue(Logic.mentions("had some oats, with milk", "Oats"));
        assertTrue(Logic.mentions("2 egg and tea", "Eggs"));
        assertFalse(Logic.mentions("goats", "Oats"));
        assertTrue(Logic.mentions("one whole-wheat roti", "Whole wheat roti"));
    }
}
