package com.hamza.hourcheck;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class LogicTest {
    static long t(int d, int h, int m) { Calendar k = Calendar.getInstance(); k.clear(); k.set(2026, Calendar.DECEMBER, d, h, m); return k.getTimeInMillis(); }

    @Test public void tenWordsNeeded() {
        assertEquals("1 more word", Logic.problem("oats and", "calm and light", "finished client report", 0, "nothing", 4));
        assertNull(Logic.problem("oats and milk", "calm and light", "finished client report", 0, "nothing", 4));
        assertNotNull(Logic.problem("a a a a", "a a a", "a a a", 0, "a", 4));
        assertNotNull(Logic.problem("", "calm calm calm calm calm", "did one two three four five", 0, "nothing", 4));
        assertNotNull(Logic.problem("oats and milk", "calm and light", "finished one client report", 0, "nothing", 0));
    }
    @Test public void wastedTimeNeedsAnAnswer() {
        assertEquals("Tap if you wasted time", Logic.problem("oats and milk", "calm and light", "finished one client report", -1, "nothing", 4));
        assertEquals("Write how it could be better", Logic.problem("oats and milk", "calm and light", "finished one client report", 0, "", 4));
        assertNotNull(Logic.problem("oats and milk", "calm and light", "finished one client report", 2, "nothing", 4));
        assertNull(Logic.problem("oats and milk", "calm and light", "finished one client report", 2, "keep phone away", 4));
    }
    @Test public void dayReview() {
        String d = "client work until two then a call and family time";
        assertNull(Logic.dayProblem("chicken", d, "less phone tomorrow", 4));
        assertNotNull(Logic.dayProblem("", d, "less phone tomorrow", 4));
        assertEquals("Your day: 8 more words", Logic.dayProblem("chicken", "client work", "less phone tomorrow", 4));
        assertNotNull(Logic.dayProblem("chicken", d, "ok", 4)); assertNotNull(Logic.dayProblem("chicken", d, "less phone tomorrow", 0));
        assertFalse(Logic.isReview(t(18, 21, 59), 22)); assertTrue(Logic.isReview(t(18, 22, 0), 22)); assertFalse(Logic.isReview(t(19, 9, 0), 22));
        assertEquals(0, Logic.words(" . , !! "));
        assertEquals(3, Logic.words("میں نے کھایا"));
    }
    @Test public void everyTwoHoursFromTen() {
        assertEquals(Arrays.asList(10, 12, 14, 16, 18, 20, 22), Logic.slots(10, 22));
        assertEquals(Arrays.asList(9, 11, 13, 15, 17, 19, 22), Logic.slots(9, 22));   // never an hour apart
        assertEquals(Arrays.asList(22), Logic.slots(21, 22));
        assertEquals(t(18, 10, 0), Logic.next(t(18, 0, 15), 10, 22, 0));
        assertEquals(t(18, 12, 0), Logic.next(t(18, 10, 0), 10, 22, 0));
        assertEquals(t(18, 14, 0), Logic.next(t(18, 12, 1), 10, 22, 0));
        assertEquals(t(18, 22, 0), Logic.next(t(18, 20, 30), 10, 22, 0));
        assertEquals(t(19, 10, 0), Logic.next(t(18, 22, 0), 10, 22, 0));
    }
    @Test public void snooze() {
        assertEquals(t(18, 9, 16), Logic.next(t(18, 9, 1), 8, 22, t(18, 9, 16)));
        assertEquals(t(18, 22, 20), Logic.next(t(18, 22, 5), 8, 22, t(18, 22, 20)));
        assertEquals(t(18, 10, 0), Logic.next(t(18, 9, 30), 8, 22, t(18, 9, 16)));
        assertEquals(t(18, 10, 31), Logic.next(t(18, 10, 30), 10, 22, t(18, 10, 31)));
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
    @Test public void missedWhilePhoneWasOff() {
        assertTrue(Logic.overdue(t(18, 12, 20), 10, 22, t(18, 10, 5), 0));
        assertFalse(Logic.overdue(t(18, 11, 20), 10, 22, t(18, 10, 5), 0));
        assertFalse(Logic.overdue(t(18, 9, 30), 10, 22, t(17, 22, 5), 0));
        assertTrue(Logic.overdue(t(18, 22, 5), 10, 22, t(18, 20, 5), 0));
        assertFalse(Logic.overdue(t(18, 23, 5), 10, 22, t(18, 20, 5), 0));
        assertFalse(Logic.overdue(t(18, 11, 10), 8, 22, t(18, 11, 2), t(18, 11, 17)));
        assertTrue(Logic.overdue(t(18, 11, 18), 8, 22, t(18, 11, 2), t(18, 11, 17)));
    }
    @Test public void turningOffTakesADay() {
        long a = t(18, 11, 0);
        assertEquals(0, Logic.exit(a, 0)); assertEquals(1, Logic.exit(a + 1, a));
        assertEquals(1, Logic.exit(t(19, 10, 59), a)); assertEquals(2, Logic.exit(t(19, 11, 0), a)); assertEquals(0, Logic.exit(t(19, 13, 0), a));
    }
    @Test public void cheatsAreCaught() {
        assertNotNull(Logic.problem("food food food food", "good good good good", "work work work work", 0, "nothing", 3));
        assertTrue(Logic.repeated("oats", "fine", "Sent the report!", "eggs", "ok", "sent  the report!"));
        assertFalse(Logic.repeated("oats", "fine", "sent the report", "oats", "fine", "called a client"));
        assertTrue(Logic.isEscapePage("app info\nhour check\nuninstall\nforce stop"));
        assertTrue(Logic.isEscapePage("use 24-hour format"));
        assertFalse(Logic.isEscapePage("app info\ncalculator\nuninstall\nforce stop"));
        assertFalse(Logic.isEscapePage("do you want to update this app?\nhour check\nupdate"));
    }
    @Test public void autoStartOnlyWhereNeeded() {
        assertTrue(Logic.needsAutoStart("INFINIX MOBILITY LIMITED"));
        assertFalse(Logic.needsAutoStart("Google"));
    }
}
