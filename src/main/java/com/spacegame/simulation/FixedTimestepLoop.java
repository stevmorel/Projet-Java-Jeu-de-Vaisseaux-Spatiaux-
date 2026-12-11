package com.spacegame.simulation;

import com.spacegame.model.GameSnapshot;

import java.util.function.Consumer;
import java.util.concurrent.locks.LockSupport;

/**
 * Boucle de simulation à pas de temps fixe (60 Hz) exécutée dans son propre thread.
 * <p>
 * Principe de l'accumulateur : on mesure le temps réel écoulé, on l'ajoute à un accumulateur, puis on
 * exécute autant de pas de {@link GameConfig#DT} que nécessaire. La physique est donc indépendante
 * de la vitesse de la machine. Fonctionne sans aucune fenêtre (mode "headless") : le serveur l'utilisera tel quel.
 */
public final class FixedTimestepLoop {

    private final SimulationEngine world;
    private final Consumer<GameSnapshot> listener;
    private volatile GameSnapshot latest;
    private volatile boolean running;
    private volatile boolean paused;
    private Thread thread;

    public FixedTimestepLoop(SimulationEngine world) {
        this(world, null);
    }

    /**
     * @param listener appelé (depuis le thread de simulation) à chaque nouveau snapshot ; peut être {@code null}
     */
    public FixedTimestepLoop(SimulationEngine world, Consumer<GameSnapshot> listener) {
        this.world = world;
        this.listener = listener;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(this::run, "simulation-loop");
        thread.setDaemon(true);
        thread.start();
    }

    /** Arrête proprement la boucle et attend la fin du thread. */
    public synchronized void stop() {
        running = false;
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        thread = null;
    }

    /** Met la simulation en pause (mode solo) : le temps ne s'écoule plus, le dernier état reste affiché. */
    public void setPaused(boolean value) {
        paused = value;
    }

    /** Dernier snapshot publié (ou {@code null} avant le premier tick). Lecture thread-safe. */
    public GameSnapshot latestSnapshot() {
        return latest;
    }

    private void run() {
        latest = world.snapshot();
        long previous = System.nanoTime();
        double accumulator = 0;

        while (running) {
            long now = System.nanoTime();
            accumulator += (now - previous) / 1e9;
            previous = now;
            if (accumulator > GameConfig.MAX_FRAME_TIME) {
                accumulator = GameConfig.MAX_FRAME_TIME;
            }
            if (paused) {
                accumulator = 0;
            }

            boolean stepped = false;
            while (accumulator >= GameConfig.DT) {
                world.step(GameConfig.DT);
                accumulator -= GameConfig.DT;
                stepped = true;
            }

            if (stepped) {
                GameSnapshot snapshot = world.snapshot();
                latest = snapshot;
                if (listener != null) {
                    try {
                        listener.accept(snapshot);
                    } catch (RuntimeException e) {
                        e.printStackTrace(); // une erreur de diffusion ne doit pas tuer la simulation
                    }
                }
            }
            LockSupport.parkNanos(1_000_000L); // ~1 ms : on laisse respirer le CPU
        }
    }
}
