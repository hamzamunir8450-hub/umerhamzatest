package com.hamza.hourcheck;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** Small helpers so both screens look the same. */
class Ui {
    static final int GREEN = 0xFF1F6F54, MINT = 0xFFDDEFE6, BG = 0xFFF4F8F5, INK = 0xFF1D2B25, GREY = 0xFF5C6B64;
    static int dp(Activity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }
    static GradientDrawable round(Activity a, int color, int r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(a, r)); return g;
    }
    static TextView text(Activity a, String s, int size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }
    static Button button(Activity a, String s, boolean main, View.OnClickListener c) {
        Button b = new Button(a);
        b.setText(s); b.setAllCaps(false); b.setTextSize(16); b.setStateListAnimator(null);
        b.setTextColor(main ? Color.WHITE : GREEN);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33000000), round(a, main ? GREEN : MINT, 14), null));
        b.setMinHeight(dp(a, 50)); b.setPadding(dp(a, 14), dp(a, 8), dp(a, 14), dp(a, 8));
        b.setOnClickListener(c);
        return b;
    }
    static EditText input(Activity a, String hint) {
        EditText e = new EditText(a);
        e.setHint(hint); e.setTextSize(16); e.setTextColor(INK); e.setHintTextColor(0xFF7A8A82);
        GradientDrawable g = round(a, Color.WHITE, 12); g.setStroke(dp(a, 1), 0xFFC6D6CE);
        e.setBackground(g); e.setPadding(dp(a, 12), dp(a, 10), dp(a, 12), dp(a, 10));
        return e;
    }
    static LinearLayout.LayoutParams lp(Activity a, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(a, top); return l;
    }
    static LinearLayout card(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(a, Color.WHITE, 16)); l.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 14));
        return l;
    }
    /** Keeps content clear of the status bar, navigation bar and keyboard. */
    static void insets(View v) { v.setFitsSystemWindows(true); }
}
