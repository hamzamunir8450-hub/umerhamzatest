package com.hamza.wakewalk;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Medium, annoying beep-beep-beep tune, looped, on the alarm volume. */
public class Tone {
    AudioTrack t;

    public static Tone start() {
        Tone x = new Tone();
        try { x.play(); } catch (Exception e) { }
        return x;
    }

    void play() {
        int sr = 22050;
        int[] pat = {150, 90, 150, 90, 150, 600}; // on, off, on, off, on, off (ms)
        int total = 0;
        for (int p : pat) total += p;
        int n = sr * total / 1000;
        short[] buf = new short[n];
        int idx = 0;
        boolean on = true;
        for (int p : pat) {
            int len = sr * p / 1000;
            for (int k = 0; k < len && idx < n; k++, idx++) {
                if (on) {
                    double tt = (double) k / sr;
                    double v = Math.sin(2 * Math.PI * 1000 * tt) * 0.6 + Math.sin(2 * Math.PI * 1500 * tt) * 0.25;
                    double env = Math.min(1.0, Math.min(k, len - k) / (sr * 0.005));
                    buf[idx] = (short) (v * env * 32767 * 0.9);
                }
            }
            on = !on;
        }
        t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
        t.write(buf, 0, n);
        t.setLoopPoints(0, n, -1);
        t.play();
    }

    public void stop() {
        try { t.stop(); } catch (Exception e) { }
        try { t.release(); } catch (Exception e) { }
    }
}
