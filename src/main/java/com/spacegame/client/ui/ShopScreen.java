package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.hud.Hotbar;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.model.ItemType;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.geom.RoundRectangle2D;

/**
 * Boutique : boosts (consommables) et compétences (achat unique, recharge) achetés avec des jetons. Les objets
 * vont dans l'inventaire et s'activent en jeu avec les touches 1 à 6.
 */
@SuppressWarnings("serial")
public final class ShopScreen extends Screen {

    private final JPanel grid = new JPanel(new GridLayout(2, 3, 18, 18));
    private final JLabel info = UiKit.centered(" ", UiKit.BODY_BOLD, UiKit.MUTED);

    public ShopScreen(GameApp app) {
        super(app, "Boutique", true);
        grid.setOpaque(false);
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        JPanel inner = new JPanel(new BorderLayout(0, 14));
        inner.setOpaque(false);
        inner.add(info, BorderLayout.NORTH);
        inner.add(grid, BorderLayout.CENTER);
        JLabel hint = UiKit.centered("En jeu : touches 1 à 6 pour activer un objet de l'inventaire.", UiKit.SMALL,
                UiKit.MUTED);
        inner.add(hint, BorderLayout.SOUTH);
        wrap.add(inner);
        add(wrap);
    }

    @Override
    public void onShow() {
        info.setForeground(UiKit.MUTED);
        info.setText("Boosts : à usage unique.  Compétences : achetées une fois, réutilisables après recharge.");
        rebuild();
    }

    private void rebuild() {
        grid.removeAll();
        for (ItemType item : ItemType.values()) {
            grid.add(card(item));
        }
        grid.revalidate();
        repaint();
    }

    private JComponent card(ItemType item) {
        PlayerProfile p = app.profile();
        int count = p.itemCount(item);
        Color accent = new Color(item.color);
        JPanel card = new JPanel(new BorderLayout(0, 6)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                RoundRectangle2D.Double r = new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.setColor(UiKit.PANEL);
                g2.fill(r);
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 140));
                g2.draw(r);
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 35));
                g2.fillOval(getWidth() - 86, 12, 70, 70);
                Hotbar.drawIcon(g2, item, getWidth() - 51, 47, 22);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        Dimension d = new Dimension(330, 200);
        card.setPreferredSize(d);

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.add(UiKit.label((item.skill ? "COMPÉTENCE" : "BOOST") + "  ·  touche " + item.slot(), UiKit.SMALL, accent));
        top.add(UiKit.label(item.label, UiKit.H2, UiKit.TEXT));
        JLabel desc = UiKit.label("<html><div style='width:200px'>" + item.description
                + (item.skill ? "<br>Recharge : " + (int) item.cooldown + " s" : "") + "</div></html>",
                UiKit.SMALL, UiKit.MUTED);
        top.add(desc);
        card.add(top, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        String owned = item.skill ? (count > 0 ? "Acquise" : "Non acquise") : "En stock : " + count;
        bottom.add(UiKit.label(owned, UiKit.BODY_BOLD, count > 0 ? UiKit.GREEN : UiKit.MUTED), BorderLayout.WEST);
        boolean canBuy = !(item.skill && count > 0);
        UiKit.NeonButton buy = UiKit.button(canBuy ? "Acheter · " + item.price : "Possédée", false);
        buy.setPreferredSize(new Dimension(150, 36));
        buy.setEnabled(canBuy);
        if (canBuy && p.tokens() >= item.price) {
            buy.setAccent(UiKit.GOLD);
        }
        buy.addActionListener(e -> {
            if (p.buyItem(item)) {
                info.setForeground(UiKit.GOLD);
                info.setText(item.label + " ajouté à l'inventaire. Solde : " + p.tokens() + " jetons");
            } else {
                info.setForeground(UiKit.RED);
                info.setText("Pas assez de jetons pour " + item.label + " (" + item.price + " jetons).");
            }
            rebuild();
        });
        bottom.add(buy, BorderLayout.EAST);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }
}
