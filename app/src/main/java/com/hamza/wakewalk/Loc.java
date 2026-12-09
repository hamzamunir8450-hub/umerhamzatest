package com.hamza.wakewalk;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.util.function.Consumer;

/** Gets the current location once (falls back to the last known one). */
public class Loc {
    @SuppressLint("MissingPermission")
    public static void get(Context c, Consumer<Location> cb) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        Location lastGps = null, lastNet = null;
        try { lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER); } catch (Exception e) { }
        try { lastNet = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER); } catch (Exception e) { }
        final Location fallback = lastGps != null ? lastGps : lastNet;

        String prov = null;
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) prov = LocationManager.GPS_PROVIDER;
        else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) prov = LocationManager.NETWORK_PROVIDER;
        if (prov == null) { cb.accept(fallback); return; }

        final boolean[] done = {false};
        Handler h = new Handler(Looper.getMainLooper());
        Consumer<Location> once = l -> {
            if (done[0]) return;
            done[0] = true;
            cb.accept(l != null ? l : fallback);
        };
        h.postDelayed(() -> once.accept(null), 20000); // give up after 20 s

        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(prov, null, c.getMainExecutor(), once);
            } else {
                lm.requestSingleUpdate(prov, new LocationListener() {
                    public void onLocationChanged(Location l) { once.accept(l); }
                }, Looper.getMainLooper());
            }
        } catch (Exception e) {
            once.accept(null);
        }
    }
}
