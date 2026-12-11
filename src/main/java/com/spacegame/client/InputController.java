package com.spacegame.client;

import com.spacegame.client.profile.Action;
import com.spacegame.client.profile.KeyBindings;
import com.spacegame.model.PlayerInput;

import java.awt.Component;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Traduit les touches du clavier en {@link PlayerInput}, selon les touches choisies par le joueur
 * ({@link KeyBindings}, écran Options). Les actions « une pression » (objets, carte, pause, menus…) sont
 * transmises à {@code commands}, qui choisit selon le contexte (vol, pause, carte).
 * <p>
 * Le {@code sink} est appelé uniquement quand l'état des commandes change.
 */
public final class InputController extends KeyAdapter implements FocusListener {

    private final KeyBindings bindings;
    private final Consumer<PlayerInput> sink;
    private final Consumer<List<Action>> commands;
    private final Set<Integer> down = new HashSet<>();
    private final Set<Action> active = EnumSet.noneOf(Action.class);
    private boolean enabled = true;
    private PlayerInput lastPublished = PlayerInput.NONE;
    /** Commandes venant de la souris ou de la manette, ajoutées à celles du clavier. */
    private PlayerInput external = PlayerInput.NONE;

    /**
     * @param bindings  touches du joueur
     * @param sink      reçoit les commandes à chaque changement
     * @param commands  reçoit les actions « une pression » d'une touche (peut être {@code null})
     */
    public InputController(KeyBindings bindings, Consumer<PlayerInput> sink, Consumer<List<Action>> commands) {
        this.bindings = bindings;
        this.sink = sink;
        this.commands = commands;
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
        PlayerInput e = enabled ? external : PlayerInput.NONE;
        return new PlayerInput(active.contains(Action.ROTATE_LEFT) || e.rotateLeft(),
                active.contains(Action.ROTATE_RIGHT) || e.rotateRight(),
                active.contains(Action.THRUST) || e.thrust(), active.contains(Action.BRAKE) || e.brake(),
                active.contains(Action.FIRE) || e.fire(), active.contains(Action.TELEPORT) || e.teleport());
    }

    /** Commandes de la souris ou de la manette pour cette image (fusionnées avec le clavier). */
    public synchronized void setExternal(PlayerInput value) {
        external = value == null ? PlayerInput.NONE : value;
        publishIfChanged();
    }

    /** Vrai si une touche de rotation du clavier est enfoncée (elle a priorité sur la visée). */
    public synchronized boolean keyboardSteering() {
        return active.contains(Action.ROTATE_LEFT) || active.contains(Action.ROTATE_RIGHT);
    }

    @Override
    public void keyPressed(KeyEvent e) {
        boolean repeat = !down.add(e.getKeyCode());
        List<Action> oneShot = new ArrayList<>();
        for (Action action : bindings.actionsFor(e.getKeyCode())) {
            if (action.held) {
                synchronized (this) {
                    if (enabled) {
                        active.add(action);
                        publishIfChanged();
                    }
                }
            } else if (commands != null && (!repeat || action.group == Action.Group.MENU)) {
                oneShot.add(action); // la répétition automatique ne sert qu'à naviguer
            }
        }
        if (!oneShot.isEmpty()) {
            commands.accept(oneShot);
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        down.remove(e.getKeyCode());
        for (Action action : bindings.actionsFor(e.getKeyCode())) {
            if (action.held) {
                synchronized (this) {
                    active.remove(action);
                    publishIfChanged();
                }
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
        down.clear();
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
