package com.spacegame.client.ui;

import com.spacegame.client.GameApp;
import com.spacegame.client.profile.Action;
import com.spacegame.client.audio.Sfx;
import com.spacegame.client.audio.Sound;
import com.spacegame.client.input.Gamepad;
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
        keys.add(UiKit.label("Touches du clavier (toujours actives) : clique sur une touche puis appuie sur la nouvelle.",
                UiKit.SMALL, UiKit.MUTED));
        keys.add(Box.createVerticalStrut(12));
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        GridBagConstraints k = new GridBagConstraints();
        k.insets = new Insets(4, 4, 4, 4);
        k.gridy = 0;
        k.anchor = GridBagConstraints.WEST;
        k.gridx = 1;
        grid.add(UiKit.label("Principale", UiKit.SMALL, UiKit.MUTED), k);
        k.gridx = 2;
        grid.add(UiKit.label("Secondaire", UiKit.SMALL, UiKit.MUTED), k);
        for (Action a : Action.values()) {
            k.gridy++;
            k.gridx = 0;
            JLabel l = UiKit.label(a.label, UiKit.BODY, UiKit.TEXT);
            l.setPreferredSize(new Dimension(170, 30));
            grid.add(l, k);
            UiKit.NeonButton[] pair = new UiKit.NeonButton[2];
            for (int slot = 0; slot < 2; slot++) {
                UiKit.NeonButton b = UiKit.button("", false);
                b.setPreferredSize(new Dimension(130, 36));
                final int s = slot;
                b.addActionListener(e -> startCapture(a, s));
                pair[slot] = b;
                k.gridx = 1 + slot;
                grid.add(b, k);
            }
            keyButtons.put(a, pair);
        }
        grid.setAlignmentX(Component.LEFT_ALIGNMENT);
        keys.add(grid);
        keys.add(Box.createVerticalStrut(8));
        keys.add(UiKit.label("Touches fixes : Échap (pause), 1-6 (objets), B (conquête), Tab (carte), M (radar), V (vue 3D), F10 (hôte : fin)",
                UiKit.SMALL, UiKit.MUTED));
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
            case KEYBOARD -> "Flèches ou ZQSD pour piloter, Espace pour tirer.";
            case KEYBOARD_MOUSE -> "Le vaisseau vise la souris · clic gauche : tir · clic droit : avancer · molette : téléport.";
            case GAMEPAD -> Gamepad.shared().status() + " · stick gauche : diriger · RT : avancer · RB : tir · B : téléport.";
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
                e.getValue()[slot].setText(KeyBindings.keyName(b.get(e.getKey(), slot)));
                e.getValue()[slot].setAccent(UiKit.CYAN);
            }
        }
    }

    private void startCapture(Action action, int slot) {
        stopCapture();
        refreshKeys();
        UiKit.NeonButton button = keyButtons.get(action)[slot];
        button.setText("Appuie…");
        button.setAccent(UiKit.GOLD);
        message.setForeground(UiKit.GOLD);
        message.setText("Nouvelle touche pour « " + action.label + " » (Échap : annuler, Retour arrière : vider)");
        capture = e -> {
            if (e.getID() != KeyEvent.KEY_PRESSED) {
                return true; // on avale aussi les relâchements pendant la capture
            }
            int code = e.getKeyCode();
            if (code == KeyEvent.VK_ESCAPE) {
                message.setText(" ");
            } else if (code == KeyEvent.VK_BACK_SPACE || code == KeyEvent.VK_DELETE) {
                app.profile().bindings().set(action, slot, 0);
                message.setForeground(UiKit.MUTED);
                message.setText("Touche retirée (pense à enregistrer).");
            } else {
                app.profile().bindings().set(action, slot, code);
                message.setForeground(UiKit.MUTED);
                message.setText("« " + action.label + " » : " + KeyBindings.keyName(code) + " (pense à enregistrer).");
            }
            stopCapture();
            refreshKeys();
            return true;
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(capture);
    }

    private void stopCapture() {
        if (capture != null) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(capture);
            capture = null;
        }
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
