package com.spacegame.model;

import java.io.Serializable;

/**
 * État complet d'un vaisseau (joueur ou pirate). Les champs sont publics et mutables : cette classe est un
 * simple conteneur de données, modifié uniquement par le thread de simulation.
 * Convention d'angle : radians, 0 = vers la droite, sens horaire à l'écran (axe y vers le bas).
 */
public final class ShipState implements Serializable {
    private static final long serialVersionUID = 3L;

    public static final int BASE_HP = 100;
    public static final int HP_PER_LEVEL = 25;

    /** PVmax de base = 100 + (niveau - 1) x 25 (multiplié ensuite par la coque du modèle). */
    public static int maxHpForLevel(int level) {
        return BASE_HP + (Math.max(1, level) - 1) * HP_PER_LEVEL;
    }

    public final int id;
    public String name;
    /** Modèle de vaisseau ({@link ShipCatalog}). */
    public final int modelId;
    /** Vrai pour un vaisseau pirate piloté par le serveur. */
    public final boolean bot;

    public double x;
    public double y;
    public double vx;
    public double vy;
    public double angle;

    public int level;
    public int hp;
    public int maxHp;
    public int score;
    /** Vaisseaux de joueurs détruits (combat entre joueurs). */
    public int kills;
    /** Pirates détruits. */
    public int pirates;
    /** Nombre de destructions subies. */
    public int deaths;
    /** Rochers détruits au tir. */
    public int rocks;

    /** Temps restant (s) d'invulnérabilité. */
    public double invulnerableTimer;
    /** Temps restant (s) avant de pouvoir tirer à nouveau. */
    public double fireCooldown;
    /** Temps restant (s) avant de pouvoir se téléporter à nouveau. */
    public double teleportCooldown;
    /** Temps restant (s) avant la réapparition (si le vaisseau est détruit). */
    public double respawnTimer;

    public boolean alive = true;
    /** Vrai si la propulsion est active (sert à afficher la flamme). */
    public boolean thrusting;

    // Effets des objets de l'inventaire (temps restant en secondes ; seul leur état actif/inactif est transmis)
    public double shieldTimer;
    public double overdriveTimer;
    public double afterburnerTimer;
    public double nanoTimer;

    // Uniquement côté serveur (non transmis)
    /** Temps écoulé depuis les derniers dégâts subis (la régénération naturelle démarre après quelques secondes). */
    public double calmTime;
    /** PV régénérés pas encore appliqués (fraction). */
    public double regenAccumulator;
    /** Recharge restante de chaque objet ({@link ItemType}). */
    public final double[] itemCooldowns = new double[ItemType.values().length];
    /** Recharge des drones de défense (territoire de niveau 3 et plus). */
    public double droneTimer;

    public ShipState(int id, String name, int level, int modelId, boolean bot) {
        this.id = id;
        this.name = name;
        this.modelId = modelId;
        this.bot = bot;
        setLevel(level);
    }

    public ShipModel model() {
        return ShipCatalog.get(modelId);
    }

    /** Change le niveau et remet les PV au maximum du nouveau niveau (selon la coque du modèle). */
    public void setLevel(int newLevel) {
        this.level = Math.max(1, newLevel);
        this.maxHp = model().maxHp(this.level);
        this.hp = this.maxHp;
    }

    public ShipState copy() {
        ShipState c = new ShipState(id, name, level, modelId, bot);
        c.x = x;
        c.y = y;
        c.vx = vx;
        c.vy = vy;
        c.angle = angle;
        c.hp = hp;
        c.maxHp = maxHp;
        c.score = score;
        c.kills = kills;
        c.pirates = pirates;
        c.deaths = deaths;
        c.rocks = rocks;
        c.invulnerableTimer = invulnerableTimer;
        c.fireCooldown = fireCooldown;
        c.teleportCooldown = teleportCooldown;
        c.respawnTimer = respawnTimer;
        c.alive = alive;
        c.thrusting = thrusting;
        c.shieldTimer = shieldTimer;
        c.overdriveTimer = overdriveTimer;
        c.afterburnerTimer = afterburnerTimer;
        c.nanoTimer = nanoTimer;
        c.calmTime = calmTime;
        c.regenAccumulator = regenAccumulator;
        System.arraycopy(itemCooldowns, 0, c.itemCooldowns, 0, itemCooldowns.length);
        c.droneTimer = droneTimer;
        return c;
    }
}
