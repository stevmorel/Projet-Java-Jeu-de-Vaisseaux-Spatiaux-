package com.spacegame.client.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Moteur audio du jeu en Java pur ({@code javax.sound.sampled}) : un fil de mixage écrit en continu dans la
 * sortie son les effets en cours (avec volume et panoramique selon la position), le ronronnement du réacteur et
 * la musique générée. S'il n'y a pas de carte son, tout reste silencieux sans erreur.
 * <p>
 * Toutes les méthodes sont statiques et peuvent être appelées depuis n'importe quel fil.
 */
public final class Sound {

    /** Morceaux disponibles. */
    public enum Music { NONE, MENU, GAME }

    private static final int RATE = SfxSynth.RATE;
    private static final int BLOCK = 512;
    private static final int MAX_VOICES = 28;
    /** Distance (unités du monde) au-delà de laquelle un son n'est plus entendu. */
    private static final double HEARING = 1500;

    private static final Object LOCK = new Object();
    private static final Map<Sfx, short[]> SAMPLES = new EnumMap<>(Sfx.class);
    private static final Map<Sfx, Long> LAST_PLAYED = new EnumMap<>(Sfx.class);
    private static final ConcurrentLinkedQueue<Voice> INCOMING = new ConcurrentLinkedQueue<>();
    private static final MusicSynth MUSIC = new MusicSynth();
    private static Thread thread;
    private static volatile boolean available;
    private static volatile double master = 0.8;
    private static volatile double musicVolume = 0.6;
    private static volatile double sfxVolume = 0.8;
    private static volatile double thrustTarget;

    private record Voice(short[] data, double volume, double pan, double pitch) {
    }

    private Sound() {
    }

    /** Démarre le son (sans effet si déjà fait ou si la propriété {@code spacegame.noaudio} est définie). */
    public static void init() {
        synchronized (LOCK) {
            if (thread != null || Boolean.getBoolean("spacegame.noaudio")) {
                return;
            }
            thread = new Thread(Sound::run, "audio-mixer");
            thread.setDaemon(true);
            thread.setPriority(Thread.MAX_PRIORITY);
            thread.start();
        }
    }

    /** Coupe immédiatement le son et la musique (fermeture du jeu). */
    public static void shutdown() {
        Thread t;
        synchronized (LOCK) {
            t = thread;
            thread = null;
        }
        available = false;
        if (t != null) {
            t.interrupt();
            try {
                t.join(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Vrai si une sortie son a été ouverte. */
    public static boolean isAvailable() {
        return available;
    }

    /** Volumes de 0 à 1. */
    public static void setVolumes(double masterVolume, double music, double effects) {
        master = clamp(masterVolume);
        musicVolume = clamp(music);
        sfxVolume = clamp(effects);
    }

    public static void music(Music m) {
        MUSIC.request(switch (m) {
            case NONE -> MusicSynth.Track.NONE;
            case MENU -> MusicSynth.Track.MENU;
            case GAME -> MusicSynth.Track.GAME;
        });
    }

    /** Intensité du combat (0 calme, 1 bataille) : batterie et basse de la musique de jeu. */
    public static void setIntensity(double value) {
        MUSIC.setIntensity(value);
    }

    /** Volume du réacteur du joueur (0 = coupé, 1 = pleine poussée). */
    public static void setThrust(double level) {
        thrustTarget = clamp(level);
    }

    /** Joue un effet au volume normal, au centre. */
    public static void play(Sfx sfx) {
        play(sfx, 1, 0);
    }

    /** Joue un effet ; {@code pan} de -1 (gauche) à 1 (droite). */
    public static void play(Sfx sfx, double volume, double pan) {
        if (!available || volume <= 0.01) {
            return;
        }
        long now = System.nanoTime();
        synchronized (LAST_PLAYED) {
            Long last = LAST_PLAYED.get(sfx);
            if (last != null && now - last < 35_000_000L) {
                return; // évite d'empiler le même son dans la même image
            }
            LAST_PLAYED.put(sfx, now);
        }
        short[] data = SAMPLES.get(sfx);
        if (data != null) {
            double pitch = 0.95 + Math.random() * 0.1;
            INCOMING.add(new Voice(data, clamp(volume), Math.max(-1, Math.min(1, pan)), pitch));
        }
    }

    /**
     * Joue un effet situé dans le monde : volume selon la distance à l'auditeur, panoramique selon le côté.
     */
    public static void playAt(Sfx sfx, double x, double y, double listenerX, double listenerY, double volume) {
        double dx = x - listenerX;
        double d = Math.hypot(dx, y - listenerY);
        if (d > HEARING) {
            return;
        }
        double att = 1 - d / HEARING;
        play(sfx, volume * att * att, dx / 700);
    }

    // ------------------------------------------------------------------------------------------
    // Fil de mixage
    // ------------------------------------------------------------------------------------------

    private static void run() {
        for (Sfx s : Sfx.values()) {
            SAMPLES.put(s, SfxSynth.build(s));
        }
        AudioFormat format = new AudioFormat(RATE, 16, 2, true, false);
        SourceDataLine line;
        try {
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK * 4 * 6);
            line.start();
        } catch (Exception | LinkageError e) {
            System.err.println("[son] Pas de sortie son disponible : " + e.getMessage());
            return;
        }
        available = true;
        Mixer mixer = new Mixer();
        byte[] bytes = new byte[BLOCK * 4];
        while (!Thread.currentThread().isInterrupted()) {
            mixer.render(bytes);
            line.write(bytes, 0, bytes.length);
        }
        line.stop();
        line.flush(); // fermeture : on coupe net, sans jouer la fin du tampon
        line.close();
    }

    /** Mixage d'un bloc (séparé pour pouvoir être testé hors carte son). */
    static final class Mixer {
        private final List<double[]> positions = new ArrayList<>();
        private final List<Voice> voices = new ArrayList<>();
        private final double[] left = new double[BLOCK];
        private final double[] right = new double[BLOCK];
        private double thrust;
        private double thrustLp;
        private double thrustPhase;
        private final java.util.Random noise = new java.util.Random(1);

        void render(byte[] out) {
            java.util.Arrays.fill(left, 0);
            java.util.Arrays.fill(right, 0);
            Voice v;
            while ((v = INCOMING.poll()) != null) {
                if (voices.size() >= MAX_VOICES) {
                    voices.remove(0);
                    positions.remove(0);
                }
                voices.add(v);
                positions.add(new double[]{0});
            }
            double fx = sfxVolume;
            MUSIC.render(left, right, BLOCK, musicVolume * 1.4);
            for (int k = voices.size() - 1; k >= 0; k--) {
                Voice voice = voices.get(k);
                double[] pos = positions.get(k);
                double gl = voice.volume() * fx * Math.min(1, 1 - voice.pan());
                double gr = voice.volume() * fx * Math.min(1, 1 + voice.pan());
                short[] d = voice.data();
                double p = pos[0];
                for (int i = 0; i < BLOCK; i++) {
                    int idx = (int) p;
                    if (idx >= d.length - 1) {
                        p = d.length;
                        break;
                    }
                    double frac = p - idx;
                    double s = (d[idx] * (1 - frac) + d[idx + 1] * frac) / 32768.0;
                    left[i] += s * gl;
                    right[i] += s * gr;
                    p += voice.pitch();
                }
                pos[0] = p;
                if (p >= d.length - 1) {
                    voices.remove(k);
                    positions.remove(k);
                }
            }
            // Réacteur : souffle grave filtré qui suit la poussée
            for (int i = 0; i < BLOCK; i++) {
                thrust += (thrustTarget - thrust) * 0.0008;
                if (thrust > 0.002) {
                    thrustLp += 0.05 * ((noise.nextDouble() * 2 - 1) - thrustLp);
                    thrustPhase += 55.0 / RATE;
                    double s = (thrustLp * 1.6 + Math.sin(2 * Math.PI * thrustPhase) * 0.25) * thrust * 0.22 * fx;
                    left[i] += s;
                    right[i] += s;
                }
            }
            double m = master;
            for (int i = 0; i < BLOCK; i++) {
                int l = (int) (softClip(left[i] * m) * 32767);
                int r = (int) (softClip(right[i] * m) * 32767);
                out[i * 4] = (byte) l;
                out[i * 4 + 1] = (byte) (l >> 8);
                out[i * 4 + 2] = (byte) r;
                out[i * 4 + 3] = (byte) (r >> 8);
            }
        }
    }

    /** Pour les tests : prépare les échantillons sans ouvrir de carte son. */
    static void loadSamplesForTest() {
        for (Sfx s : Sfx.values()) {
            SAMPLES.put(s, SfxSynth.build(s));
        }
        available = true;
    }

    /**
     * Calcule {@code seconds} secondes de son (musique + effets demandés) sans carte son et renvoie le niveau
     * moyen (RMS, 0 à 1). Sert aux vérifications automatiques.
     */
    public static double renderTestLevel(Music m, double seconds, Sfx... effects) {
        loadSamplesForTest();
        music(m);
        Mixer mixer = new Mixer();
        byte[] bytes = new byte[BLOCK * 4];
        for (Sfx s : effects) {
            INCOMING.add(new Voice(SAMPLES.get(s), 1, 0, 1));
        }
        double sum = 0;
        long count = 0;
        int blocks = (int) (seconds * RATE / BLOCK);
        for (int b = 0; b < blocks; b++) {
            mixer.render(bytes);
            for (int i = 0; i < BLOCK * 2; i++) {
                short s = (short) ((bytes[i * 2] & 0xFF) | (bytes[i * 2 + 1] << 8));
                sum += (s / 32768.0) * (s / 32768.0);
                count++;
            }
        }
        available = false;
        music(Music.NONE);
        return Math.sqrt(sum / Math.max(1, count));
    }

    private static double softClip(double x) {
        return Math.tanh(x);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
