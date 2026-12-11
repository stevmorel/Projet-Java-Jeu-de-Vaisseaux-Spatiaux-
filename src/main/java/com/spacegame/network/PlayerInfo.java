package com.spacegame.network;

/**
 * Joueur enregistré dans le lobby TCP.
 *
 * @param name    nom unique dans la partie (le serveur ajoute « _2 », « _3 »… en cas de doublon)
 * @param modelId modèle de vaisseau choisi dans le garage
 * @param token   secret aléatoire remis au client dans le message WELCOME ; il authentifie ses paquets UDP
 */
public record PlayerInfo(int id, String name, int modelId, long token) {
}
