package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.Action;
import com.spacegame.client.profile.KeyBindings;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;

/** Comment jouer : commandes, objectifs, régions, missions et multijoueur. */
@SuppressWarnings("serial")
public final class HelpScreen extends Screen {

    private final JLabel text = UiKit.label("", UiKit.BODY, UiKit.TEXT);

    public HelpScreen(GameApp app) {
        super(app, "Comment jouer", true);
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        JPanel card = new JPanel(new java.awt.BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(18, 26, 18, 26));
        JScrollPane scroll = new JScrollPane(text);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        card.add(scroll);
        card.setPreferredSize(new Dimension(900, 540));
        wrap.add(card);
        add(wrap);
    }

    @Override
    public void onShow() {
        KeyBindings k = app.profile().bindings();
        StringBuilder keys = new StringBuilder();
        for (Action a : Action.values()) {
            keys.append("<tr><td style='color:#96A5C8;padding-right:20px'>").append(a.label).append("</td><td><b>")
                    .append(escape(k.describe(a))).append("</b></td></tr>");
        }
        text.setText("<html><body style='width:800px'>"
                + h("Commandes") + "<table>" + keys
                + "<tr><td style='color:#96A5C8'>Pause / menu</td><td><b>Échap</b></td></tr>"
                + "<tr><td style='color:#96A5C8'>Carte du monde</td><td><b>Tab</b></td></tr>"
                + "<tr><td style='color:#96A5C8'>Radar</td><td><b>M</b></td></tr>"
                + "<tr><td style='color:#96A5C8'>Vue 3D / vue de dessus 2D</td><td><b>V</b></td></tr>"
                + "<tr><td style='color:#96A5C8'>Clavier + souris</td><td>le vaisseau vise la souris · <b>clic gauche</b> tir · "
                + "<b>clic droit</b> avancer · <b>molette</b> téléportation · <b>clic molette</b> conquête</td></tr>"
                + "<tr><td style='color:#96A5C8'>Manette (Xbox ou compatible)</td><td><b>stick gauche</b> diriger · <b>RT</b>/<b>A</b> avancer · "
                + "<b>LT</b> freiner · <b>RB</b>/<b>X</b> tir · <b>B</b> téléportation · <b>croix</b> objets 1-4 · <b>LB</b> objet 5 · "
                + "<b>Y</b> objet 6 · <b>R3</b> conquête · <b>L3</b> vue 3D · <b>View</b> carte · <b>Menu</b> pause (vibrations comprises)</td></tr>"
                + "<tr><td style='color:#96A5C8'>Objets de l'inventaire</td><td><b>1 à 6</b></td></tr>"
                + "<tr><td style='color:#96A5C8'>Conquérir le secteur</td><td><b>B</b></td></tr></table>"
                + "<p style='color:#96A5C8'>Les touches se changent dans Options.</p>"
                + h("Le monde")
                + "<p>L'espace est continu : il n'y a pas de bords, tu avances librement d'une région à l'autre. "
                + "Chaque région a une <b>difficulté de 1 à 10</b> (rochers plus nombreux, plus rapides, plus gros, "
                + "pirates). Plus tu t'éloignes du point de départ, plus c'est dangereux, mais tu croiseras aussi des "
                + "zones calmes. Tous les quatre secteurs environ, tu changes de galaxie. Le radar rond (en bas à droite) "
                + "colore les régions voisines selon leur difficulté (vert facile, rouge extrême), montre les pirates, "
                + "les créatures et les cibles proches ; l'arc vert indique tes PV, l'arc bleu la téléportation.</p>"
                + h("Créatures et classes de menace")
                + "<p>Chaque galaxie a sa faune : lucioles en essaim, rôdeurs qui chargent, méduses et krakens qui lâchent "
                + "des anneaux d'énergie, scarabées cracheurs d'acide, wyrms qui soufflent du feu. Chaque créature a une "
                + "<b>classe de menace</b> : <b>E</b> nuisance, <b>D</b> menace mineure, <b>C</b> menace, <b>B</b> danger, "
                + "<b>A</b> danger majeur, <b>S</b> catastrophe, et la rarissime <b>Ω Cataclysme</b>. Plus la région est "
                + "difficile, plus les classes sont hautes. Les classes B et plus sont entourées d'une aura.</p>"
                + h("Carte, primes et reliques")
                + "<p>La touche <b>Tab</b> ouvre la carte : régions, galaxies, zones de raid et <b>cibles du jour</b>. "
                + "Les <b>primes</b> sont des créatures nommées à abattre (récompense selon leur classe), les "
                + "<b>reliques</b> se récupèrent en passant dessus. Clique sur une cible pour placer un point de passage : "
                + "une flèche jaune te guide. Les cibles changent chaque jour et chaque récompense ne se gagne qu'une "
                + "fois par jour.</p>"
                + h("Zones de raid")
                + "<p>Les zones de raid (en violet) sont faites pour les combats : <b>arène</b> sans aucune météorite, "
                + "<b>ruines</b> avec quelques gros rochers lents pour se mettre à couvert, <b>ceinture</b> traversée de "
                + "petits rochers. Les escouades pirates y rôdent et chaque victoire (joueur ou pirate) rapporte "
                + "<b>deux fois plus de points</b>.</p>"
                + h("Combat")
                + "<p>Tes tirs font éclater les rochers (les gros se brisent en deux) et touchent les pirates et, en "
                + "multijoueur, les autres joueurs. Les dégâts que tu subis diminuent avec le niveau de ton vaisseau. "
                + "La téléportation te met à l'abri sur une position dégagée, jamais sur un rocher. Après une destruction, "
                + "tu réapparais au même endroit au bout de 3 secondes.</p>"
                + h("Regagner des PV")
                + "<p>Après 6 secondes sans dégâts, ton vaisseau se répare tout seul (2 % des PV par seconde). Les pirates "
                + "et les créatures abattus lâchent parfois un <b>orbe de soin</b> vert : passe dessus. Dans ton "
                + "territoire, la réparation est permanente et augmente avec le niveau du secteur.</p>"
                + h("Boutique et inventaire")
                + "<p>À la <b>Boutique</b>, achète des <b>boosts</b> (kit de réparation, bouclier, surcharge, "
                + "postcombustion : à usage unique) et des <b>compétences</b> (onde de choc, nanorobots : achetées une "
                + "fois, réutilisables après recharge). En jeu, la barre du bas montre ton inventaire : touches "
                + "<b>1 à 6</b> pour les activer.</p>"
                + h("Territoire")
                + "<p>Appuie sur <b>B</b> dans un secteur pour y poser une balise de conquête, puis reste près d'elle "
                + "jusqu'à 100 % pendant que des créatures défendent le secteur. Ta première base est offerte ; ensuite "
                + "chaque secteur doit toucher ton territoire et coûte des jetons. Dans l'écran <b>Territoire</b>, "
                + "améliore tes secteurs (réparation, moins de rochers, drones de défense au niveau 3) et récolte les "
                + "jetons qu'ils produisent, même hors ligne. En ligne, tu peux prendre le secteur d'un autre joueur.</p>"
                + h("Jetons, missions et garage")
                + "<p>Les missions quotidiennes, hebdomadaires et en ligne rapportent des <b>jetons</b> : récupère-les dans "
                + "l'écran Missions, puis achète de nouveaux vaisseaux au Garage. Plus un vaisseau est cher, plus il est "
                + "résistant, rapide et puissant.</p>"
                + h("Multijoueur")
                + "<p>Un joueur clique sur <b>Héberger</b>, les autres sur <b>Rejoindre</b> avec son adresse IP. "
                + "L'hôte lance la partie avec Entrée dans la salle d'attente et la termine avec F10 : le classement "
                + "s'affiche chez tout le monde. Le serveur est autoritaire : il calcule tout, les joueurs n'envoient "
                + "que leurs commandes.</p>"
                + "</body></html>");
    }

    private static String h(String title) {
        return "<h2 style='color:#5ADCFF;margin-top:12px'>" + title + "</h2>";
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
