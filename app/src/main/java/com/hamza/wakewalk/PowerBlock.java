package com.hamza.wakewalk;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.*;
import android.telecom.TelecomManager;
import android.view.accessibility.*;
import java.util.Locale;

/**
 * 1. While the alarm rings: close the power-off menu and every other app, and bring the alarm back.
 *    Phone calls and emergency calls always work.
 * 2. At all other times: close the few Settings pages that would switch WakeWalk off
 *    (uninstall, force stop, this lock, the clock). Turning off is done inside the app, with a 24-hour wait.
 */
public class PowerBlock extends AccessibilityService {
    final Handler h = new Handler(Looper.getMainLooper());
    long looked;

    @Override protected void onServiceConnected() { if (P.ringing(this)) P.startRinging(this); P.schedule(this); }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        String p = e.getPackageName().toString();
        boolean opened = e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;

        if (!P.ringing(this)) {
            if (settingsApp(p) && P.guarded(this)) {
                long now = SystemClock.elapsedRealtime();
                if (opened) { look(); h.postDelayed(this::look, 350); h.postDelayed(this::look, 1000); }
                else if (now - looked > 300) look();
            }
            return;
        }
        if (!opened) return;
        if (P.onCall(this)) return;                                       // a real call: leave the phone alone
        TelecomManager t = getSystemService(TelecomManager.class);
        if (p.equals(getPackageName()) || p.contains("permissioncontroller") || p.contains("inputmethod") || p.contains("keyboard")
                || Rules.isPhoneApp(p, t == null ? "" : String.valueOf(t.getDefaultDialerPackage()), P.dialing())) return;
        P.callUntil = 0;
        performGlobalAction(GLOBAL_ACTION_BACK);
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        h.postDelayed(() -> {
            try {
                startActivity(new Intent(this, AlarmActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            } catch (Exception x) { }
        }, 250);
    }

    static boolean settingsApp(String p) {
        for (String s : new String[]{"settings", "packageinstaller", "phonemaster", "securitycenter", "systemmanager", "deskclock"}) if (p.contains(s)) return true;
        return false;
    }
    void look() {
        looked = SystemClock.elapsedRealtime();
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null || !settingsApp(r.getPackageName().toString()) || !P.guarded(this)) return;
        StringBuilder b = new StringBuilder();
        read(r, b, 0);
        if (!Rules.isEscapePage(b.toString().toLowerCase(Locale.ROOT))) return;
        performGlobalAction(GLOBAL_ACTION_HOME);
        android.widget.Toast.makeText(this, "WakeWalk is protected. To turn it off, open WakeWalk and ask to turn off (24-hour wait).", android.widget.Toast.LENGTH_LONG).show();
    }
    void read(AccessibilityNodeInfo n, StringBuilder b, int depth) {
        if (n == null || depth > 40 || b.length() > 20000) return;
        if (n.getText() != null) b.append(n.getText()).append('\n');
        if (n.getContentDescription() != null) b.append(n.getContentDescription()).append('\n');
        for (int i = 0; i < n.getChildCount(); i++) read(n.getChild(i), b, depth + 1);
    }

    @Override public void onInterrupt() { }
}
