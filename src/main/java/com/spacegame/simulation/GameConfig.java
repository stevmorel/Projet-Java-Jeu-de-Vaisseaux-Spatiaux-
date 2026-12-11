package com.spacegame.simulation;

/** Constantes de réglage du jeu (unités : pixels, secondes, radians). */
public final class GameConfig {

    private GameConfig() {
    }

    // --- Boucle ---
    public static final int TICK_RATE = 60;
    public static final double DT = 1.0 / TICK_RATE;
    /** Durée max (s) rattrapée en une fois si la boucle prend du retard (évite la "spirale de la mort"). */
    public static final double MAX_FRAME_TIME = 0.25;

    // --- Monde continu ---
    /** Taille de la zone visible à l'écran (unités du monde) : la caméra suit le vaisseau. */
    public static final double VIEW_WIDTH = 1152;
    public static final double VIEW_HEIGHT = 648;
    /** Côté d'un secteur (une région) en pixels du monde. */
    public static final double SECTOR_SIZE = 3000;
    /** Graine de la carte des régions : identique pour le serveur et les clients. */
    public static final long WORLD_SEED = 0x5EED_C0FFEEL;
    /** Rayon autour du point d'origine où apparaissent les nouveaux joueurs. */
    public static final double SPAWN_RADIUS = 450;

    // --- Vaisseaux (les performances dépendent du modèle, voir ShipCatalog) ---
    public static final double DRAG = 0.55;               // coefficient de traînée (1/s)
    public static final double BRAKE_DRAG = 2.8;          // traînée supplémentaire quand on freine
    public static final double TELEPORT_MIN_JUMP = 280;   // distance minimale d'un saut
    public static final double TELEPORT_MAX_JUMP = 560;   // distance maximale d'un saut
    public static final double TELEPORT_SAFE_MARGIN = 60; // distance libre minimale autour de l'arrivée
    public static final double HIT_INVULNERABILITY = 0.6; // s
    public static final double RESPAWN_DELAY = 3.0;       // s
    public static final double RESPAWN_INVULNERABILITY = 2.0;
    public static final int MAX_LEVEL = 20;
    /** Réduction des dégâts par niveau : dégâts / (1 + LEVEL_ARMOR x (niveau - 1)). */
    public static final double LEVEL_ARMOR = 0.10;

    // --- Projectiles ---
    public static final double PROJECTILE_LIFE = 1.1;
    public static final double PROJECTILE_RADIUS = 3;

    // --- Rochers (valeurs de base, modulées par la région) ---
    public static final int ROCKS_PER_PLAYER = 11;
    public static final double ROCK_CHECK_INTERVAL = 0.2;
    public static final double ROCK_SPAWN_MIN_DIST = 820;
    public static final double ROCK_SPAWN_MAX_DIST = 1250;
    public static final double ROCK_COUNT_RADIUS = 1400;
    public static final double DESPAWN_DISTANCE = 2400;
    public static final double ASTEROID_MIN_RADIUS = 18;
    public static final double ASTEROID_MAX_RADIUS = 46;
    public static final double ASTEROID_MIN_SPEED = 60;
    public static final double ASTEROID_MAX_SPEED = 150;
    /** En dessous de ce rayon, un rocher touché éclate en poussière au lieu de se fragmenter. */
    public static final double ASTEROID_SPLIT_RADIUS = 26;
    public static final double ROCK_BASE_DAMAGE = 10;
    public static final double ROCK_DAMAGE_PER_RADIUS = 0.5;

    // --- Pirates ---
    public static final double PIRATE_CHECK_INTERVAL = 3.0;
    public static final double PIRATE_SPAWN_DIST = 1150;
    public static final double PIRATE_AGGRO_RANGE = 1100;
    public static final double PIRATE_FIRE_RANGE = 620;
    public static final int MAX_PIRATES_TOTAL = 24;

    // --- Soins et objets ---
    /** Régénération naturelle : après REGEN_DELAY s sans dégâts, REGEN_RATE des PV max par seconde. */
    public static final double REGEN_DELAY = 6;
    public static final double REGEN_RATE = 0.02;
    public static final double NANO_REGEN_RATE = 0.06;
    public static final double PICKUP_LIFE = 14;
    public static final double PICKUP_RADIUS = 14;
    public static final double PIRATE_HEAL_DROP_CHANCE = 0.5;
    public static final double OVERDRIVE_DAMAGE = 1.6;
    public static final double OVERDRIVE_FIRE_RATE = 1.5;
    public static final double AFTERBURNER_FACTOR = 1.6;
    public static final double SHOCKWAVE_RADIUS = 320;
    public static final int SHOCKWAVE_DAMAGE = 60;

    // --- Territoires ---
    /** Régénération dans son territoire : x % des PV max par seconde et par niveau du secteur. */
    public static final double TERRITORY_REGEN_PER_LEVEL = 0.01;
    public static final double DRONE_RANGE = 480;

    // --- Score ---
    public static final int SCORE_PLAYER_KILL = 150;
    public static final int SCORE_PIRATE_BASE = 40;
    public static final int SCORE_PIRATE_PER_LEVEL = 20;

    // --- Événements / divers ---
    /** Nombre de ticks pendant lesquels un événement reste visible dans les snapshots. */
    public static final long EVENT_RETENTION_TICKS = 30;
    public static final int SAFE_POSITION_ATTEMPTS = 60;
    /** Identifiants des pirates : au-delà de cette valeur (les joueurs ont des petits identifiants). */
    public static final int BOT_ID_BASE = 1_000_000;
}
