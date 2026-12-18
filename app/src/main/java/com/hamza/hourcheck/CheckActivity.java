package com.hamza.hourcheck;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** The question screen. It stays until it is answered, delayed or skipped. */
public class CheckActivity extends Activity {
    final EditText[] box = new EditText[3];
    final Button[] en = new Button[5];
    Button save, speak; TextView status;
    int energy; SpeechRecognizer sr; org.json.JSONObject last;
    final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true); setTurnScreenOn(true);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> { });
        if (!P.ringing(this)) { finish(); return; }
        for (org.json.JSONObject o : P.since(this, P.dayStart(1))) if ("check".equals(o.optString("kind"))) last = o;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 24));
        l.addView(Ui.text(this, "Pause. How was the last hour?", 24, Ui.INK, true));
        l.addView(Ui.text(this, "Answer in at least " + Logic.MIN_WORDS + " words in total.", 15, Ui.GREY, false), Ui.lp(this, 4));

        String[] q = {"What did you eat or drink?", "How do you feel after it?", "What did you do this hour?"};
        String[] hint = {"e.g. oats with milk, or nothing", "e.g. calm and light, or sleepy", "e.g. finished one client report"};
        for (int i = 0; i < 3; i++) {
            l.addView(Ui.text(this, q[i], 16, Ui.INK, true), Ui.lp(this, 16));
            if (i == 0) l.addView(chips(), Ui.lp(this, 6));
            box[i] = Ui.input(this, hint[i]);
            box[i].setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            box[i].setText(P.sp(this).getString("draft" + i, ""));
            final int k = i;
            box[i].addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
                public void onTextChanged(CharSequence s, int a, int c, int d) { }
                public void afterTextChanged(Editable s) {
                    P.typedAt = System.currentTimeMillis();
                    P.sp(CheckActivity.this).edit().putString("draft" + k, s.toString()).apply();
                    refresh();
                }
            });
            l.addView(box[i], Ui.lp(this, 6));
        }
        l.addView(Ui.text(this, "Energy now (1 = crash, 5 = great)", 16, Ui.INK, true), Ui.lp(this, 16));
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < 5; i++) {
            final int v = i + 1;
            en[i] = Ui.button(this, "" + v, false, x -> { energy = v; P.typedAt = System.currentTimeMillis(); refresh(); });
            en[i].setContentDescription("Energy " + v);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.rightMargin = i < 4 ? Ui.dp(this, 8) : 0;
            row.addView(en[i], p);
        }
        l.addView(row, Ui.lp(this, 6));
        status = Ui.text(this, "", 15, Ui.GREY, false);
        l.addView(status, Ui.lp(this, 14));
        save = Ui.button(this, "Save and unlock", true, v -> save());
        l.addView(save, Ui.lp(this, 6));
        speak = Ui.button(this, "Speak into the selected box", false, v -> speak());
        l.addView(speak, Ui.lp(this, 10));
        l.addView(Ui.button(this, "Emergency call", false, v -> call()), Ui.lp(this, 10));
        // No delays and no free skips. Driving is the only exception, because nobody should type while driving:
        // it needs a 20-second hold and it shows in the review.
        Button skip = Ui.button(this, "Driving: hold 20 seconds", false, null);
        skip.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                h.postDelayed(slowSkip, 20000); skip.setText("Keep holding...");
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                h.removeCallbacks(slowSkip); skip.setText("Driving: hold 20 seconds");
            }
            return true;
        });
        l.addView(skip, Ui.lp(this, 10));

        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BG); s.setFillViewport(true); Ui.insets(s); s.addView(l);
        setContentView(s);
        refresh();
    }

    final Runnable slowSkip = () -> { P.skip(this); done(null); };

    /** Foods at home: tap to add to the answer. */
    View chips() {
        LinearLayout r = new LinearLayout(this);
        for (Logic.Food f : P.foods(this)) if (f.have) {
            Button b = Ui.button(this, f.name, false, v -> {
                String t = box[0].getText().toString().trim();
                if (!Logic.mentions(t, f.name)) { box[0].setText(t.isEmpty() ? f.name : t + ", " + f.name); box[0].setSelection(box[0].length()); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = Ui.dp(this, 8);
            r.addView(b, p);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false); hs.addView(r);
        return hs;
    }
    String t(int i) { return box[i].getText().toString().trim(); }
    String problem() {
        String p = Logic.problem(t(0), t(1), t(2), energy);
        if (p != null) return p;
        org.json.JSONObject o = last;
        return o != null && Logic.repeated(t(0), t(1), t(2), o.optString("ate"), o.optString("feel"), o.optString("did"))
                ? "You wrote the same last time. What was different?" : null;
    }
    void refresh() {
        if (save == null) return;
        String p = problem();
        status.setText(p == null ? "Ready" : p);
        save.setEnabled(p == null); save.setAlpha(p == null ? 1 : .45f);
        for (int i = 0; i < 5; i++) {
            boolean on = energy == i + 1;
            en[i].setBackground(Ui.round(this, on ? Ui.GREEN : Ui.MINT, 14));
            en[i].setTextColor(on ? 0xFFFFFFFF : Ui.GREEN);
        }
    }
    void save() {
        if (problem() != null) return;
        P.add(this, "check", t(0), t(1), t(2), energy);
        P.sp(this).edit().remove("draft0").remove("draft1").remove("draft2").commit();
        P.stop(this);
        done("Saved. " + P.nextFood(this));
    }
    void done(String msg) {
        if (msg != null) Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show();
        finishAndRemoveTask();
    }
    void call() {
        P.callUntil = System.currentTimeMillis() + 60000;   // one minute to dial; a running call keeps it open
        try { startActivity(new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:1122")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { P.callUntil = 0; }
    }

    void speak() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 4); return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { status.setText("Voice isn't available. Use the mic on your keyboard."); return; }
        int k = 0;
        for (int i = 0; i < 3; i++) if (box[i].hasFocus()) k = i;
        final int target = k;
        stopListening();
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onResults(Bundle r) {
                ArrayList<String> a = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                stopListening();
                if (a != null && !a.isEmpty()) { box[target].setText((t(target) + " " + a.get(0)).trim()); box[target].setSelection(box[target].length()); }
            }
            public void onError(int e) { stopListening(); status.setText("I didn't hear that. Try again or type."); }
            public void onReadyForSpeech(Bundle p) { } public void onBeginningOfSpeech() { } public void onRmsChanged(float v) { }
            public void onBufferReceived(byte[] b) { } public void onEndOfSpeech() { } public void onPartialResults(Bundle b) { } public void onEvent(int t, Bundle b) { }
        });
        P.listening = true;
        speak.setText("Listening...");
        sr.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM));
    }
    void stopListening() {
        P.listening = false;
        if (sr != null) { sr.destroy(); sr = null; }
        if (speak != null) speak.setText("Speak into the selected box");
    }

    final Runnable watch = new Runnable() { public void run() {
        if (!P.ringing(CheckActivity.this)) { finishAndRemoveTask(); return; }
        // A call (ringing or talking) comes first: step aside so the full call screen shows. The questions come back after.
        if (RingService.onCall(CheckActivity.this) && !RingService.dialing()) { moveTaskToBack(true); return; }
        h.postDelayed(this, 1000);
    } };
    @Override protected void onResume() {
        super.onResume(); P.onScreen = true; h.post(watch);
        // Android 11 and older keep the alarm pop-up over the questions; close it.
        if (Build.VERSION.SDK_INT < 31) { h.postDelayed(closePopup, 800); h.postDelayed(closePopup, 3000); }
    }
    final Runnable closePopup = () -> { try { sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)); } catch (Exception e) { } };
    @Override protected void onPause() { super.onPause(); P.onScreen = false; stopListening(); h.removeCallbacks(watch); h.removeCallbacks(slowSkip); }
    @Override public void onBackPressed() { }
}
