package com.spacegame.client.profile;

/** Statistiques suivies pour les missions et la page Profil. */
public enum Stat {
    GAMES("Parties jouées"),
    ROCKS("Rochers détruits"),
    PIRATES("Pirates abattus"),
    DISTANCE("Distance parcourue (km)"),
    REGIONS("Régions explorées"),
    MAX_DIFFICULTY("Difficulté maximale atteinte"),
    SCORE("Points marqués"),
    TELEPORTS("Téléportations"),
    DEATHS("Vaisseaux perdus"),
    ONLINE_GAMES("Parties en ligne"),
    ONLINE_KILLS("Joueurs abattus en ligne"),
    ONLINE_ROCKS("Rochers détruits en ligne"),
    ONLINE_SCORE("Points marqués en ligne"),
    CREATURES("Créatures abattues"),
    ELITE_CREATURES("Créatures de classe B ou plus abattues"),
    BOUNTIES("Primes remportées"),
    RELICS("Reliques récupérées"),
    RAID_KILLS("Victoires en zone de raid"),
    ONLINE_RAID_KILLS("Victoires en zone de raid en ligne"),
    CAPTURES("Secteurs conquis"),
    ITEMS_USED("Objets utilisés"),
    HEALS("Orbes de soin ramassés");

    public final String label;

    Stat(String label) {
        this.label = label;
    }

    /** Vrai pour une statistique « record » (on garde le maximum au lieu d'additionner). */
    public boolean isMaximum() {
        return this == MAX_DIFFICULTY;
    }
}
