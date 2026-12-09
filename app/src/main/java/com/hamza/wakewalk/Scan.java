package com.hamza.wakewalk;

import android.os.Bundle;
import com.journeyapps.barcodescanner.CaptureActivity;

/** Barcode scanner that also works on the lock screen. */
public class Scan extends CaptureActivity {
    @Override
    protected void onCreate(Bundle b) {
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        super.onCreate(b);
    }
}
