package com.hamza.hourcheck;

import android.content.*;

public class AlarmReceiver extends BroadcastReceiver {
    public static final String FIRE = "com.hamza.hourcheck.FIRE", REMIND = "com.hamza.hourcheck.REMIND";
    @Override public void onReceive(Context c, Intent i) {
        if (REMIND.equals(i.getAction())) {
            if (P.on(c) && P.ringing(c)) c.startForegroundService(new Intent(c, RingService.class).setAction(REMIND));
            else c.stopService(new Intent(c, RingService.class));   // answered, or closed for the night
            return;
        }
        if (P.on(c) && (FIRE.equals(i.getAction()) || P.ringing(c))) P.ring(c); // after a restart an unanswered check-in comes back
        else P.catchUp(c);
        P.schedule(c);
    }
}
