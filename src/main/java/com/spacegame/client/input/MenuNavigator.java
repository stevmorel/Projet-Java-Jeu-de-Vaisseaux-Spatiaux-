package com.spacegame.client.input;

import com.spacegame.client.audio.Sfx;
import com.spacegame.client.audio.Sound;
import com.spacegame.client.profile.Action;
import com.spacegame.client.profile.KeyBindings;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Navigation dans tous les menus à la manette (et au clavier) : les directions déplacent une sélection dorée de
 * bouton en bouton selon leur position à l'écran, « Valider » clique, « Retour » revient en arrière. Les curseurs
 * se règlent avec gauche/droite, les listes défilent, et un champ de texte ouvre un clavier virtuel. Les boutons
 * utilisés sont ceux réglés dans Options (groupe « Menus ») ; le stick gauche navigue toujours en plus.
 * <p>
 * Inactif pendant une partie : le jeu gère alors lui-même la manette.
 */
public final class MenuNavigator {

    /** Propriété client : {@link Runnable} à exécuter quand on valide ce composant (cartes cliquables). */
    public static final String CLICK = "nav.click";
    /** Propriété client : bouton « Retour » de l'écran. */
    public static final String BACK = "nav.back";
    /** Propriété client : composant sélectionné en premier. */
    public static final String DEFAULT = "nav.default";
    /** Propriété client d'une fenêtre par-dessus l'écran (clavier virtuel) : seule zone navigable. */
    public static final String MODAL = "nav.modal";

    private static volatile boolean suspended;

    private final JFrame window;
    private final Supplier<KeyBindings> bindings;
    private final BooleanSupplier inGame;
    private final Runnable onPadUsed;
    private final Gamepad pad = Gamepad.shared();
    private final Timer timer;
    private final Highlight highlight = new Highlight();
    private Component selected;
    private boolean visible;
    private int repeatDir = -1;
    private double repeatTimer;
    private long lastTick = System.nanoTime();

    /**
     * @param window    fenêtre du jeu
     * @param bindings  réglages des touches et boutons
     * @param inGame    vrai pendant une partie (la navigation se met alors en veille)
     * @param onPadUsed appelé quand la manette est utilisée dans un menu (bascule en mode Manette)
     */
    public MenuNavigator(JFrame window, Supplier<KeyBindings> bindings, BooleanSupplier inGame, Runnable onPadUsed) {
        this.window = window;
        this.bindings = bindings;
        this.inGame = inGame;
        this.onPadUsed = onPadUsed;
        window.setGlassPane(highlight);
        highlight.setVisible(true);
        timer = new Timer(16, e -> tick());
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::onKey);
        Toolkit.getDefaultToolkit().addAWTEventListener(ev -> {
            if (ev.getID() == MouseEvent.MOUSE_MOVED && visible) {
                visible = false;
                highlight.repaint();
            }
        }, AWTEvent.MOUSE_MOTION_EVENT_MASK);
    }

    public void start() {
        timer.start();
    }

    /** Met la navigation en pause (capture d'une touche dans les Options). */
    public static void setSuspended(boolean value) {
        suspended = value;
    }

    // ------------------------------------------------------------------------------------------

    private static final int UP = 0;
    private static final int DOWN = 1;
    private static final int LEFT = 2;
    private static final int RIGHT = 3;
    private static final Action[] DIRS = {Action.MENU_UP, Action.MENU_DOWN, Action.MENU_LEFT, Action.MENU_RIGHT};
    private static final int[] STICK = {Gamepad.LS_UP, Gamepad.LS_DOWN, Gamepad.LS_LEFT, Gamepad.LS_RIGHT};

    private void tick() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastTick) / 1e9);
        lastTick = now;
        if (inGame.getAsBoolean() || suspended) {
            if (visible) {
                visible = false;
                highlight.repaint();
            }
            return;
        }
        pad.poll(dt);
        if (!pad.connected()) {
            return;
        }
        if (pad.hadActivity()) {
            onPadUsed.run();
        }
        KeyBindings b = bindings.get();
        int dir = -1;
        boolean fresh = false;
        for (int d = 0; d < 4; d++) {
            int mask = b.pad(DIRS[d]).mask | STICK[d];
            if (pad.held(mask)) {
                dir = d;
                fresh = pad.pressed(b.pad(DIRS[d]).mask) || pad.pressed(STICK[d]);
            }
        }
        if (dir < 0) {
            repeatDir = -1;
        } else if (fresh || dir != repeatDir) {
            repeatDir = dir;
            repeatTimer = 0.4;
            move(dir);
        } else {
            repeatTimer -= dt;
            if (repeatTimer <= 0) {
                repeatTimer = 0.11;
                move(dir);
            }
        }
        if (pressed(b, Action.CONFIRM)) {
            activate();
        } else if (pressed(b, Action.CANCEL)) {
            back();
        }
        if (Math.abs(pad.rightY()) > 0.2) {
            scroll(pad.rightY() * dt * 900);
        }
    }

    private boolean pressed(KeyBindings b, Action a) {
        PadButton pb = b.pad(a);
        return pb.mask != 0 && pad.pressed(pb.mask);
    }

    /** Clavier : les touches du groupe « Menus » naviguent aussi (sauf pendant la saisie d'un texte). */
    private boolean onKey(KeyEvent e) {
        if (e.getID() != KeyEvent.KEY_PRESSED || inGame.getAsBoolean() || suspended
                || e.getComponent() instanceof JTextField || !window.isActive()) {
            return false;
        }
        Action a = bindings.get().actionFor(e.getKeyCode(), Action.Group.MENU);
        if (a == null) {
            return false;
        }
        switch (a) {
            case MENU_UP -> move(UP);
            case MENU_DOWN -> move(DOWN);
            case MENU_LEFT -> move(LEFT);
            case MENU_RIGHT -> move(RIGHT);
            case CONFIRM -> {
                if (!visible || selected == null) {
                    return false;
                }
                activate();
            }
            case CANCEL -> back();
            default -> {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------

    private Container root() {
        JLayeredPane layers = window.getLayeredPane();
        for (Component c : layers.getComponentsInLayer(JLayeredPane.MODAL_LAYER)) {
            if (c.isVisible() && c instanceof JComponent jc && jc.getClientProperty(MODAL) != null) {
                return jc;
            }
        }
        return window.getContentPane();
    }

    private List<Component> candidates() {
        List<Component> list = new ArrayList<>();
        collect(root(), list);
        return list;
    }

    private static void collect(Container c, List<Component> out) {
        for (Component child : c.getComponents()) {
            if (!child.isShowing()) {
                continue;
            }
            boolean nav = child.isEnabled() && (child instanceof AbstractButton || child instanceof JSlider
                    || child instanceof JTextField
                    || (child instanceof JComponent jc && jc.getClientProperty(CLICK) != null));
            if (nav && visibleArea(child).width > 4) {
                out.add(child);
            } else if (child instanceof Container cc && !(child instanceof JSlider)) {
                collect(cc, out);
            }
        }
    }

    /** Partie visible d'un composant (dans une liste qui défile). */
    private static Rectangle visibleArea(Component c) {
        Rectangle r = new Rectangle(0, 0, c.getWidth(), c.getHeight());
        if (c instanceof JComponent jc) {
            r = jc.getVisibleRect();
        }
        return r;
    }

    private Rectangle boundsOnScreen(Component c) {
        Point p = SwingUtilities.convertPoint(c.getParent(), c.getLocation(), window.getRootPane());
        return new Rectangle(p.x, p.y, c.getWidth(), c.getHeight());
    }

    private void move(int dir) {
        List<Component> list = candidates();
        if (list.isEmpty()) {
            if (dir == UP || dir == DOWN) {
                scroll(dir == UP ? -120 : 120);
            }
            return;
        }
        if (selected == null || !list.contains(selected) || !visible) {
            select(defaultOf(list));
            return;
        }
        if (selected instanceof JSlider slider && (dir == LEFT || dir == RIGHT)) {
            slider.setValue(slider.getValue() + (dir == RIGHT ? 5 : -5));
            return;
        }
        Rectangle from = boundsOnScreen(selected);
        double fx = from.getCenterX();
        double fy = from.getCenterY();
        Component best = null;
        double bestScore = Double.MAX_VALUE;
        for (Component c : list) {
            if (c == selected) {
                continue;
            }
            Rectangle r = boundsOnScreen(c);
            double dx = r.getCenterX() - fx;
            double dy = r.getCenterY() - fy;
            double along = switch (dir) {
                case UP -> -dy;
                case DOWN -> dy;
                case LEFT -> -dx;
                default -> dx;
            };
            double across = dir == UP || dir == DOWN ? Math.abs(dx) : Math.abs(dy);
            if (along <= 4) {
                continue;
            }
            double score = along + across * 2.2;
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }
        if (best != null) {
            select(best);
        } else if (dir == UP || dir == DOWN) {
            scroll(dir == UP ? -120 : 120);
        }
    }

    private static Component defaultOf(List<Component> list) {
        for (Component c : list) {
            if (c instanceof JComponent jc && jc.getClientProperty(DEFAULT) != null) {
                return c;
            }
        }
        for (Component c : list) {
            if (!(c instanceof JComponent jc && jc.getClientProperty(BACK) != null)) {
                return c;
            }
        }
        return list.get(0);
    }

    private void select(Component c) {
        selected = c;
        visible = true;
        if (c instanceof JComponent jc) {
            jc.scrollRectToVisible(new Rectangle(0, -20, c.getWidth(), c.getHeight() + 40));
        }
        Sound.play(Sfx.UI_HOVER, 0.3, 0);
        highlight.repaint();
    }

    private void activate() {
        if (selected == null || !selected.isShowing() || !visible) {
            move(DOWN);
            return;
        }
        if (selected instanceof AbstractButton button) {
            button.doClick(60);
        } else if (selected instanceof JTextField field) {
            VirtualKeyboard.open(window, field);
        } else if (selected instanceof JComponent jc && jc.getClientProperty(CLICK) instanceof Runnable r) {
            Sound.play(Sfx.UI_CLICK, 0.6, 0);
            r.run();
        }
        highlight.repaint();
    }

    private void back() {
        Container root = root();
        if (root instanceof JComponent jc && jc.getClientProperty(MODAL) instanceof Runnable close) {
            close.run();
            selected = null;
            return;
        }
        for (Component c : candidates()) {
            if (c instanceof AbstractButton b && b.getClientProperty(BACK) != null) {
                b.doClick(60);
                selected = null;
                return;
            }
        }
    }

    private void scroll(double amount) {
        Component from = selected != null && selected.isShowing() ? selected : null;
        JScrollPane pane = from != null ? (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, from) : null;
        if (pane == null) {
            pane = findScroll(root());
        }
        if (pane != null) {
            javax.swing.JScrollBar bar = pane.getVerticalScrollBar();
            bar.setValue(bar.getValue() + (int) Math.round(amount));
            highlight.repaint();
        }
    }

    private static JScrollPane findScroll(Container c) {
        for (Component child : c.getComponents()) {
            if (!child.isShowing()) {
                continue;
            }
            if (child instanceof JScrollPane sp) {
                return sp;
            }
            if (child instanceof Container cc) {
                JScrollPane found = findScroll(cc);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Cadre doré autour du composant sélectionné (dessiné par-dessus toute la fenêtre). */
    @SuppressWarnings("serial")
    private final class Highlight extends JComponent {
        Highlight() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (!visible || selected == null || !selected.isShowing() || inGame.getAsBoolean()) {
                return;
            }
            Rectangle vis = visibleArea(selected);
            if (vis.width <= 0 || vis.height <= 0) {
                return;
            }
            Point p = SwingUtilities.convertPoint(selected, vis.x, vis.y, this);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D.Double r = new RoundRectangle2D.Double(p.x - 4, p.y - 4, vis.width + 8, vis.height + 8,
                    18, 18);
            g2.setColor(new Color(255, 205, 80, 60));
            g2.setStroke(new BasicStroke(7f));
            g2.draw(r);
            g2.setColor(new Color(255, 215, 90));
            g2.setStroke(new BasicStroke(2.4f));
            g2.draw(r);
            g2.dispose();
        }
    }
}
