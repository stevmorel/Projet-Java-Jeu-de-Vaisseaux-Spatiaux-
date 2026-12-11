package com.spacegame.client.input;

/**
 * Commandes physiques d'une manette Xbox (ou compatible) que l'on peut associer à une action. Les gâchettes
 * comptent comme des boutons dès qu'elles sont enfoncées à moitié ; les sticks servent à diriger.
 */
public enum PadButton {
    NONE("—", 0, 0x7F8CA8, false),
    A("A", Gamepad.A, 0x5BD25B, false),
    B("B", Gamepad.B, 0xF05050, false),
    X("X", Gamepad.X, 0x4A9BFF, false),
    Y("Y", Gamepad.Y, 0xF5C842, false),
    LB("LB", Gamepad.LB, 0xC8D2E6, false),
    RB("RB", Gamepad.RB, 0xC8D2E6, false),
    LT("LT", Gamepad.LT_BIT, 0xC8D2E6, false),
    RT("RT", Gamepad.RT_BIT, 0xC8D2E6, false),
    VIEW("View ⧉", Gamepad.BACK, 0xC8D2E6, false),
    MENU("Menu ≡", Gamepad.START, 0xC8D2E6, false),
    L3("L3", Gamepad.LEFT_THUMB, 0xC8D2E6, false),
    R3("R3", Gamepad.RIGHT_THUMB, 0xC8D2E6, false),
    DPAD_UP("Croix ↑", Gamepad.DPAD_UP, 0xC8D2E6, false),
    DPAD_DOWN("Croix ↓", Gamepad.DPAD_DOWN, 0xC8D2E6, false),
    DPAD_LEFT("Croix ←", Gamepad.DPAD_LEFT, 0xC8D2E6, false),
    DPAD_RIGHT("Croix →", Gamepad.DPAD_RIGHT, 0xC8D2E6, false),
    LEFT_STICK("Stick gauche", 0, 0x90DCFF, true),
    RIGHT_STICK("Stick droit", 0, 0x90DCFF, true);

    public final String label;
    /** Bit dans l'état de la manette ({@link Gamepad}), 0 pour les sticks. */
    public final int mask;
    /** Couleur du bouton sur une manette Xbox (A vert, B rouge, X bleu, Y jaune). */
    public final int color;
    public final boolean stick;

    PadButton(String label, int mask, int color, boolean stick) {
        this.label = label;
        this.mask = mask;
        this.color = color;
        this.stick = stick;
    }

    public static PadButton parse(String s, PadButton fallback) {
        if (s == null) {
            return fallback;
        }
        for (PadButton b : values()) {
            if (b.name().equals(s)) {
                return b;
            }
        }
        return fallback;
    }

    /** Premier bouton (hors sticks) enfoncé, ou {@code null}. */
    public static PadButton firstHeld(Gamepad pad) {
        for (PadButton b : values()) {
            if (b.mask != 0 && pad.held(b.mask)) {
                return b;
            }
        }
        return null;
    }

    /** Premier bouton (hors sticks) qui vient d'être enfoncé, ou {@code null}. */
    public static PadButton firstPressed(Gamepad pad) {
        for (PadButton b : values()) {
            if (b.mask != 0 && pad.pressed(b.mask)) {
                return b;
            }
        }
        return null;
    }
}
