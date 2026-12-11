package com.spacegame.client.profile;

import com.spacegame.client.input.PadButton;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Association des actions aux touches du clavier (deux par action, 0 = aucune) et aux boutons de la manette
 * (un par action). Tout est modifiable. Dans un même groupe d'actions ({@link Action.Group}), une touche ou un
 * bouton ne sert qu'une fois : l'assigner ailleurs le retire de son ancienne action.
 */
public final class KeyBindings {

    public static final int PRIMARY = 0;
    public static final int SECONDARY = 1;

    private final Map<Action, int[]> keys = new EnumMap<>(Action.class);
    private final Map<Action, PadButton> pad = new EnumMap<>(Action.class);

    public KeyBindings() {
        resetToDefaults();
    }

    /** Touches par défaut : flèches + ZQSD (AZERTY), Espace pour tirer ; manette façon jeux Xbox. */
    public void resetToDefaults() {
        for (Action a : Action.values()) {
            keys.put(a, new int[]{a.defaultKey, a.defaultKey2});
            pad.put(a, a.defaultPad);
        }
    }

    public int get(Action action, int slot) {
        return keys.get(action)[slot];
    }

    /** Assigne une touche (0 pour vider). La touche est retirée des autres actions du même groupe. */
    public boolean set(Action action, int slot, int keyCode) {
        if (action.padOnly()) {
            return false;
        }
        if (keyCode != 0) {
            for (Map.Entry<Action, int[]> e : keys.entrySet()) {
                if (e.getKey().group != action.group) {
                    continue;
                }
                int[] pair = e.getValue();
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

    public PadButton pad(Action action) {
        return pad.get(action);
    }

    /**
     * Assigne un bouton de manette ({@link PadButton#NONE} pour vider). Les sticks ne servent qu'à diriger.
     *
     * @return faux si le bouton ne convient pas à cette action
     */
    public boolean setPad(Action action, PadButton button) {
        if (button == null) {
            button = PadButton.NONE;
        }
        if (button.stick != action.padOnly() && button != PadButton.NONE) {
            return false;
        }
        if (button != PadButton.NONE) {
            for (Map.Entry<Action, PadButton> e : pad.entrySet()) {
                if (e.getKey().group == action.group && e.getValue() == button) {
                    e.setValue(PadButton.NONE);
                }
            }
        }
        pad.put(action, button);
        return true;
    }

    /** Actions (au plus une par groupe) associées à une touche du clavier. */
    public List<Action> actionsFor(int keyCode) {
        List<Action> list = new ArrayList<>(2);
        if (keyCode == 0) {
            return list;
        }
        for (Map.Entry<Action, int[]> e : keys.entrySet()) {
            for (int k : e.getValue()) {
                if (k == keyCode) {
                    list.add(e.getKey());
                    break;
                }
            }
        }
        return list;
    }

    /** Action du groupe associée à une touche, ou {@code null}. */
    public Action actionFor(int keyCode, Action.Group group) {
        for (Action a : actionsFor(keyCode)) {
            if (a.group == group) {
                return a;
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

    /** Nom du bouton de manette d'une action, ex. « RT ». */
    public String describePad(Action action) {
        return pad.get(action).label;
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
            case KeyEvent.VK_ESCAPE -> "Échap";
            case KeyEvent.VK_TAB -> "Tab";
            case KeyEvent.VK_BACK_SPACE -> "Retour arr.";
            case KeyEvent.VK_DELETE -> "Suppr";
            case KeyEvent.VK_PAGE_UP -> "PgHaut";
            case KeyEvent.VK_PAGE_DOWN -> "PgBas";
            case KeyEvent.VK_ADD -> "+ (pavé)";
            case KeyEvent.VK_SUBTRACT -> "− (pavé)";
            default -> {
                if (keyCode >= KeyEvent.VK_NUMPAD0 && keyCode <= KeyEvent.VK_NUMPAD9) {
                    yield "Pavé " + (keyCode - KeyEvent.VK_NUMPAD0);
                }
                yield KeyEvent.getKeyText(keyCode);
            }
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

    String encodePad(Action action) {
        return pad.get(action).name();
    }

    void decodePad(Action action, String value) {
        PadButton b = PadButton.parse(value, null);
        if (b != null && (b == PadButton.NONE || b.stick == action.padOnly())) {
            pad.put(action, b);
        }
    }
}
