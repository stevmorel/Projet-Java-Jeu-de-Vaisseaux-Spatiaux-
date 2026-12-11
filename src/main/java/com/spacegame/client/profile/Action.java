package com.spacegame.client.profile;

import com.spacegame.client.input.PadButton;

import java.awt.event.KeyEvent;

/**
 * Toutes les actions du jeu, chacune modifiable au clavier (deux touches) et à la manette (un bouton) dans l'écran
 * Options : il n'y a plus de touche fixe. Une même touche ne peut servir qu'à une action par {@link Group} ; elle
 * peut donc servir à la fois en vol et dans les menus (ex. Échap : pause en vol, retour dans les menus).
 */
public enum Action {
    // --- Pilotage (maintenues) ---
    AIM("Diriger (manette)", Group.FLIGHT, true, 0, 0, PadButton.LEFT_STICK),
    ROTATE_LEFT("Tourner à gauche", Group.FLIGHT, true, KeyEvent.VK_LEFT, KeyEvent.VK_Q, PadButton.NONE),
    ROTATE_RIGHT("Tourner à droite", Group.FLIGHT, true, KeyEvent.VK_RIGHT, KeyEvent.VK_D, PadButton.NONE),
    THRUST("Propulsion", Group.FLIGHT, true, KeyEvent.VK_UP, KeyEvent.VK_Z, PadButton.RT),
    BRAKE("Frein", Group.FLIGHT, true, KeyEvent.VK_DOWN, KeyEvent.VK_S, PadButton.LT),
    FIRE("Tir", Group.FLIGHT, true, KeyEvent.VK_SPACE, KeyEvent.VK_CONTROL, PadButton.RB),
    TELEPORT("Téléportation", Group.FLIGHT, true, KeyEvent.VK_T, KeyEvent.VK_SHIFT, PadButton.B),
    // --- Objets et jeu (une pression) ---
    ITEM_1("Objet 1 : kit de réparation", Group.FLIGHT, false, KeyEvent.VK_1, KeyEvent.VK_NUMPAD1, PadButton.DPAD_UP),
    ITEM_2("Objet 2 : bouclier", Group.FLIGHT, false, KeyEvent.VK_2, KeyEvent.VK_NUMPAD2, PadButton.DPAD_RIGHT),
    ITEM_3("Objet 3 : surcharge", Group.FLIGHT, false, KeyEvent.VK_3, KeyEvent.VK_NUMPAD3, PadButton.DPAD_DOWN),
    ITEM_4("Objet 4 : postcombustion", Group.FLIGHT, false, KeyEvent.VK_4, KeyEvent.VK_NUMPAD4, PadButton.DPAD_LEFT),
    ITEM_5("Objet 5 : onde de choc", Group.FLIGHT, false, KeyEvent.VK_5, KeyEvent.VK_NUMPAD5, PadButton.LB),
    ITEM_6("Objet 6 : nanorobots", Group.FLIGHT, false, KeyEvent.VK_6, KeyEvent.VK_NUMPAD6, PadButton.Y),
    CONQUER("Conquérir le secteur", Group.FLIGHT, false, KeyEvent.VK_B, 0, PadButton.R3),
    MAP("Carte du monde", Group.FLIGHT, false, KeyEvent.VK_TAB, 0, PadButton.VIEW),
    RADAR("Radar (afficher / masquer)", Group.FLIGHT, false, KeyEvent.VK_M, 0, PadButton.NONE),
    VIEW_3D("Vue 3D / vue 2D", Group.FLIGHT, false, KeyEvent.VK_V, 0, PadButton.L3),
    PAUSE("Pause", Group.FLIGHT, false, KeyEvent.VK_ESCAPE, KeyEvent.VK_P, PadButton.MENU),
    START_MATCH("Lancer la partie (hôte)", Group.FLIGHT, false, KeyEvent.VK_ENTER, 0, PadButton.A),
    END_MATCH("Finir la partie (hôte)", Group.FLIGHT, false, KeyEvent.VK_F10, 0, PadButton.NONE),
    LEVEL_UP("Niveau +1 (essai, solo)", Group.FLIGHT, false, KeyEvent.VK_PAGE_UP, KeyEvent.VK_ADD, PadButton.NONE),
    LEVEL_DOWN("Niveau −1 (essai, solo)", Group.FLIGHT, false, KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_SUBTRACT,
            PadButton.NONE),
    // --- Menus, pause et carte ---
    MENU_UP("Menu : haut", Group.MENU, false, KeyEvent.VK_UP, 0, PadButton.DPAD_UP),
    MENU_DOWN("Menu : bas", Group.MENU, false, KeyEvent.VK_DOWN, 0, PadButton.DPAD_DOWN),
    MENU_LEFT("Menu : gauche", Group.MENU, false, KeyEvent.VK_LEFT, 0, PadButton.DPAD_LEFT),
    MENU_RIGHT("Menu : droite", Group.MENU, false, KeyEvent.VK_RIGHT, 0, PadButton.DPAD_RIGHT),
    CONFIRM("Valider", Group.MENU, false, KeyEvent.VK_ENTER, 0, PadButton.A),
    CANCEL("Retour / fermer", Group.MENU, false, KeyEvent.VK_ESCAPE, KeyEvent.VK_BACK_SPACE, PadButton.B),
    MAP_RECENTER("Carte : recentrer", Group.MENU, false, KeyEvent.VK_C, 0, PadButton.X),
    MAP_CLEAR("Carte : effacer le point de passage", Group.MENU, false, KeyEvent.VK_DELETE, 0, PadButton.Y),
    ZOOM_IN("Carte : zoomer", Group.MENU, false, KeyEvent.VK_PAGE_UP, KeyEvent.VK_ADD, PadButton.RB),
    ZOOM_OUT("Carte : dézoomer", Group.MENU, false, KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_SUBTRACT, PadButton.LB);

    /** Contexte dans lequel l'action est active. */
    public enum Group { FLIGHT, MENU }

    public final String label;
    public final Group group;
    /** Action maintenue (le vaisseau agit tant que la touche est enfoncée). */
    public final boolean held;
    public final int defaultKey;
    public final int defaultKey2;
    public final PadButton defaultPad;

    Action(String label, Group group, boolean held, int defaultKey, int defaultKey2, PadButton defaultPad) {
        this.label = label;
        this.group = group;
        this.held = held;
        this.defaultKey = defaultKey;
        this.defaultKey2 = defaultKey2;
        this.defaultPad = defaultPad;
    }

    /** Objet de l'inventaire déclenché (0 à 5), ou -1. */
    public int itemIndex() {
        return ordinal() >= ITEM_1.ordinal() && ordinal() <= ITEM_6.ordinal() ? ordinal() - ITEM_1.ordinal() : -1;
    }

    /** Vrai si l'action se règle seulement à la manette (stick de direction). */
    public boolean padOnly() {
        return this == AIM;
    }
}
