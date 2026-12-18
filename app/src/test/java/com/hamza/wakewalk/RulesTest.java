package com.hamza.wakewalk;

import static org.junit.Assert.*;
import org.junit.Test;

public class RulesTest {
    @Test public void turningOffTakesADay() {
        long a = 1000000000L, h = 3600000L;
        assertEquals(0, Rules.exit(a, 0));
        assertEquals(1, Rules.exit(a + 23 * h, a));
        assertEquals(2, Rules.exit(a + 24 * h, a));
        assertEquals(0, Rules.exit(a + 27 * h, a));
        assertEquals(0, Rules.exit(a - 1, a));          // clock moved back: no shortcut
    }
    @Test public void laterTimeWaits() {
        assertTrue(Rules.laterTime(8, 0, 9, 0));
        assertTrue(Rules.laterTime(8, 0, 8, 1));
        assertFalse(Rules.laterTime(8, 0, 7, 30));
        assertFalse(Rules.laterTime(8, 0, 8, 0));
    }
    @Test public void fakeOrOldLocationIsRefused() {
        long now = 5000000000L;
        assertTrue(Rules.trustLocation(false, now - 30000, now));
        assertFalse(Rules.trustLocation(true, now - 30000, now));
        assertFalse(Rules.trustLocation(false, now - 3600000, now));   // yesterday's trip
    }
    @Test public void escapePages() {
        assertTrue(Rules.isEscapePage("app info\nwakewalk alarm\nuninstall\nforce stop"));
        assertTrue(Rules.isEscapePage("use wakewalk power-off block"));
        assertTrue(Rules.isEscapePage("use 24-hour format"));
        assertTrue(Rules.isEscapePage("wakewalk alarm\ndeactivate this device admin app"));
        assertFalse(Rules.isEscapePage("app info\ncalculator\nuninstall\nforce stop"));
        assertFalse(Rules.isEscapePage("wifi\nbluetooth"));
    }
    @Test public void callsAlwaysWork() {
        assertTrue(Rules.isPhoneApp("com.android.incallui", "x", false));
        assertTrue(Rules.isPhoneApp("com.android.emergency", "x", false));
        assertTrue(Rules.isPhoneApp("com.google.android.dialer", "com.google.android.dialer", true));
        assertFalse(Rules.isPhoneApp("com.google.android.dialer", "com.google.android.dialer", false));
        assertFalse(Rules.isPhoneApp("com.whatsapp", "x", true));
    }
}
