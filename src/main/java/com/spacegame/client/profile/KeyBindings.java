package com.spacegame.client.profile;

import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Map;

/**
 * Association touches ↔ actions, modifiable par le joueur. Chaque action a une touche principale et une touche
 * secondaire (0 = aucune). Une touche ne peut servir qu'à une seule action : l'assigner ailleurs la retire de
 * son ancienne action. Échap est réservée (pause / menu).
 */
public final class KeyBindings {

    public static final int PRIMARY = 0;
    public static final int SECONDARY = 1;

    private final Map<Action, int[]> keys = new EnumMap<>(Action.class);

    public KeyBindings() {
        resetToDefaults();
    }

    /** Touches par défaut : flèches + ZQSD (clavier AZERTY), Espace pour tirer, T ou Maj pour se téléporter. */
    public void resetToDefaults() {
        keys.put(Action.ROTATE_LEFT, new int[]{KeyEvent.VK_LEFT, KeyEvent.VK_Q});
        keys.put(Action.ROTATE_RIGHT, new int[]{KeyEvent.VK_RIGHT, KeyEvent.VK_D});
        keys.put(Action.THRUST, new int[]{KeyEvent.VK_UP, KeyEvent.VK_Z});
        keys.put(Action.BRAKE, new int[]{KeyEvent.VK_DOWN, KeyEvent.VK_S});
        keys.put(Action.FIRE, new int[]{KeyEvent.VK_SPACE, KeyEvent.VK_CONTROL});
        keys.put(Action.TELEPORT, new int[]{KeyEvent.VK_T, KeyEvent.VK_SHIFT});
    }

    public int get(Action action, int slot) {
        return keys.get(action)[slot];
    }

    /**
     * Assigne une touche à une action (0 pour vider l'emplacement). La touche est retirée des autres actions.
     *
     * @return faux si la touche est réservée (Échap)
     */
    public boolean set(Action action, int slot, int keyCode) {
        if (keyCode == KeyEvent.VK_ESCAPE) {
            return false;
        }
        if (keyCode != 0) {
            for (int[] pair : keys.values()) {
                for (int i = 0; i < pair.length; i++) {
                    if (pair[i] == keyCode) {
                        pair[i] = 0;
                    }
                }
            }
        }
        keys.get(action)[slot] = keyCode;
        return true;
    }

    /** Action associée à une touche, ou {@code null}. */
    public Action actionFor(int keyCode) {
        if (keyCode == 0) {
            return null;
        }
        for (Map.Entry<Action, int[]> e : keys.entrySet()) {
            for (int k : e.getValue()) {
                if (k == keyCode) {
                    return e.getKey();
                }
            }
        }
        return null;
    }

    /** Texte des touches d'une action, ex. « ↑ / Z ». */
    public String describe(Action action) {
        int[] pair = keys.get(action);
        String a = keyName(pair[0]);
        String b = keyName(pair[1]);
        if (pair[0] == 0) {
            return b;
        }
        return pair[1] == 0 ? a : a + " / " + b;
    }

    public static String keyName(int keyCode) {
        return switch (keyCode) {
            case 0 -> "—";
            case KeyEvent.VK_LEFT -> "←";
            case KeyEvent.VK_RIGHT -> "→";
            case KeyEvent.VK_UP -> "↑";
            case KeyEvent.VK_DOWN -> "↓";
            case KeyEvent.VK_SPACE -> "Espace";
            case KeyEvent.VK_SHIFT -> "Maj";
            case KeyEvent.VK_CONTROL -> "Ctrl";
            case KeyEvent.VK_ALT -> "Alt";
            case KeyEvent.VK_ENTER -> "Entrée";
            default -> KeyEvent.getKeyText(keyCode);
        };
    }

    /** Format de sauvegarde : « principale,secondaire ». */
    String encode(Action action) {
        int[] pair = keys.get(action);
        return pair[0] + "," + pair[1];
    }

    void decode(Action action, String value) {
        if (value == null) {
            return;
        }
        String[] f = value.split(",");
        try {
            int a = f.length > 0 ? Integer.parseInt(f[0].trim()) : 0;
            int b = f.length > 1 ? Integer.parseInt(f[1].trim()) : 0;
            keys.put(action, new int[]{a, b});
        } catch (NumberFormatException ignored) {
            // valeur corrompue : on garde la touche par défaut
        }
    }
}
