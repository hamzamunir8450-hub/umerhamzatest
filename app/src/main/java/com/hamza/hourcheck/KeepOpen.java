package com.hamza.hourcheck;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.os.Build;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.view.accessibility.AccessibilityEvent;

/** Only while a check-in waits: if another app opens, bring the questions back. Calls and the power menu are left alone. */
public class KeepOpen extends AccessibilityService {
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null || !P.ringing(this) || RingService.onCall(this)) return;
        String p = e.getPackageName().toString();
        if (p.equals(getPackageName()) || p.equals("android") || p.contains("permissioncontroller") || isPhone(p) || isKeyboard(p)) return;
        if (p.equals("com.android.systemui")) {
            if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            return;
        }
        try {
            startActivity(new Intent(this, CheckActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (Exception x) { }
    }
    boolean isKeyboard(String p) {
        String k = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return k != null && k.startsWith(p + "/");
    }
    boolean isPhone(String p) {
        TelecomManager t = getSystemService(TelecomManager.class);
        return p.contains("incallui") || p.contains("telecom") || p.contains("emergency") || p.equals("com.android.phone")
                || (t != null && p.equals(t.getDefaultDialerPackage()) && System.currentTimeMillis() < P.callUntil);
    }
    @Override public void onInterrupt() { }
}
