package com.hamza.wakewalk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires the alarm, and after a restart makes an unfinished alarm ring again. */
public class AlarmReceiver extends BroadcastReceiver {
    public static final String FIRE = "com.hamza.wakewalk.FIRE";

    @Override
    public void onReceive(Context c, Intent i) {
        if (FIRE.equals(i.getAction())) {
            P.startRinging(c);
        } else if (P.ringing(c)) {
            // Phone was turned off / restarted while ringing: ring again.
            P.startRinging(c);
        }
        P.schedule(c);
    }
}
