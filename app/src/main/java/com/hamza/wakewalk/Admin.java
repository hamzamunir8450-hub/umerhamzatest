package com.hamza.wakewalk;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/** Uninstall protection: Android won't uninstall an active device admin app. */
public class Admin extends DeviceAdminReceiver {
    public static ComponentName cn(Context c) { return new ComponentName(c, Admin.class); }

    public static boolean on(Context c) {
        return c.getSystemService(DevicePolicyManager.class).isAdminActive(cn(c));
    }

    @Override
    public CharSequence onDisableRequested(Context c, Intent i) {
        if (P.ringing(c)) {
            try { c.getSystemService(DevicePolicyManager.class).lockNow(); } catch (Exception e) { }
            return "Alarm is ringing! Finish the task first.";
        }
        return "Turning this off lets the app be uninstalled. Your alarm will not be protected.";
    }
}
