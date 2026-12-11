package com.spacegame.client;

import com.spacegame.client.profile.Action;
import com.spacegame.client.profile.KeyBindings;
import com.spacegame.model.PlayerInput;

import java.awt.Component;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Traduit les touches du clavier en {@link PlayerInput}, selon les touches choisies par le joueur
 * ({@link KeyBindings}, écran Options). Les touches non liées à une action (Échap, Entrée, F10, PgHaut…) sont
 * transmises à {@code otherKeys} (menu pause, contrôle de la partie, debug).
 * <p>
 * Le {@code sink} est appelé uniquement quand l'état des commandes change.
 */
public final class InputController extends KeyAdapter implements FocusListener {

    private final KeyBindings bindings;
    private final Consumer<PlayerInput> sink;
    private final IntConsumer otherKeys;
    private final Set<Action> active = EnumSet.noneOf(Action.class);
    private boolean enabled = true;
    private PlayerInput lastPublished = PlayerInput.NONE;

    /**
     * @param bindings  touches du joueur
     * @param sink      reçoit les commandes à chaque changement
     * @param otherKeys reçoit le code des autres touches pressées (peut être {@code null})
     */
    public InputController(KeyBindings bindings, Consumer<PlayerInput> sink, IntConsumer otherKeys) {
        this.bindings = bindings;
        this.sink = sink;
        this.otherKeys = otherKeys;
    }

    /** Branche le contrôleur sur un composant (le composant doit être focusable). */
    public void attach(Component component) {
        component.addKeyListener(this);
        component.addFocusListener(this);
    }

    /** Active ou coupe les commandes de pilotage (menu pause) ; à la coupure, toutes les touches sont relâchées. */
    public synchronized void setEnabled(boolean value) {
        enabled = value;
        if (!value) {
            active.clear();
            publishIfChanged();
        }
    }

    /** Commandes actuellement actives. */
    public synchronized PlayerInput current() {
        return new PlayerInput(active.contains(Action.ROTATE_LEFT), active.contains(Action.ROTATE_RIGHT),
                active.contains(Action.THRUST), active.contains(Action.BRAKE), active.contains(Action.FIRE),
                active.contains(Action.TELEPORT));
    }

    @Override
    public void keyPressed(KeyEvent e) {
        Action action = bindings.actionFor(e.getKeyCode());
        if (action == null) {
            if (otherKeys != null) {
                otherKeys.accept(e.getKeyCode());
            }
            return;
        }
        synchronized (this) {
            if (enabled) {
                active.add(action);
                publishIfChanged();
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        Action action = bindings.actionFor(e.getKeyCode());
        if (action != null) {
            synchronized (this) {
                active.remove(action);
                publishIfChanged();
            }
        }
    }

    @Override
    public void focusGained(FocusEvent e) {
        // rien à faire
    }

    /** Si la fenêtre perd le focus, on relâche toutes les touches (évite un vaisseau "bloqué" en propulsion). */
    @Override
    public synchronized void focusLost(FocusEvent e) {
        active.clear();
        publishIfChanged();
    }

    private void publishIfChanged() {
        PlayerInput now = current();
        if (!now.equals(lastPublished)) {
            lastPublished = now;
            sink.accept(now);
        }
    }
}
