package com.spacegame.model;

import java.io.Serializable;

/** État d'une créature extraterrestre (pilotée par le serveur). */
public final class CreatureState implements Serializable {
    private static final long serialVersionUID = 1L;

    public final int id;
    public final CreatureSpecies species;
    public final ThreatClass threat;
    public double x;
    public double y;
    public double vx;
    public double vy;
    public double angle;
    public int hp;
    public final int maxHp;
    public final double radius;
    /** Identifiant de la prime (cible nommée de la carte) que représente cette créature, ou 0. */
    public final int bountyId;
    public boolean alive = true;

    // Uniquement côté serveur (non transmis)
    public double attackTimer;
    public double contactCooldown;
    public double age;
    /** Phase de l'attaque en cours (charge, recharge…), selon le comportement. */
    public int phase;

    public CreatureState(int id, CreatureSpecies species, ThreatClass threat, double x, double y, int hp, int maxHp,
                         double radius, int bountyId) {
        this.id = id;
        this.species = species;
        this.threat = threat;
        this.x = x;
        this.y = y;
        this.hp = hp;
        this.maxHp = maxHp;
        this.radius = radius;
        this.bountyId = bountyId;
    }

    /** Crée une créature neuve aux caractéristiques de son espèce et de sa classe. */
    public static CreatureState spawn(int id, CreatureSpecies species, ThreatClass threat, double x, double y,
                                      int bountyId) {
        int hp = (int) Math.round(species.hp * threat.hpMultiplier * (bountyId != 0 ? 1.5 : 1.0));
        return new CreatureState(id, species, threat, x, y, hp, hp, species.radius * threat.sizeMultiplier, bountyId);
    }

    public int contactDamage() {
        return (int) Math.round(species.contactDamage * threat.damageMultiplier);
    }

    public int shotDamage() {
        return (int) Math.round(species.shotDamage * threat.damageMultiplier);
    }

    public CreatureState copy() {
        CreatureState c = new CreatureState(id, species, threat, x, y, hp, maxHp, radius, bountyId);
        c.vx = vx;
        c.vy = vy;
        c.angle = angle;
        c.alive = alive;
        c.attackTimer = attackTimer;
        c.contactCooldown = contactCooldown;
        c.age = age;
        c.phase = phase;
        return c;
    }
}
