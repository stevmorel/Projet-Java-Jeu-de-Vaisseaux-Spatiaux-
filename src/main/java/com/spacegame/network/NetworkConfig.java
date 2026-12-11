package com.spacegame.network;

/** Constantes du protocole réseau (ports, fréquences, délais). */
public final class NetworkConfig {

    private NetworkConfig() {
    }

    public static final int DEFAULT_TCP_PORT = 5000;
    public static final int DEFAULT_UDP_PORT = 5001;

    public static final int MAX_PLAYERS = 8;
    public static final int MAX_NAME_LENGTH = 16;

    /** Un snapshot est diffusé tous les N ticks de simulation : 60 / 2 = 30 Hz. */
    public static final int BROADCAST_INTERVAL_TICKS = 2;
    /** Les événements visuels sont répétés dans les snapshots suivants (tolérance à la perte de paquets). */
    public static final long EVENT_REDUNDANCY_TICKS = 6;
    /**
     * Zone d'intérêt : chaque client ne reçoit que les rochers, projectiles, pirates et effets situés à moins de
     * cette distance de son vaisseau (les vaisseaux des joueurs sont toujours envoyés, pour le classement et la
     * minicarte). Les paquets restent petits même quand les joueurs s'éloignent les uns des autres.
     */
    public static final double INTEREST_RADIUS = 1700;

    /** Le client renvoie son état de touches à cette période, même sans changement (réémission + keep-alive UDP). */
    public static final int INPUT_SEND_INTERVAL_MS = 33;
    public static final int PING_INTERVAL_MS = 1000;
    /** Sans aucune ligne reçue pendant ce délai, le serveur considère le client TCP comme déconnecté. */
    public static final int TCP_READ_TIMEOUT_MS = 8000;
    public static final int CONNECT_TIMEOUT_MS = 5000;

    /** Durée maximale (s) d'extrapolation côté client si les snapshots n'arrivent plus. */
    public static final double MAX_EXTRAPOLATION = 0.15;
    public static final int RECEIVE_BUFFER_SIZE = 65507;
}
