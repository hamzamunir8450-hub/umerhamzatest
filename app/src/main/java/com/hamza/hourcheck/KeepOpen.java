package com.hamza.hourcheck;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.view.accessibility.*;
import java.util.Locale;

/**
 * 1. While a check-in waits: if another app opens, bring the questions back. Calls and the power menu are left alone.
 * 2. While check-ins are on: close the few Settings pages that would switch this app off.
 */
public class KeepOpen extends AccessibilityService {
    final Handler h = new Handler(Looper.getMainLooper());
    long checked, looked;

    @Override protected void onServiceConnected() { P.catchUp(this); P.schedule(this); } // runs right after a restart

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        String p = e.getPackageName().toString();
        long now = SystemClock.elapsedRealtime();
        if (now - checked > 20000) { checked = now; P.catchUp(this); }   // watchdog: a lost alarm still rings
        boolean opened = e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (canStopUs(p) && P.guarded(this)) {
            if (opened) { look(); h.postDelayed(this::look, 350); h.postDelayed(this::look, 1000); }
            else if (now - looked > 300) look();
        }
        if (!opened || !P.ringing(this)) return;
        if (p.equals(getPackageName()) || p.equals("android") || p.contains("permissioncontroller") || isPhone(p) || isKeyboard(p)) return;
        if (RingService.onCall(this) && !RingService.dialing()) return;     // a real call: leave the phone alone
        if (p.equals("com.android.systemui")) {
            if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            else sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
            return;
        }
        P.callUntil = 0;                                                    // "Make a call" is only for the phone app
        try {
            startActivity(new Intent(this, CheckActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (Exception x) { }
    }

    static boolean canStopUs(String p) {
        for (String s : new String[]{"settings", "packageinstaller", "phonemaster", "securitycenter", "systemmanager"}) if (p.contains(s)) return true;
        return false;
    }
    void look() {
        looked = SystemClock.elapsedRealtime();
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null || !canStopUs(r.getPackageName().toString()) || !P.guarded(this)) return;
        StringBuilder b = new StringBuilder();
        read(r, b, 0);
        if (!Logic.isEscapePage(b.toString().toLowerCase(Locale.ROOT))) return;
        performGlobalAction(GLOBAL_ACTION_HOME);
        android.widget.Toast.makeText(this, "Hour Check is on. To stop it, open the app and ask to turn off.", android.widget.Toast.LENGTH_LONG).show();
    }
    void read(AccessibilityNodeInfo n, StringBuilder b, int depth) {
        if (n == null || depth > 40 || b.length() > 20000) return;
        if (n.getText() != null) b.append(n.getText()).append('\n');
        if (n.getContentDescription() != null) b.append(n.getContentDescription()).append('\n');
        for (int i = 0; i < n.getChildCount(); i++) read(n.getChild(i), b, depth + 1);
    }
    boolean isKeyboard(String p) {
        String k = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return k != null && k.startsWith(p + "/");
    }
    boolean isPhone(String p) {
        TelecomManager t = getSystemService(TelecomManager.class);
        return p.contains("incallui") || p.contains("telecom") || p.contains("emergency") || p.equals("com.android.phone")
                || (RingService.dialing() && (p.contains("contacts") || p.contains("dialer") || (t != null && p.equals(t.getDefaultDialerPackage()))));
    }
    @Override public void onInterrupt() { }
}
