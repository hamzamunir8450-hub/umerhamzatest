package com.hamza.hourcheck;

import android.content.*;

public class AlarmReceiver extends BroadcastReceiver {
    public static final String FIRE = "com.hamza.hourcheck.FIRE";
    @Override public void onReceive(Context c, Intent i) {
        if (P.on(c) && (FIRE.equals(i.getAction()) || P.ringing(c))) P.ring(c); // after a restart an unanswered check-in comes back
        else P.catchUp(c);
        P.schedule(c);
    }
}
