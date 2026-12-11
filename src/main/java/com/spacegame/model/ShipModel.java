package com.spacegame.model;

import java.io.Serializable;

/**
 * Caractéristiques d'un modèle de vaisseau (garage). Données pures : aucune dépendance graphique.
 * Les couleurs sont stockées en RGB (0xRRGGBB) pour que le package {@code model} reste indépendant d'AWT.
 *
 * @param id               identifiant transmis sur le réseau (un octet)
 * @param name             nom commercial
 * @param role             catégorie (intercepteur, bombardier…)
 * @param description      texte affiché dans le garage
 * @param price            prix en jetons (0 = offert)
 * @param level            niveau du vaisseau : fixe ses PV et sa réduction de dégâts (cahier des charges)
 * @param hullFactor       multiplicateur de PV appliqué à la formule par niveau
 * @param radius           rayon de collision (px)
 * @param thrust           accélération de propulsion (px/s²)
 * @param maxSpeed         vitesse maximale (px/s)
 * @param rotationSpeed    vitesse de rotation (rad/s)
 * @param fireCooldown     délai entre deux tirs (s)
 * @param projectileDamage dégâts bruts d'un projectile sur un vaisseau
 * @param projectileSpeed  vitesse des projectiles (px/s)
 * @param guns             nombre de canons (1 à 3) : projectiles tirés en même temps
 * @param teleportCooldown recharge de la téléportation (s), 0 = pas de téléportation
 * @param primaryColor     couleur principale de la carlingue
 * @param accentColor      couleur des bandes et des réacteurs
 * @param purchasable      faux pour les vaisseaux réservés (pirates)
 */
public record ShipModel(int id, String name, String role, String description, int price, int level,
                        double hullFactor, double radius, double thrust, double maxSpeed, double rotationSpeed,
                        double fireCooldown, int projectileDamage, double projectileSpeed, int guns,
                        double teleportCooldown, int primaryColor, int accentColor, boolean purchasable)
        implements Serializable {

    /** PV maximum de ce modèle pour un niveau donné : (100 + (niveau − 1) × 25) × coque. */
    public int maxHp(int shipLevel) {
        return (int) Math.round(ShipState.maxHpForLevel(shipLevel) * hullFactor);
    }

    /** Note globale de 1 à 5 d'une caractéristique, pour les jauges du garage. */
    public static double rating(double value, double min, double max) {
        double t = (value - min) / (max - min);
        return Math.max(0.05, Math.min(1.0, t));
    }
}
