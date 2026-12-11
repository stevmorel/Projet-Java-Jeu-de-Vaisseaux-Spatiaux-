package com.spacegame.client.profile;

/**
 * Objectif à accomplir pour gagner des jetons.
 *
 * @param id       identifiant stable (sert à mémoriser si la récompense a été récupérée)
 * @param category quotidienne, hebdomadaire ou en ligne
 * @param text     description affichée
 * @param stat     statistique suivie
 * @param target   valeur à atteindre sur la période
 * @param reward   jetons gagnés
 */
public record Mission(String id, Category category, String text, Stat stat, long target, int reward) {

    public enum Category {
        DAILY("Quotidiennes", "Renouvelées chaque jour à minuit"),
        WEEKLY("Hebdomadaires", "Renouvelées chaque lundi"),
        ONLINE("En ligne", "Parties multijoueur, renouvelées chaque jour");

        public final String label;
        public final String subtitle;

        Category(String label, String subtitle) {
            this.label = label;
            this.subtitle = subtitle;
        }
    }
}
