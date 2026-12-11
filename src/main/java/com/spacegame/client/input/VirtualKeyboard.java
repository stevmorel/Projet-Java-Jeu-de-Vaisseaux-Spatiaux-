package com.spacegame.client.input;

import com.spacegame.client.ui.UiKit;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;

/**
 * Clavier virtuel affiché par-dessus l'écran pour saisir un texte à la manette (pseudo, adresse du serveur…).
 * Ses touches sont des boutons ordinaires : on s'y déplace avec la croix ou le stick et on valide avec A.
 */
@SuppressWarnings("serial")
public final class VirtualKeyboard extends JPanel {

    private static final String[] ROWS = {"1234567890", "AZERTYUIOP", "QSDFGHJKLM", "WXCVBN.-_:"};

    private final JFrame window;
    private final JTextField target;
    private final StringBuilder text;
    private final JLabel preview = UiKit.label(" ", UiKit.H2, UiKit.TEXT);
    private boolean lower;
    private final java.util.List<UiKit.NeonButton> letterKeys = new java.util.ArrayList<>();

    private VirtualKeyboard(JFrame window, JTextField target) {
        super(new GridBagLayout());
        this.window = window;
        this.target = target;
        this.text = new StringBuilder(target.getText());
        setOpaque(false);
        putClientProperty(MenuNavigator.MODAL, (Runnable) this::close);
        addMouseListener(new MouseAdapter() { }); // bloque les clics vers l'écran du dessous

        JPanel box = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        box.add(UiKit.label("Saisie à la manette", UiKit.BODY_BOLD, UiKit.CYAN));
        box.add(Box.createVerticalStrut(8));
        box.add(preview);
        box.add(Box.createVerticalStrut(12));
        for (String row : ROWS) {
            JPanel line = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4));
            line.setOpaque(false);
            for (char ch : row.toCharArray()) {
                UiKit.NeonButton b = UiKit.button(String.valueOf(ch), false);
                b.setPreferredSize(new Dimension(52, 44));
                b.addActionListener(e -> type(b.getText()));
                letterKeys.add(b);
                line.add(b);
            }
            box.add(line);
        }
        JPanel last = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 8));
        last.setOpaque(false);
        last.add(key("Maj / min", 120, this::toggleCase));
        last.add(key("Espace", 120, () -> type(" ")));
        last.add(key("⌫ Effacer", 120, () -> {
            if (text.length() > 0) {
                text.setLength(text.length() - 1);
            }
            refresh();
        }));
        last.add(key("Annuler", 110, this::close));
        UiKit.NeonButton ok = UiKit.button("Valider ✓", true);
        ok.setPreferredSize(new Dimension(150, 44));
        ok.addActionListener(e -> {
            target.setText(text.toString());
            close();
        });
        last.add(ok);
        box.add(last);
        add(box);
        refresh();
    }

    private UiKit.NeonButton key(String label, int width, Runnable r) {
        UiKit.NeonButton b = UiKit.button(label, false);
        b.setPreferredSize(new Dimension(width, 44));
        b.addActionListener(e -> r.run());
        return b;
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, 0, getWidth(), getHeight());
        super.paintComponent(g);
    }

    private void type(String s) {
        if (text.length() < 40) {
            text.append(s);
        }
        refresh();
    }

    private void toggleCase() {
        lower = !lower;
        for (UiKit.NeonButton b : letterKeys) {
            String t = b.getText();
            b.setText(lower ? t.toLowerCase() : t.toUpperCase());
        }
    }

    private void refresh() {
        preview.setText(text.length() == 0 ? " " : text + "▏");
    }

    private void close() {
        JLayeredPane layers = window.getLayeredPane();
        layers.remove(this);
        layers.repaint();
        target.requestFocusInWindow();
    }

    /** Ouvre le clavier virtuel pour un champ de texte. */
    public static void open(JFrame window, JTextField field) {
        VirtualKeyboard kb = new VirtualKeyboard(window, field);
        JLayeredPane layers = window.getLayeredPane();
        kb.setBounds(0, 0, layers.getWidth(), layers.getHeight());
        layers.add(kb, JLayeredPane.MODAL_LAYER);
        layers.revalidate();
        layers.repaint();
    }

    /** Vrai si un clavier virtuel est ouvert dans la fenêtre. */
    public static boolean isOpen(JFrame window) {
        for (java.awt.Component c : window.getLayeredPane().getComponentsInLayer(JLayeredPane.MODAL_LAYER)) {
            if (c instanceof JComponent jc && jc.getClientProperty(MenuNavigator.MODAL) != null) {
                return true;
            }
        }
        return false;
    }
}
