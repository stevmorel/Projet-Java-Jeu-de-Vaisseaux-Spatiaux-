package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.Action;
import com.spacegame.client.audio.Sfx;
import com.spacegame.client.audio.Sound;
import com.spacegame.client.input.Gamepad;
import com.spacegame.client.input.PadButton;
import com.spacegame.client.profile.ControlMode;
import com.spacegame.client.profile.KeyBindings;
import com.spacegame.client.profile.PlayerProfile;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Map;

/**
 * Options : pseudo, touches de pilotage personnalisables (deux touches par action) et réglages d'affichage.
 * Pour changer une touche : cliquer sur la case, puis appuyer sur la nouvelle touche (Échap annule,
 * Retour arrière vide la case).
 */
@SuppressWarnings("serial")
public final class OptionsScreen extends Screen {

    private final JTextField nameField = UiKit.field("", 16);
    private final Map<Action, UiKit.NeonButton[]> keyButtons = new EnumMap<>(Action.class);
    private final JCheckBox fullscreen = checkbox("Plein écran");
    private final JCheckBox minimap = checkbox("Afficher le radar (touche M en jeu)");
    private final JCheckBox render3d = checkbox("Rendu 3D du monde (touche V en jeu)");
    private final JCheckBox fps = checkbox("Afficher les images par seconde (FPS)");
    private final JLabel message = UiKit.label(" ", UiKit.BODY_BOLD, UiKit.GREEN);

    private KeyEventDispatcher capture;
    private javax.swing.Timer padCapture;
    private final Map<ControlMode, UiKit.NeonButton> modeButtons = new EnumMap<>(ControlMode.class);
    private final JLabel modeHelp = UiKit.label(" ", UiKit.SMALL, UiKit.MUTED);
    private ControlMode selectedMode = ControlMode.KEYBOARD;
    private final JSlider[] volumeSliders = new JSlider[3];
    private final JLabel[] volumeLabels = new JLabel[3];
    private static final String[] VOLUME_NAMES = {"Volume général", "Musique", "Effets sonores"};

    public OptionsScreen(GameApp app) {
        super(app, "Options", true);

        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(8, 18, 8, 18);
        c.anchor = GridBagConstraints.NORTH;

        // --- Colonne commandes ---
        JPanel keys = card();
        keys.add(section("Commandes"));
        JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        modes.setOpaque(false);
        modes.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (ControlMode m : ControlMode.values()) {
            UiKit.NeonButton b = UiKit.button(m.label, false);
            b.setPreferredSize(new Dimension(180, 38));
            b.addActionListener(e -> selectMode(m));
            modeButtons.put(m, b);
            modes.add(b);
            modes.add(Box.createHorizontalStrut(8));
        }
        keys.add(modes);
        keys.add(Box.createVerticalStrut(6));
        keys.add(modeHelp);
        keys.add(Box.createVerticalStrut(12));
        keys.add(UiKit.label("Clique sur une case (ou valide-la à la manette), puis appuie sur la touche ou le bouton voulu.",
                UiKit.SMALL, UiKit.MUTED));
        keys.add(UiKit.label("Clic droit sur une case : la vider. Tout est modifiable, y compris la pause et les menus.",
                UiKit.SMALL, UiKit.MUTED));
        keys.add(Box.createVerticalStrut(8));
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        GridBagConstraints k = new GridBagConstraints();
        k.insets = new Insets(3, 4, 3, 4);
        k.gridy = 0;
        k.anchor = GridBagConstraints.WEST;
        String[] headers = {"Clavier", "Clavier (2)", "Manette"};
        for (int h = 0; h < headers.length; h++) {
            k.gridx = 1 + h;
            grid.add(UiKit.label(headers[h], UiKit.SMALL, UiKit.MUTED), k);
        }
        String[] sections = {"Pilotage", "Objets et jeu", "Menus, pause et carte"};
        for (Action a : Action.values()) {
            int section = a.group == Action.Group.MENU ? 2 : a.held ? 0 : 1;
            boolean first = a == Action.AIM || a == Action.ITEM_1 || a == Action.MENU_UP;
            if (first) {
                k.gridy++;
                k.gridx = 0;
                k.gridwidth = 4;
                JLabel title = UiKit.label(sections[section], UiKit.BODY_BOLD, UiKit.CYAN);
                title.setBorder(BorderFactory.createEmptyBorder(8, 0, 2, 0));
                grid.add(title, k);
                k.gridwidth = 1;
            }
            k.gridy++;
            k.gridx = 0;
            JLabel l = UiKit.label(a.label, UiKit.BODY, UiKit.TEXT);
            l.setPreferredSize(new Dimension(230, 30));
            grid.add(l, k);
            UiKit.NeonButton[] row = new UiKit.NeonButton[3];
            for (int slot = 0; slot < 3; slot++) {
                UiKit.NeonButton b = UiKit.button("", false);
                b.setPreferredSize(new Dimension(118, 32));
                final int s = slot;
                if (slot < 2 && a.padOnly()) {
                    b.setEnabled(false);
                } else {
                    b.addActionListener(e -> {
                        if (s < 2) {
                            startCapture(a, s);
                        } else {
                            startPadCapture(a);
                        }
                    });
                    b.addMouseListener(new java.awt.event.MouseAdapter() {
                        @Override
                        public void mousePressed(java.awt.event.MouseEvent e) {
                            if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                                clearBinding(a, s);
                            }
                        }
                    });
                }
                row[slot] = b;
                k.gridx = 1 + slot;
                grid.add(b, k);
            }
            keyButtons.put(a, row);
        }
        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(grid);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.setPreferredSize(new Dimension(660, 330));
        scroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        keys.add(scroll);
        keys.add(Box.createVerticalStrut(10));
        UiKit.NeonButton reset = UiKit.button("Touches par défaut", false);
        reset.addActionListener(e -> {
            app.profile().bindings().resetToDefaults();
            refreshKeys();
            message.setForeground(UiKit.MUTED);
            message.setText("Touches remises par défaut (pense à enregistrer).");
        });
        keys.add(reset);
        c.gridx = 0;
        content.add(keys, c);

        // --- Colonne pilote + affichage ---
        JPanel right = card();
        right.add(section("Pilote"));
        right.add(UiKit.label("Pseudo (lettres, chiffres, _ et -)", UiKit.SMALL, UiKit.MUTED));
        right.add(Box.createVerticalStrut(6));
        nameField.setMaximumSize(new Dimension(300, 38));
        nameField.setAlignmentX(Component.LEFT_ALIGNMENT);
        right.add(nameField);
        right.add(Box.createVerticalStrut(22));
        right.add(section("Affichage"));
        right.add(fullscreen);
        right.add(render3d);
        right.add(minimap);
        right.add(fps);
        right.add(Box.createVerticalStrut(16));
        right.add(section("Son"));
        int[] defaults = {80, 60, 80};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            volumeLabels[i] = UiKit.label(" ", UiKit.SMALL, UiKit.MUTED);
            volumeLabels[i].setAlignmentX(Component.LEFT_ALIGNMENT);
            JSlider slider = new JSlider(0, 100, defaults[i]);
            slider.setOpaque(false);
            slider.setFocusable(false);
            slider.setAlignmentX(Component.LEFT_ALIGNMENT);
            slider.setMaximumSize(new Dimension(300, 26));
            slider.addChangeListener(e -> {
                updateVolumeLabel(idx);
                applyVolumes();
                if (!slider.getValueIsAdjusting() && idx != 1) {
                    Sound.play(idx == 2 ? Sfx.SHOT_PLAYER : Sfx.UI_CLICK, 0.8, 0);
                }
            });
            volumeSliders[i] = slider;
            right.add(volumeLabels[i]);
            right.add(slider);
        }
        right.add(Box.createVerticalStrut(26));
        UiKit.NeonButton save = UiKit.button("Enregistrer", true);
        save.addActionListener(e -> save());
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(save);
        right.add(row);
        right.add(Box.createVerticalStrut(10));
        right.add(message);
        c.gridx = 1;
        content.add(right, c);

        add(content);
    }

    @Override
    public void onShow() {
        PlayerProfile p = app.profile();
        nameField.setText(p.name());
        fullscreen.setSelected(p.fullscreen());
        minimap.setSelected(p.showMinimap());
        render3d.setSelected(p.render3d());
        fps.setSelected(p.showFps());
        message.setText(" ");
        refreshKeys();
        int[] v = p.volumes();
        for (int i = 0; i < 3; i++) {
            volumeSliders[i].setValue(v[i]);
            updateVolumeLabel(i);
        }
        Gamepad.shared().poll(0);
        selectMode(p.controlMode());
    }

    @Override
    public void removeNotify() {
        stopCapture();
        super.removeNotify();
    }

    private void save() {
        PlayerProfile p = app.profile();
        p.setName(nameField.getText());
        nameField.setText(p.name());
        p.setFullscreen(fullscreen.isSelected());
        p.setShowMinimap(minimap.isSelected());
        p.setRender3d(render3d.isSelected());
        p.setShowFps(fps.isSelected());
        p.setControlMode(selectedMode);
        p.setVolumes(volumeSliders[0].getValue(), volumeSliders[1].getValue(), volumeSliders[2].getValue());
        p.save();
        app.applyDisplaySettings();
        message.setForeground(UiKit.GREEN);
        message.setText("Réglages enregistrés ✓");
    }

    private void selectMode(ControlMode mode) {
        selectedMode = mode;
        for (Map.Entry<ControlMode, UiKit.NeonButton> e : modeButtons.entrySet()) {
            e.getValue().setAccent(e.getKey() == mode ? UiKit.GOLD : UiKit.CYAN);
            e.getValue().setText((e.getKey() == mode ? "✓ " : "") + e.getKey().label);
        }
        modeHelp.setText(switch (mode) {
            case KEYBOARD -> "Touches du clavier ci-dessous (colonnes Clavier).";
            case KEYBOARD_MOUSE -> "Le vaisseau vise la souris · clic gauche : tir · clic droit : avancer · molette : téléport.";
            case GAMEPAD -> Gamepad.shared().status() + " · boutons ci-dessous (colonne Manette), menus compris.";
        });
        modeHelp.setForeground(mode == ControlMode.GAMEPAD && !Gamepad.shared().connected() ? UiKit.GOLD : UiKit.MUTED);
    }

    private void updateVolumeLabel(int i) {
        volumeLabels[i].setText(VOLUME_NAMES[i] + " : " + volumeSliders[i].getValue() + " %");
    }

    /** Les volumes s'appliquent tout de suite pour qu'on entende le réglage. */
    private void applyVolumes() {
        if (volumeSliders[2] == null) {
            return;
        }
        Sound.setVolumes(volumeSliders[0].getValue() / 100.0, volumeSliders[1].getValue() / 100.0,
                volumeSliders[2].getValue() / 100.0);
    }

    private void refreshKeys() {
        KeyBindings b = app.profile().bindings();
        for (Map.Entry<Action, UiKit.NeonButton[]> e : keyButtons.entrySet()) {
            for (int slot = 0; slot < 2; slot++) {
                e.getValue()[slot].setText(e.getKey().padOnly() ? "" : KeyBindings.keyName(b.get(e.getKey(), slot)));
                e.getValue()[slot].setAccent(UiKit.CYAN);
            }
            PadButton pb = b.pad(e.getKey());
            e.getValue()[2].setText(pb.label);
            e.getValue()[2].setAccent(pb == PadButton.NONE ? UiKit.CYAN : new java.awt.Color(pb.color));
        }
    }

    private void clearBinding(Action action, int slot) {
        stopCapture();
        if (slot < 2) {
            app.profile().bindings().set(action, slot, 0);
        } else {
            app.profile().bindings().setPad(action, PadButton.NONE);
        }
        message.setForeground(UiKit.MUTED);
        message.setText("« " + action.label + " » : case vidée (pense à enregistrer).");
        refreshKeys();
    }

    private void startCapture(Action action, int slot) {
        stopCapture();
        refreshKeys();
        UiKit.NeonButton button = keyButtons.get(action)[slot];
        button.setText("Appuie…");
        button.setAccent(UiKit.GOLD);
        message.setForeground(UiKit.GOLD);
        message.setText("Nouvelle touche pour « " + action.label + " » (clic ailleurs : annuler)");
        com.spacegame.client.input.MenuNavigator.setSuspended(true);
        capture = e -> {
            if (e.getID() != KeyEvent.KEY_PRESSED) {
                return true; // on avale aussi les relâchements pendant la capture
            }
            int code = e.getKeyCode();
            app.profile().bindings().set(action, slot, code);
            message.setForeground(UiKit.MUTED);
            message.setText("« " + action.label + " » : " + KeyBindings.keyName(code) + " (pense à enregistrer).");
            stopCapture();
            refreshKeys();
            return true;
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(capture);
        cancelOnClick();
    }

    /** Capture d'un bouton de manette (ou d'un stick pour « Diriger »). */
    private void startPadCapture(Action action) {
        stopCapture();
        refreshKeys();
        UiKit.NeonButton button = keyButtons.get(action)[2];
        button.setText("Appuie…");
        button.setAccent(UiKit.GOLD);
        message.setForeground(UiKit.GOLD);
        message.setText(action.padOnly() ? "Pousse le stick qui dirigera le vaisseau"
                : "Appuie sur le bouton de la manette pour « " + action.label + " » (même bouton : le retirer)");
        com.spacegame.client.input.MenuNavigator.setSuspended(true);
        Gamepad pad = Gamepad.shared();
        padCapture = new javax.swing.Timer(16, null);
        final boolean[] armed = {false};
        padCapture.addActionListener(ev -> {
            pad.poll(0.016);
            if (!armed[0]) {
                // attend que tous les boutons soient relâchés (le bouton qui a ouvert la capture)
                armed[0] = PadButton.firstHeld(pad) == null;
                return;
            }
            PadButton chosen = null;
            if (action.padOnly()) {
                if (Math.hypot(pad.leftX(), pad.leftY()) > 0.6) {
                    chosen = PadButton.LEFT_STICK;
                } else if (Math.hypot(pad.rightX(), pad.rightY()) > 0.6) {
                    chosen = PadButton.RIGHT_STICK;
                }
            } else {
                chosen = PadButton.firstPressed(pad);
            }
            if (chosen == null) {
                return;
            }
            KeyBindings b = app.profile().bindings();
            if (!action.padOnly() && chosen == b.pad(action)) {
                chosen = PadButton.NONE;
            }
            b.setPad(action, chosen);
            message.setForeground(UiKit.MUTED);
            message.setText("« " + action.label + " » : " + chosen.label + " (pense à enregistrer).");
            stopCapture();
            refreshKeys();
        });
        padCapture.start();
        cancelOnClick();
    }

    /** Un clic n'importe où annule la capture en cours. */
    private void cancelOnClick() {
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(cancelListener, java.awt.AWTEvent.MOUSE_EVENT_MASK);
    }

    private final java.awt.event.AWTEventListener cancelListener = ev -> {
        if (ev.getID() == java.awt.event.MouseEvent.MOUSE_PRESSED && (capture != null || padCapture != null)) {
            javax.swing.SwingUtilities.invokeLater(() -> {
                stopCapture();
                refreshKeys();
                message.setText(" ");
            });
        }
    };

    private void stopCapture() {
        if (capture != null) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(capture);
            capture = null;
        }
        if (padCapture != null) {
            padCapture.stop();
            padCapture = null;
        }
        java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(cancelListener);
        com.spacegame.client.input.MenuNavigator.setSuspended(false);
    }

    private static JPanel card() {
        JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                UiKit.smooth(g2);
                UiKit.panel(g2, 0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        return p;
    }

    private static JComponent section(String text) {
        JLabel l = UiKit.label(text, UiKit.H2, UiKit.CYAN);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        return l;
    }

    private static JCheckBox checkbox(String text) {
        JCheckBox box = new JCheckBox(text);
        box.setOpaque(false);
        box.setFont(UiKit.BODY);
        box.setForeground(UiKit.TEXT);
        box.setFocusPainted(false);
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        return box;
    }
}
