package com.spacegame.client.hud;

/**
 * Point de passage choisi sur la carte (comme dans les jeux en monde ouvert) : une flèche du HUD et le radar
 * guident le joueur jusqu'à lui.
 *
 * @param x     position dans le monde
 * @param y     position dans le monde
 * @param label texte affiché (nom de la cible, ou « Point personnalisé »)
 * @param poiId identifiant de la cible visée, ou 0 pour un point libre
 */
public record Waypoint(double x, double y, String label, int poiId) {
}
