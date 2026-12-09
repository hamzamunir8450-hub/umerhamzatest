package com.hamza.wakewalk;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/**
 * Only while the alarm rings: when the power-off menu (or any other app, settings,
 * notification shade) opens, close it and bring the alarm screen back.
 */
public class PowerBlock extends AccessibilityService {
    final Handler h = new Handler(Looper.getMainLooper());

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!P.ringing(this)) return;
        CharSequence pk = e.getPackageName();
        if (pk == null) return;
        String p = pk.toString();
        if (p.equals(getPackageName()) || p.contains("permissioncontroller")
                || p.contains("inputmethod") || p.contains("keyboard")) return;

        performGlobalAction(GLOBAL_ACTION_BACK);
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        h.postDelayed(() -> {
            try {
                startActivity(new Intent(this, AlarmActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            } catch (Exception x) { }
        }, 250);
    }

    @Override public void onInterrupt() { }
}
