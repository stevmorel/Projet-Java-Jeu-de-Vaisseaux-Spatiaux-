package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.render.ShipRenderer;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Garage : liste des vaisseaux avec leur prix en jetons, fiche détaillée (caractéristiques comparées) et achat /
 * équipement. Plus un vaisseau est cher, meilleures sont ses performances.
 */
@SuppressWarnings("serial")
public final class GarageScreen extends Screen {

    private final List<ShipCard> cards = new ArrayList<>();
    private final ShipPreview preview = new ShipPreview(ShipCatalog.FAUCON, 300, true);
    private final JLabel name = UiKit.label("", UiKit.H1, UiKit.TEXT);
    private final JLabel role = UiKit.label("", UiKit.BODY_BOLD, UiKit.CYAN);
    private final JLabel description = UiKit.label("", UiKit.BODY, UiKit.MUTED);
    private final StatBars stats = new StatBars();
    private final UiKit.NeonButton action = UiKit.button("", true);
    private final JLabel message = UiKit.label(" ", UiKit.BODY_BOLD, UiKit.GOLD);
    private int selected = ShipCatalog.FAUCON;

    public GarageScreen(GameApp app) {
        super(app, "Garage", true);

        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(10, 20, 10, 20);
        c.anchor = GridBagConstraints.NORTH;

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setMinimumSize(new Dimension(330, 7 * 72));
        for (ShipModel m : ShipCatalog.purchasable()) {
            ShipCard card = new ShipCard(m);
            cards.add(card);
            list.add(card);
            list.add(Box.createVerticalStrut(6));
        }
        c.gridx = 0;
        body.add(list, c);

        JPanel detail = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        detail.setOpaque(false);
        detail.setLayout(new BorderLayout(20, 0));
        detail.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        detail.setPreferredSize(new Dimension(780, 560));
        detail.setMinimumSize(new Dimension(780, 560));

        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        for (JComponent comp : new JComponent[]{name, role, description}) {
            comp.setAlignmentX(Component.LEFT_ALIGNMENT);
            info.add(comp);
            info.add(Box.createVerticalStrut(6));
        }
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(Box.createVerticalStrut(8));
        info.add(stats);
        info.add(Box.createVerticalStrut(14));
        action.setAlignmentX(Component.LEFT_ALIGNMENT);
        action.setMaximumSize(new Dimension(340, 52));
        action.addActionListener(e -> onAction());
        info.add(action);
        info.add(Box.createVerticalStrut(8));
        message.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(message);

        detail.add(preview, BorderLayout.WEST);
        detail.add(info, BorderLayout.CENTER);
        c.gridx = 1;
        body.add(detail, c);
        add(body);
    }

    @Override
    public void onShow() {
        selected = app.profile().selectedShip();
        message.setText(" ");
        refresh();
    }

    private void select(int id) {
        selected = id;
        message.setText(" ");
        refresh();
    }

    private void refresh() {
        PlayerProfile p = app.profile();
        ShipModel m = ShipCatalog.get(selected);
        preview.setModel(m.id());
        name.setText(m.name());
        role.setText(m.role() + "  ·  Niveau " + m.level() + "  ·  " + m.maxHp(m.level()) + " PV");
 description.setText("<html><body style='width:340px'>" + m.description() + "</body></html>");
        stats.setModel(m);
        if (p.selectedShip() == m.id()) {
            action.setText("Équipé ✓");
            action.setEnabled(false);
        } else if (p.owns(m.id())) {
            action.setText("Équiper");
            action.setEnabled(true);
        } else {
            action.setText("Acheter  ·  " + m.price() + " jetons");
            action.setEnabled(p.tokens() >= m.price());
            if (p.tokens() < m.price()) {
                message.setForeground(UiKit.MUTED);
                message.setText("Il te manque " + (m.price() - p.tokens()) + " jetons : accomplis des missions !");
            }
        }
        for (ShipCard card : cards) {
            card.repaint();
        }
        repaint();
    }

    private void onAction() {
        PlayerProfile p = app.profile();
        ShipModel m = ShipCatalog.get(selected);
        if (p.owns(m.id())) {
            p.select(m.id());
            p.save();
            message.setForeground(UiKit.GREEN);
            message.setText(m.name() + " est maintenant ton vaisseau.");
        } else if (p.buy(m.id())) {
            message.setForeground(UiKit.GOLD);
            message.setText("Achat réussi ! " + m.name() + " rejoint ton hangar et est équipé.");
        }
        String keep = message.getText();
        Color keepColor = message.getForeground();
        refresh();
        message.setForeground(keepColor);
        message.setText(keep);
    }

    /** Carte cliquable d'un vaisseau dans la liste. */
    private final class ShipCard extends JComponent {
        private final ShipModel model;
        private boolean hover;

        ShipCard(ShipModel model) {
            this.model = model;
            Dimension d = new Dimension(330, 66);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            putClientProperty(com.spacegame.client.input.MenuNavigator.CLICK, (Runnable) () -> select(model.id()));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    select(model.id());
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiKit.smooth(g2);
            PlayerProfile p = app.profile();
            boolean isSelected = model.id() == selected;
            RoundRectangle2D.Double r = new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 14, 14);
            g2.setColor(isSelected ? new Color(40, 90, 170, 200) : new Color(12, 20, 44, hover ? 230 : 190));
            g2.fill(r);
            g2.setColor(isSelected ? UiKit.CYAN : UiKit.BORDER);
            g2.draw(r);

            Graphics2D sg = (Graphics2D) g2.create();
            sg.translate(36, getHeight() / 2.0);
            double k = 22 / model.radius();
            sg.scale(k, k);
            ShipRenderer.draw(sg, model.id(), 0, 0, -Math.PI / 2, false, 1f, 0);
            sg.dispose();

            g2.setFont(UiKit.BODY_BOLD);
            g2.setColor(UiKit.TEXT);
            g2.drawString(model.name(), 72, 28);
            g2.setFont(UiKit.SMALL);
            g2.setColor(UiKit.MUTED);
            g2.drawString(model.role() + " · Nv." + model.level(), 72, 48);

            String status;
            Color color;
            if (p.selectedShip() == model.id()) {
                status = "ÉQUIPÉ";
                color = UiKit.GREEN;
            } else if (p.owns(model.id())) {
                status = "POSSÉDÉ";
                color = UiKit.CYAN;
            } else {
                status = Integer.toString(model.price());
                color = p.tokens() >= model.price() ? UiKit.GOLD : new Color(160, 130, 70);
            }
            g2.setFont(UiKit.BODY_BOLD);
            FontMetrics fm = g2.getFontMetrics();
            int tx = getWidth() - 16 - fm.stringWidth(status);
            g2.setColor(color);
            g2.drawString(status, tx, 39);
            if (!p.owns(model.id())) {
                Screen.drawToken(g2, tx - 14, 34, 8);
            }
            g2.dispose();
        }
    }

    /** Jauges de caractéristiques comparées aux autres vaisseaux. */
    private static final class StatBars extends JComponent {
        private ShipModel model = ShipCatalog.get(ShipCatalog.FAUCON);

        StatBars() {
            Dimension d = new Dimension(400, 7 * 30);
            setPreferredSize(d);
            setMaximumSize(d);
        }

        void setModel(ShipModel m) {
            model = m;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            UiKit.smooth(g2);
            ShipModel m = model;
            double dps = m.projectileDamage() * m.guns() / m.fireCooldown();
            Object[][] rows = {
                    {"Blindage (PV)", ShipModel.rating(m.maxHp(m.level()), 80, 420), m.maxHp(m.level()) + " PV"},
                    {"Vitesse max", ShipModel.rating(m.maxSpeed(), 340, 700), (int) m.maxSpeed() + ""},
                    {"Accélération", ShipModel.rating(m.thrust(), 220, 540), (int) m.thrust() + ""},
                    {"Maniabilité", ShipModel.rating(m.rotationSpeed(), 2.6, 5.6), String.format("%.1f", m.rotationSpeed())},
                    {"Cadence de tir", ShipModel.rating(1 / m.fireCooldown(), 1.5, 7.5), String.format("%.1f/s", 1 / m.fireCooldown())},
                    {"Puissance de feu", ShipModel.rating(dps, 40, 520), m.guns() + " canon(s)"},
                    {"Téléportation", ShipModel.rating(1 / m.teleportCooldown(), 0.2, 0.7), String.format("%.1f s", m.teleportCooldown())},
            };
            int y = 0;
            for (Object[] row : rows) {
                g2.setFont(UiKit.SMALL);
                g2.setColor(UiKit.MUTED);
                g2.drawString((String) row[0], 0, y + 16);
                double v = (Double) row[1];
                int bx = 130;
                int bw = 160;
                g2.setColor(new Color(255, 255, 255, 25));
                g2.fill(new RoundRectangle2D.Double(bx, y + 7, bw, 10, 10, 10));
                Color c = Color.getHSBColor((float) (0.55 - 0.2 * (1 - v)), 0.7f, 0.95f);
                g2.setColor(c);
                g2.fill(new RoundRectangle2D.Double(bx, y + 7, bw * v, 10, 10, 10));
                g2.setColor(UiKit.TEXT);
                g2.drawString((String) row[2], bx + bw + 10, y + 16);
                y += 30;
            }
            g2.dispose();
        }
    }
}
