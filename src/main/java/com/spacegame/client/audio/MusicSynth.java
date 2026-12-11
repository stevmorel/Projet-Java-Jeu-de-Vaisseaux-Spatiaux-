package com.spacegame.client.audio;

import java.util.Random;

/**
 * Musique générée en temps réel (aucun fichier) : nappes de synthé, basse, arpège avec écho et batterie
 * électronique. Deux morceaux : une ambiance calme pour les menus et un thème de jeu dont la batterie et la basse
 * montent avec l'intensité du combat (créatures et pirates proches).
 */
final class MusicSynth {

    /** Morceau joué. */
    enum Track { NONE, MENU, GAME }

    private static final int RATE = SfxSynth.RATE;
    private static final int TABLE = 2048;
    private static final float[] SAW = new float[TABLE];

    static {
        for (int i = 0; i < TABLE; i++) {
            double s = 0;
            for (int h = 1; h <= 14; h++) {
                s += Math.sin(2 * Math.PI * h * i / TABLE) / h * (h % 2 == 0 ? -1 : 1);
            }
            SAW[i] = (float) (s * 0.55);
        }
    }

    /** Accords (notes MIDI) du thème de jeu : la mineur, puissant. */
    private static final int[][] GAME_CHORDS = {{57, 60, 64}, {53, 57, 60}, {48, 52, 55}, {55, 59, 62},
            {57, 60, 64}, {53, 57, 60}, {55, 59, 62}, {52, 55, 59}};
    /** Accords du menu : ré mineur rêveur. */
    private static final int[][] MENU_CHORDS = {{50, 53, 57, 60}, {46, 50, 53, 57}, {53, 57, 60, 64}, {48, 52, 55, 62}};

    private Track track = Track.NONE;
    private Track pending = Track.NONE;
    private double gain;
    private double intensity;
    private volatile double intensityTarget;
    private volatile Track requested = Track.NONE;

    private long sampleInStep;
    private int step;
    private int bar;
    private int arpIndex;

    private final double[] padFreq = new double[8];
    private final double[] padTarget = new double[8];
    private final double[] padPhase = new double[8];
    private int padCount;
    private double padLpL;
    private double padLpR;

    private double bassFreq;
    private double bassPhase;
    private double bassEnv;
    private double bassLp;
    private double arpFreq;
    private double arpPhase;
    private double arpEnv;
    private double kickEnv;
    private double kickPhase;
    private double snareEnv;
    private double hatEnv;
    private double hatHp;
    private double lfo;

    private final float[] delayL = new float[RATE];
    private final float[] delayR = new float[RATE];
    private int delayPos;
    private final Random noise = new Random(7);

    void request(Track t) {
        requested = t;
    }

    void setIntensity(double v) {
        intensityTarget = Math.max(0, Math.min(1, v));
    }

    /** Ajoute la musique dans les tampons (valeurs autour de ±1). */
    void render(double[] left, double[] right, int frames, double volume) {
        for (int i = 0; i < frames; i++) {
            Track want = requested;
            if (want != track) {
                pending = want;
                gain -= 1.0 / (RATE * 1.2); // fondu de sortie
                if (gain <= 0) {
                    gain = 0;
                    startTrack(pending);
                }
            } else if (gain < 1) {
                gain = Math.min(1, gain + 1.0 / (RATE * 2.0));
            }
            if (track == Track.NONE) {
                continue;
            }
            intensity += (intensityTarget - intensity) * (1.0 / (RATE * 1.5));
            double[] s = sample();
            double g = gain * volume;
            left[i] += s[0] * g;
            right[i] += s[1] * g;
        }
    }

    private void startTrack(Track t) {
        track = t;
        step = 0;
        bar = 0;
        sampleInStep = 0;
        arpIndex = 0;
        if (t != Track.NONE) {
            setChord(0);
            for (int k = 0; k < padCount; k++) {
                padFreq[k] = padTarget[k];
            }
        }
    }

    private final double[] out = new double[2];

    private double[] sample() {
        boolean game = track == Track.GAME;
        double bpm = game ? 112 : 74;
        long samplesPerStep = (long) (RATE * 60.0 / bpm / 4);
        if (sampleInStep == 0) {
            onStep(game);
        }
        sampleInStep++;
        if (sampleInStep >= samplesPerStep) {
            sampleInStep = 0;
            step = (step + 1) % 16;
            if (step == 0) {
                bar++;
            }
        }
        lfo += 1.0 / RATE;

        // Nappe : deux oscillateurs désaccordés par note, gauche/droite, filtrés
        double padL = 0;
        double padR = 0;
        for (int k = 0; k < padCount; k++) {
            padFreq[k] += (padTarget[k] - padFreq[k]) * 0.0006;
            padPhase[k] += padFreq[k] / RATE;
            padPhase[k] -= Math.floor(padPhase[k]);
            double ph2 = padPhase[k] * 1.0035;
            padL += SAW[(int) (padPhase[k] * TABLE) & (TABLE - 1)];
            padR += SAW[(int) ((ph2 - Math.floor(ph2)) * TABLE) & (TABLE - 1)];
        }
        double cutoff = (game ? 0.035 : 0.022) + 0.015 * Math.sin(lfo * 0.6) + (game ? 0.02 * intensity : 0);
        padLpL += cutoff * (padL - padLpL);
        padLpR += cutoff * (padR - padLpR);
        double padGain = game ? 0.11 : 0.16;

        // Basse
        bassPhase += bassFreq / RATE;
        bassPhase -= Math.floor(bassPhase);
        double bassRaw = Math.sin(2 * Math.PI * bassPhase) * 0.7 + SAW[(int) (bassPhase * TABLE) & (TABLE - 1)] * 0.4;
        bassLp += 0.08 * (bassRaw - bassLp);
        bassEnv *= game ? 0.99985 : 0.99993;
        double bass = bassLp * bassEnv * (game ? 0.35 + 0.25 * intensity : 0.3);

        // Arpège (pincé) + écho
        arpPhase += arpFreq / RATE;
        arpPhase -= Math.floor(arpPhase);
        double tri = 1 - 4 * Math.abs(arpPhase - 0.5);
        arpEnv *= 0.99965;
        double arp = (tri * 0.7 + Math.sin(2 * Math.PI * arpPhase) * 0.3) * arpEnv * (game ? 0.16 : 0.13);

        // Batterie (thème de jeu)
        double drums = 0;
        if (game) {
            kickEnv *= 0.99955;
            kickPhase += (45 + 110 * kickEnv * kickEnv) / RATE;
            drums += Math.sin(2 * Math.PI * kickPhase) * kickEnv * 0.55;
            snareEnv *= 0.99935;
            drums += ((noise.nextDouble() * 2 - 1) * 0.6 + Math.sin(2 * Math.PI * 190 * lfo) * 0.3) * snareEnv * 0.35;
            hatEnv *= 0.9985;
            double n = noise.nextDouble() * 2 - 1;
            hatHp += 0.6 * (n - hatHp);
            drums += (n - hatHp) * hatEnv * 0.18;
            drums *= 0.35 + 0.65 * intensity;
        }

        // Écho ping-pong sur l'arpège
        int delaySamples = (int) (samplesPerStep * 3);
        int readPos = (delayPos - delaySamples + RATE) % RATE;
        double echoL = delayR[readPos] * 0.45;
        double echoR = delayL[readPos] * 0.45;
        delayL[delayPos] = (float) (arp + echoL);
        delayR[delayPos] = (float) echoR;
        delayPos = (delayPos + 1) % RATE;

        out[0] = padLpL * padGain + bass + arp + echoL + drums;
        out[1] = padLpR * padGain + bass + arp * 0.7 + echoR + drums;
        return out;
    }

    private void onStep(boolean game) {
        if (step == 0) {
            setChord(bar);
        }
        int[] chord = (game ? GAME_CHORDS : MENU_CHORDS)[Math.floorMod(bar, game ? GAME_CHORDS.length : MENU_CHORDS.length)];
        if (game) {
            if (step == 0 || step == 6 || step == 8 || (step == 14 && intensity > 0.3)) {
                trigBass(chord[0] - 12);
            }
            if (step % 2 == 0 || intensity > 0.55) {
                int note = chord[arpIndex % chord.length] + (arpIndex / chord.length % 2 == 0 ? 12 : 24);
                trigArp(note);
                arpIndex++;
            }
            if (step == 0 || step == 8 || (step == 10 && intensity > 0.6)) {
                kickEnv = 1;
            }
            if ((step == 4 || step == 12) && intensity > 0.15) {
                snareEnv = 1;
            }
            if (step % 2 == 0 || intensity > 0.7) {
                hatEnv = step % 4 == 2 ? 1 : 0.6;
            }
        } else {
            if (step == 0) {
                trigBass(chord[0] - 12);
            }
            if (step % 4 == 0 || step % 4 == 3) {
                int note = chord[arpIndex % chord.length] + 12;
                trigArp(note);
                arpIndex++;
            }
        }
    }

    private void setChord(int barIndex) {
        boolean game = track == Track.GAME;
        int[][] chords = game ? GAME_CHORDS : MENU_CHORDS;
        int[] chord = chords[Math.floorMod(barIndex, chords.length)];
        padCount = chord.length;
        for (int k = 0; k < chord.length; k++) {
            padTarget[k] = midi(chord[k]);
        }
    }

    private void trigBass(int note) {
        bassFreq = midi(note);
        bassEnv = 1;
    }

    private void trigArp(int note) {
        arpFreq = midi(note);
        arpEnv = 1;
    }

    private static double midi(int note) {
        return 440 * Math.pow(2, (note - 69) / 12.0);
    }
}
