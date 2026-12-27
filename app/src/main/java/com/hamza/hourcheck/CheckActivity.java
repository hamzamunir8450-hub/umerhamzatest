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

/** The question screen: 6 short questions every 2 hours, and the whole-day review at night. It stays until it is answered. */
public class CheckActivity extends Activity {
    static final int ATE = 0, FEEL = 1, DID = 2, BETTER = 3;   // in the day review DID is the whole day and BETTER the final comments
    final EditText[] box = new EditText[4];
    final Button[] en = new Button[5], wa = new Button[3];
    Button save, speak; TextView status; LinearLayout l;
    boolean day; int energy, waste = -1; SpeechRecognizer sr; org.json.JSONObject last;
    final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true); setTurnScreenOn(true);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> { });
        if (!P.ringing(this)) { finish(); return; }
        for (org.json.JSONObject o : P.since(this, P.dayStart(1))) if ("check".equals(o.optString("kind"))) last = o;
        day = P.reviewTime(this);
        energy = P.draft(this).getInt("energy" + day, 0); waste = P.draft(this).getInt("waste" + day, -1);
        l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 24));
        if (day) {
            l.addView(Ui.text(this, "Your day review", 24, Ui.INK, true));
            l.addView(Ui.text(this, "Look back at the whole day, then finish it here.", 15, Ui.GREY, false), Ui.lp(this, 4));
            recap();
            ask(ATE, "1. What did you eat since the last check-in?", "e.g. chicken and salad, or nothing");
            ask(DID, "2. Describe your whole day. What did you do?", "e.g. client work until 2, then a call, then family time"); box[DID].setMinLines(4); box[DID].setGravity(Gravity.TOP);
            ask(BETTER, "3. Your final comments on the day", "e.g. good focus, but less phone tomorrow"); box[BETTER].setMinLines(2); box[BETTER].setGravity(Gravity.TOP);
            energy("4. Energy for the whole day (1 = crash, 5 = great)");
        } else {
            l.addView(Ui.text(this, "Pause. How were the last 2 hours?", 24, Ui.INK, true));
            l.addView(Ui.text(this, "6 short questions, at least " + Logic.MIN_WORDS + " words in total.", 15, Ui.GREY, false), Ui.lp(this, 4));
            ask(ATE, "1. What did you eat or drink?", "e.g. oats with milk, or nothing");
            ask(FEEL, "2. How do you feel after it?", "e.g. calm and light, or sleepy");
            ask(DID, "3. What did you do?", "e.g. finished one client report");
            l.addView(Ui.text(this, "4. Did you waste any time?", 16, Ui.INK, true), Ui.lp(this, 16));
            l.addView(row(wa, P.WASTE, "Wasted: ", i -> waste = i), Ui.lp(this, 6));
            ask(BETTER, "5. How could it have been better?", "e.g. phone in another room, or nothing");
            energy("6. Energy now (1 = crash, 5 = great)");
        }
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

    /** One written question. The draft is kept, so a call or a restart loses nothing. */
    void ask(int k, String q, String hint) {
        l.addView(Ui.text(this, q, 16, Ui.INK, true), Ui.lp(this, 16));
        if (k == ATE) l.addView(chips(), Ui.lp(this, 6));
        box[k] = Ui.input(this, hint);
        box[k].setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box[k].setText(P.draft(this).getString("d" + k + day, ""));
        box[k].addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { touched(); }
        });
        l.addView(box[k], Ui.lp(this, 6));
    }
    void energy(String q) {
        l.addView(Ui.text(this, q, 16, Ui.INK, true), Ui.lp(this, 16));
        l.addView(row(en, new String[]{"1", "2", "3", "4", "5"}, "Energy ", i -> energy = i + 1), Ui.lp(this, 6));
    }
    View row(Button[] b, String[] names, String say, java.util.function.IntConsumer pick) {
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < b.length; i++) {
            final int v = i;
            b[i] = Ui.button(this, names[i], false, x -> { pick.accept(v); touched(); });
            b[i].setContentDescription(say + names[i]);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.rightMargin = i < b.length - 1 ? Ui.dp(this, 8) : 0;
            r.addView(b[i], p);
        }
        return r;
    }
    /** What was answered today, so the whole day is easy to describe. */
    void recap() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "Your day so far", 16, Ui.GREEN, true));
        int n = 0;
        for (org.json.JSONObject o : P.since(this, P.dayStart(0))) {
            String k = o.optString("kind"); if (!"check".equals(k) && !"note".equals(k)) continue;
            n++;
            int w = o.optInt("waste", -1);
            c.addView(Ui.text(this, P.fmt(o.optLong("t"), "h:mm a") + "  " + o.optString("did") + ("note".equals(k) ? " (note)" : "  (energy " + o.optInt("energy") + "/5"
                    + (w > 0 ? ", wasted " + P.wasted(w) : "") + ")"), 15, Ui.INK, false), Ui.lp(this, 6));
        }
        if (n == 0) c.addView(Ui.text(this, "No answers saved today.", 15, Ui.GREY, false), Ui.lp(this, 6));
        l.addView(c, Ui.lp(this, 14));
    }
    /** Something was typed or tapped. The draft is written once typing pauses, not on every letter. */
    void touched() { P.typedAt = System.currentTimeMillis(); h.removeCallbacks(keep); h.postDelayed(keep, 1500); refresh(); }
    final Runnable keep = this::keepDraft;
    void keepDraft() {
        h.removeCallbacks(keep);
        if (save == null || isFinishing()) return;
        SharedPreferences.Editor e = P.draft(this).edit().putInt("energy" + day, energy).putInt("waste" + day, waste);
        for (int i = 0; i < box.length; i++) if (box[i] != null) e.putString("d" + i + day, box[i].getText().toString());
        e.apply();
    }
    boolean untouched() { for (int i = 0; i < box.length; i++) if (!t(i).isEmpty()) return false; return waste < 0 && energy == 0; }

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
    String t(int i) { return box[i] == null ? "" : box[i].getText().toString().trim(); }
    String problem() {
        if (day) return Logic.dayProblem(t(ATE), t(DID), t(BETTER), energy);
        String p = Logic.problem(t(ATE), t(FEEL), t(DID), waste, t(BETTER), energy);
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
        for (int i = 0; i < 5; i++) mark(en[i], energy == i + 1);
        for (int i = 0; i < 3; i++) mark(wa[i], waste == i);
    }
    void mark(Button b, boolean on) {
        if (b == null) return;
        b.setBackground(Ui.round(this, on ? Ui.GREEN : Ui.MINT, 14)); b.setTextColor(on ? 0xFFFFFFFF : Ui.GREEN); b.setSelected(on);
    }
    void save() {
        if (problem() != null) return;
        h.removeCallbacks(keep);
        P.add(this, day ? "day" : "check", t(ATE), t(FEEL), t(DID), waste, t(BETTER), energy);
        P.draft(this).edit().clear().commit();
        if (!day && P.reviewTime(this)) {   // the 8 PM answers were finished after 10 PM: go straight on to the day review
            save = null; recreate(); return;
        }
        P.stop(this);
        done(day ? "Day saved. For advice, open Hour Check, then Review." : "Saved. " + P.nextFood(this));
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
        for (int i = 0; i < box.length; i++) if (box[i] != null && box[i].hasFocus()) k = i;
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
        if (!day && P.reviewTime(CheckActivity.this) && untouched()) { save = null; recreate(); return; }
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
    @Override protected void onPause() { super.onPause(); P.onScreen = false; keepDraft(); stopListening(); h.removeCallbacks(watch); h.removeCallbacks(slowSkip); }
    @Override public void onBackPressed() { }
}
