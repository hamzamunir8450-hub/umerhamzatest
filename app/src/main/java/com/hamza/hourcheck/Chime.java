package com.hamza.hourcheck;

import android.media.*;

/** Two soft bell notes. Never changes the phone's own volume. */
public class Chime {
    AudioTrack t;
    Chime() {
        int sr = 22050, n = sr * 16 / 10;
        short[] b = new short[n];
        for (int i = 0; i < n; i++) {
            double s = (double) i / sr, v = note(s, 523.25);
            if (s > 0.45) v += note(s - 0.45, 659.25);
            b[i] = (short) (v * 0.33 * 32767);
        }
        t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
        t.write(b, 0, n);
    }
    static double note(double s, double f) { return Math.sin(2 * Math.PI * f * s) * Math.exp(-3.5 * s) * Math.min(1, s / 0.02); }
    void play() { try { t.stop(); t.reloadStaticData(); t.play(); } catch (Exception e) { } }
    void quiet() { try { t.pause(); } catch (Exception e) { } }
    void free() { try { t.release(); } catch (Exception e) { } }
}
