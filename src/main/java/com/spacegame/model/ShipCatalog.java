package com.spacegame.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Catalogue des vaisseaux disponibles (identique sur le serveur et les clients).
 * Du moins cher au plus cher : plus le prix est élevé, meilleures sont les caractéristiques.
 */
public final class ShipCatalog {

    public static final int FAUCON = 0;
    public static final int AIGUILLE = 1;
    public static final int ORQUE = 2;
    public static final int SPECTRE = 3;
    public static final int TITAN = 4;
    public static final int NOVA = 5;
    public static final int PHENIX = 6;
    /** Vaisseau des pirates (non achetable). */
    public static final int PIRATE = 7;

    private static final ShipModel[] MODELS = {
            new ShipModel(FAUCON, "Faucon", "Chasseur polyvalent",
                    "Le vaisseau de départ : équilibré, fiable, facile à piloter.",
                    0, 1, 1.0, 14, 340, 460, 4.2, 0.25, 18, 620, 1, 3.0, 0x5AB4E6, 0xFFB43C, true),
            new ShipModel(AIGUILLE, "Aiguille", "Intercepteur",
                    "Fuselage effilé et ailes en flèche : le plus rapide du hangar, mais une coque légère.",
                    400, 2, 0.9, 12, 470, 610, 5.0, 0.20, 15, 720, 1, 2.5, 0xE6E6F0, 0xE63C3C, true),
            new ShipModel(ORQUE, "Orque", "Chasseur lourd",
                    "Deux réacteurs, deux canons et un blindage épais. Moins vif dans les virages.",
                    900, 3, 1.25, 17, 300, 430, 3.6, 0.30, 16, 640, 2, 3.5, 0x3C4650, 0x50DCFF, true),
            new ShipModel(SPECTRE, "Spectre", "Aile volante furtive",
                    "Silhouette d'aile volante, téléportation très rapide pour surprendre l'adversaire.",
                    1600, 4, 1.0, 15, 400, 550, 4.6, 0.22, 20, 690, 1, 1.6, 0x282832, 0xB45AFF, true),
            new ShipModel(TITAN, "Titan", "Bombardier",
                    "Quatre réacteurs et des obus lourds : un mur volant, lent mais dévastateur.",
                    2500, 5, 1.6, 20, 260, 390, 3.0, 0.40, 34, 570, 2, 4.0, 0x6E7850, 0xFFDC50, true),
            new ShipModel(NOVA, "Nova", "Supériorité spatiale",
                    "Ailes en flèche inversée et canons jumelés à cadence rapide. Une machine de duel.",
                    3800, 7, 1.2, 15, 480, 630, 5.2, 0.16, 20, 770, 2, 2.2, 0xF0F0F5, 0x3C82FF, true),
            new ShipModel(PHENIX, "Phénix", "Légendaire",
                    "Prototype à double fuselage et ailes de plasma. Trois canons, le meilleur en tout.",
                    6000, 9, 1.35, 16, 530, 690, 5.4, 0.14, 24, 830, 3, 1.5, 0xC83C1E, 0xFFC832, true),
            new ShipModel(PIRATE, "Pirate", "Hostile",
                    "Chasseur pirate rafistolé.",
                    0, 1, 0.8, 14, 300, 400, 3.4, 0.55, 12, 520, 1, 0, 0x5A1E1E, 0xFF5A3C, false),
    };

    private ShipCatalog() {
    }

    /** Modèle d'identifiant donné ; le Faucon si l'identifiant est inconnu. */
    public static ShipModel get(int id) {
        return id >= 0 && id < MODELS.length ? MODELS[id] : MODELS[FAUCON];
    }

    /** Vrai si un joueur peut piloter ce modèle (identifiant valide et vaisseau achetable). */
    public static boolean isPlayable(int id) {
        return id >= 0 && id < MODELS.length && MODELS[id].purchasable();
    }

    /** Vaisseaux du garage, du moins cher au plus cher. */
    public static List<ShipModel> purchasable() {
        List<ShipModel> list = new ArrayList<>();
        for (ShipModel m : MODELS) {
            if (m.purchasable()) {
                list.add(m);
            }
        }
        return Collections.unmodifiableList(list);
    }
}
