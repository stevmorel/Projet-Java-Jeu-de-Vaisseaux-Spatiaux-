package com.spacegame.client;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PlayerInput;

import java.util.List;

/**
 * Une partie vue par l'écran de jeu, qu'elle soit locale (solo) ou en réseau. Le {@link GamePanel} ne connaît
 * que cette interface : il affiche l'état fourni et transmet les commandes, sans savoir d'où vient le monde.
 */
public interface GameSession {

    /** Dernier état du monde à afficher, ou {@code null} (connexion, salle d'attente). */
    GameSnapshot snapshot();

    /** Identifiant du vaisseau du joueur local. */
    int localPlayerId();

    /** Transmet les commandes du joueur (directement à la simulation en solo, en UDP en ligne). */
    void setInput(PlayerInput input);

    /** Vrai pour une partie en réseau. */
    boolean isOnline();

    /** Texte de statut (mode, ping, débit réseau…), relu à chaque image. */
    String statusLine();

    /** Joueurs présents dans la salle d'attente (vide en solo). */
    List<String> lobbyPlayers();

    /** Vrai si ce joueur peut lancer / terminer la partie (hôte, ou mode solo). */
    boolean canControlMatch();

    /** Lance la partie (hôte uniquement). */
    void startMatch();

    /** Termine la partie et affiche le classement (hôte uniquement). */
    void endMatch();

    /** Met la simulation en pause (solo uniquement ; sans effet en ligne). */
    default void setPaused(boolean paused) {
    }

    /** Touches de debug PgHaut / PgBas : change le niveau du vaisseau (solo uniquement). */
    default void adjustLevel(int delta) {
    }

    /** Active un objet de l'inventaire (le serveur confirme par un événement ITEM_USED). */
    void useItem(com.spacegame.model.ItemType item);

    /** Lance la conquête du secteur où se trouve le vaisseau. */
    void requestCapture();

    /**
     * Déclare les territoires du joueur au serveur, au format {@code sx:sy:niveau;...}
     * (à la connexion ; ils sont réappliqués à chaque nouvelle partie).
     */
    void declareTerritories(String list);

    /** Ferme proprement la partie (threads, sockets). Idempotent. */
    void close();
}
