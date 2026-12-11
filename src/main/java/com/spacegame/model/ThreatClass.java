package com.spacegame.model;

/**
 * Classe de menace d'une créature, de E (inoffensive) à S (redoutable), plus la classe « Cataclysme », réservée
 * à de rares monstres capables de tenir tête à une escouade entière. La classe multiplie les PV, les dégâts, la
 * taille et les points rapportés.
 */
public enum ThreatClass {
    E("E", "Nuisance", 1.0, 1.0, 1.0, 20, 0x9AA0AA),
    D("D", "Menace mineure", 1.5, 1.25, 1.08, 40, 0x6EDC78),
    C("C", "Menace", 2.2, 1.55, 1.16, 80, 0x50B4FF),
    B("B", "Danger", 3.2, 1.9, 1.3, 160, 0xB46EFF),
    A("A", "Danger majeur", 4.8, 2.4, 1.5, 320, 0xFFA03C),
    S("S", "Catastrophe", 7.0, 3.1, 1.75, 650, 0xFF3C3C),
    CATACLYSM("Ω", "Cataclysme", 12.0, 4.2, 2.2, 1500, 0xFFD23C);

    public final String letter;
    public final String label;
    public final double hpMultiplier;
    public final double damageMultiplier;
    public final double sizeMultiplier;
    public final int score;
    /** Couleur associée (0xRRGGBB) : badge, aura, radar. */
    public final int color;

    ThreatClass(String letter, String label, double hp, double damage, double size, int score, int color) {
        this.letter = letter;
        this.label = label;
        this.hpMultiplier = hp;
        this.damageMultiplier = damage;
        this.sizeMultiplier = size;
        this.score = score;
        this.color = color;
    }

    /** Texte du badge, ex. « Classe A ». */
    public String badge() {
        return this == CATACLYSM ? "Classe Ω · Cataclysme" : "Classe " + letter;
    }

    public static ThreatClass of(int ordinal) {
        ThreatClass[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, ordinal))];
    }

    /** Classe habituelle des créatures d'une région de difficulté donnée (1 à 10). */
    public static ThreatClass forDifficulty(int difficulty, double roll) {
        int base = (difficulty - 1) / 2;              // 1-2 : E, 3-4 : D, 5-6 : C, 7-8 : B, 9-10 : A
        if (roll > 0.85) {
            base++;                                   // une créature sur sept est plus forte que la région
        }
        if (roll > 0.985 && difficulty >= 8) {
            base++;                                   // très rarement : classe S dans les régions extrêmes
        }
        return of(Math.min(base, S.ordinal()));
    }
}
