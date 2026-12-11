package com.spacegame.model;

/**
 * Espèces de créatures extraterrestres. Chaque galaxie abrite trois espèces (voir {@code RegionMap}) ;
 * les caractéristiques ci-dessous sont celles de la classe E, multipliées ensuite par la {@link ThreatClass}.
 */
public enum CreatureSpecies {
    /** Petites lucioles qui chassent en essaim et explosent au contact. */
    LUCIOLES("Essaim de lucioles", Behavior.SWARM, 9, 14, 340, 7, 0, 0xFFE678, 0x78FFB4),
    /** Prédateur effilé qui fonce sur sa proie. */
    RODEUR("Rôdeur du vide", Behavior.CHARGER, 16, 42, 310, 18, 0, 0x3C2850, 0xFF3CB4),
    /** Méduse géante qui lâche des anneaux d'énergie. */
    MEDUSE("Méduse astrale", Behavior.PULSAR, 24, 70, 85, 14, 9, 0x6EC8FF, 0xDC8CFF),
    /** Insecte blindé qui crache de l'acide à distance. */
    SCARABEE("Scarabée de fer", Behavior.SPITTER, 17, 58, 210, 12, 12, 0x506446, 0xB4FF3C),
    /** Serpent ailé qui crache des gerbes de feu. */
    WYRM("Wyrm solaire", Behavior.BREATHER, 22, 140, 250, 24, 13, 0xC8501E, 0xFFC832),
    /** Colosse à tentacules des nébuleuses. */
    KRAKEN("Kraken nébulaire", Behavior.PULSAR, 34, 260, 70, 30, 14, 0x3C1E5A, 0x50FFDC);

    /** Façon de chasser. */
    public enum Behavior { SWARM, CHARGER, PULSAR, SPITTER, BREATHER }

    public final String label;
    public final Behavior behavior;
    public final double radius;
    public final int hp;
    public final double speed;
    public final int contactDamage;
    public final int shotDamage;
    public final int bodyColor;
    public final int glowColor;

    CreatureSpecies(String label, Behavior behavior, double radius, int hp, double speed, int contactDamage,
                    int shotDamage, int bodyColor, int glowColor) {
        this.label = label;
        this.behavior = behavior;
        this.radius = radius;
        this.hp = hp;
        this.speed = speed;
        this.contactDamage = contactDamage;
        this.shotDamage = shotDamage;
        this.bodyColor = bodyColor;
        this.glowColor = glowColor;
    }

    public static CreatureSpecies of(int ordinal) {
        CreatureSpecies[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, ordinal))];
    }
}
