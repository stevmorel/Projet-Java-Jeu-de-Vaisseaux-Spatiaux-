package com.spacegame.client.audio;

import java.util.Random;

/**
 * Fabrique les échantillons (mono, 16 bits, {@value #RATE} Hz) de chaque {@link Sfx} à partir d'oscillateurs,
 * de bruit filtré et d'enveloppes : tirs laser à fréquence descendante, explosions en bruit grave, carillons
 * pour les récompenses, etc.
 */
final class SfxSynth {

    static final int RATE = 44100;

    private SfxSynth() {
    }

    static short[] build(Sfx sfx) {
        Random r = new Random(sfx.ordinal() * 7919L + 3);
        return switch (sfx) {
            case SHOT_PLAYER -> toPcm(laser(0.13, 1500, 420, 0.55, r));
            case SHOT_ENEMY -> toPcm(laser(0.16, 900, 260, 0.5, r));
            case SHOT_CREATURE -> toPcm(blob(0.22, 300, 120, r));
            case HIT -> toPcm(hit(0.09, r));
            case HURT -> toPcm(hurt(0.28, r));
            case EXPLOSION_SMALL -> toPcm(explosion(0.55, 0.12, r));
            case EXPLOSION_BIG -> toPcm(explosion(1.6, 0.04, r));
            case TELEPORT -> toPcm(sweep(0.38, 220, 1800, true));
            case HEAL -> toPcm(arpeggio(new double[]{659.25, 830.61, 987.77, 1318.5}, 0.07, 0.35));
            case REPAIR -> toPcm(arpeggio(new double[]{523.25, 659.25, 783.99}, 0.09, 0.4));
            case SHIELD -> toPcm(shieldHum(0.6));
            case BOOST -> toPcm(sweep(0.45, 160, 900, false));
            case SHOCKWAVE -> toPcm(shockwave(1.1, r));
            case CAPTURE_START -> toPcm(arpeggio(new double[]{392, 523.25, 392, 523.25}, 0.12, 0.3));
            case CAPTURE_DONE -> toPcm(fanfare());
            case FAIL -> toPcm(arpeggio(new double[]{392, 349.23, 293.66}, 0.14, 0.45));
            case REWARD -> toPcm(arpeggio(new double[]{1046.5, 1318.5, 1568, 2093}, 0.05, 0.3));
            case ALARM -> toPcm(alarm());
            case UI_CLICK -> toPcm(click(0.05, 1200));
            case UI_HOVER -> toPcm(click(0.03, 2400));
        };
    }

    // ------------------------------------------------------------------------------------------

    private static double[] laser(double dur, double f0, double f1, double noise, Random r) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double f = f0 * Math.pow(f1 / f0, t);
            phase += f / RATE;
            double sq = (phase % 1.0) < 0.5 ? 1 : -1;
            double sin = Math.sin(2 * Math.PI * phase);
            double env = Math.pow(1 - t, 2.2) * Math.min(1, i / 60.0);
            out[i] = (0.55 * sin + 0.3 * sq + noise * 0.08 * (r.nextDouble() * 2 - 1)) * env;
        }
        return out;
    }

    private static double[] blob(double dur, double f0, double f1, Random r) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double f = f0 + (f1 - f0) * t + 30 * Math.sin(t * 60);
            phase += f / RATE;
            double env = Math.sin(Math.PI * Math.min(1, t * 1.2)) * (1 - t);
            out[i] = (Math.sin(2 * Math.PI * phase) + 0.3 * Math.sin(4 * Math.PI * phase)) * env * 0.8;
        }
        return out;
    }

    private static double[] hit(double dur, Random r) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            lp += 0.5 * ((r.nextDouble() * 2 - 1) - lp);
            out[i] = (lp * 0.8 + 0.4 * Math.sin(2 * Math.PI * 1800 * i / RATE)) * Math.pow(1 - t, 3);
        }
        return out;
    }

    private static double[] hurt(double dur, Random r) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double phase = 0;
        double lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            phase += (180 - 90 * t) / RATE;
            lp += 0.2 * ((r.nextDouble() * 2 - 1) - lp);
            double saw = 2 * (phase % 1.0) - 1;
            out[i] = (0.6 * saw + 0.6 * lp) * Math.pow(1 - t, 1.6);
        }
        return out;
    }

    /** Bruit filtré passe-bas (de plus en plus grave) + grondement sinusoïdal. */
    private static double[] explosion(double dur, double cutoff, Random r) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double lp = 0;
        double lp2 = 0;
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double k = cutoff + (0.5 - cutoff) * Math.pow(1 - t, 4);
            lp += k * ((r.nextDouble() * 2 - 1) - lp);
            lp2 += k * (lp - lp2);
            phase += (70 - 40 * t) / RATE;
            double env = Math.pow(1 - t, 1.8) * Math.min(1, i / 80.0);
            out[i] = (lp2 * 2.6 + 0.5 * Math.sin(2 * Math.PI * phase) * (1 - t)) * env;
        }
        return out;
    }

    private static double[] sweep(double dur, double f0, double f1, boolean shimmer) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        double phase = 0;
        double phase2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double f = f0 * Math.pow(f1 / f0, t);
            phase += f / RATE;
            phase2 += f * 1.5 / RATE;
            double env = Math.sin(Math.PI * t) * (shimmer ? 0.5 + 0.5 * Math.sin(t * 70) : 1);
            out[i] = (Math.sin(2 * Math.PI * phase) * 0.6 + Math.sin(2 * Math.PI * phase2) * 0.3) * env;
        }
        return out;
    }

    private static double[] arpeggio(double[] notes, double step, double tail) {
        int n = (int) ((notes.length * step + tail) * RATE);
        double[] out = new double[n];
        for (int k = 0; k < notes.length; k++) {
            int start = (int) (k * step * RATE);
            int len = (int) (tail * RATE);
            for (int i = 0; i < len && start + i < n; i++) {
                double t = i / (double) RATE;
                double env = Math.exp(-t * 9) * Math.min(1, i / 40.0);
                double s = Math.sin(2 * Math.PI * notes[k] * t) + 0.35 * Math.sin(4 * Math.PI * notes[k] * t);
                out[start + i] += s * env * 0.55;
            }
        }
        return out;
    }

    private static double[] shieldHum(double dur) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            double s = i / (double) RATE;
            double env = Math.sin(Math.PI * t);
            out[i] = (Math.sin(2 * Math.PI * 220 * s) + 0.6 * Math.sin(2 * Math.PI * 331 * s)
                    + 0.4 * Math.sin(2 * Math.PI * 440 * s * (1 + 0.01 * Math.sin(s * 40)))) * env * 0.35;
        }
        return out;
    }

    private static double[] shockwave(double dur, Random r) {
        double[] boom = explosion(dur, 0.03, r);
        double phase = 0;
        for (int i = 0; i < boom.length; i++) {
            double t = i / (double) boom.length;
            phase += (120 * Math.pow(0.25, t)) / RATE;
            boom[i] += Math.sin(2 * Math.PI * phase) * Math.pow(1 - t, 2) * 0.9;
        }
        return boom;
    }

    private static double[] fanfare() {
        double[] a = arpeggio(new double[]{523.25, 659.25, 783.99, 1046.5}, 0.11, 0.7);
        double[] chord = arpeggio(new double[]{1046.5}, 0.0, 0.9);
        double[] out = new double[a.length + chord.length / 2];
        System.arraycopy(a, 0, out, 0, a.length);
        int off = (int) (0.44 * RATE);
        for (int i = 0; i < chord.length && off + i < out.length; i++) {
            out[off + i] += chord[i] * 0.7;
        }
        return out;
    }

    private static double[] alarm() {
        int n = (int) (0.5 * RATE);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double s = i / (double) RATE;
            boolean on = s < 0.12 || (s > 0.22 && s < 0.34);
            out[i] = on ? 0.45 * Math.signum(Math.sin(2 * Math.PI * 880 * s)) * 0.6 : 0;
        }
        return out;
    }

    private static double[] click(double dur, double f) {
        int n = (int) (dur * RATE);
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            out[i] = Math.sin(2 * Math.PI * f * i / RATE) * Math.pow(1 - t, 3) * 0.5;
        }
        return out;
    }

    /** Normalise (crête à 0,9) et convertit en 16 bits. */
    static short[] toPcm(double[] in) {
        double peak = 1e-9;
        for (double v : in) {
            peak = Math.max(peak, Math.abs(v));
        }
        double k = 0.9 / peak;
        short[] out = new short[in.length];
        for (int i = 0; i < in.length; i++) {
            out[i] = (short) Math.round(Math.max(-1, Math.min(1, in[i] * k)) * 32767);
        }
        return out;
    }
}
