package com.spacegame.model;

/**
 * Objets de l'inventaire, achetés à la Boutique avec des jetons et activés en jeu (touches 1 à 6).
 * <ul>
 *   <li><b>Boosts</b> : consommables, un exemplaire est utilisé à chaque activation ;</li>
 *   <li><b>Compétences</b> : achetées une seule fois, réutilisables après un temps de recharge.</li>
 * </ul>
 * Le serveur applique l'effet (serveur autoritaire) et vérifie le temps de recharge des compétences.
 */
public enum ItemType {
    REPAIR_KIT("Kit de réparation", "Rend immédiatement 50 % des PV.", false, 60, 0, 1.0, 0xFF6E6E),
    SHIELD("Bouclier", "Aucun dégât pendant 5 s.", false, 120, 5, 1.0, 0x5AC8FF),
    OVERDRIVE("Surcharge", "Tirs plus rapides (x1,5) et plus forts (x1,6) pendant 8 s.", false, 150, 8, 1.0, 0xFFB43C),
    AFTERBURNER("Postcombustion", "Vitesse et poussée x1,6 pendant 6 s.", false, 90, 6, 1.0, 0xFF7832),
    SHOCKWAVE("Onde de choc", "Compétence : explosion autour du vaisseau (rochers, pirates, créatures, joueurs).",
            true, 900, 0, 25, 0xB46EFF),
    NANO_REPAIR("Nanorobots", "Compétence : régénère 6 % des PV par seconde pendant 10 s.", true, 700, 10, 40,
            0x6EFFA0);

    public final String label;
    public final String description;
    /** Vrai pour une compétence (achat unique, temps de recharge), faux pour un boost (consommable). */
    public final boolean skill;
    public final int price;
    /** Durée de l'effet en secondes (0 = effet instantané). */
    public final double duration;
    /** Temps de recharge en secondes (compétences ; 1 s anti-double-appui pour les boosts). */
    public final double cooldown;
    public final int color;

    ItemType(String label, String description, boolean skill, int price, double duration, double cooldown, int color) {
        this.label = label;
        this.description = description;
        this.skill = skill;
        this.price = price;
        this.duration = duration;
        this.cooldown = cooldown;
        this.color = color;
    }

    /** Touche d'activation en jeu (1 à 6). */
    public int slot() {
        return ordinal() + 1;
    }

    public static ItemType of(int ordinal) {
        ItemType[] v = values();
        return ordinal >= 0 && ordinal < v.length ? v[ordinal] : null;
    }
}
