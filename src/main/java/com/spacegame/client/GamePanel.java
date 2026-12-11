package com.spacegame.client;

import com.spacegame.client.audio.Sfx;
import com.spacegame.client.audio.Sound;
import com.spacegame.client.hud.Hotbar;
import com.spacegame.client.input.Gamepad;
import com.spacegame.client.input.PadButton;
import com.spacegame.client.profile.ControlMode;
import com.spacegame.client.hud.Radar;
import com.spacegame.client.hud.Waypoint;
import com.spacegame.client.hud.WorldMap;
import com.spacegame.client.profile.Action;
import com.spacegame.client.profile.KeyBindings;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.profile.StatsTracker;
import com.spacegame.client.profile.TerritoryRules;
import com.spacegame.client.render.CreatureRenderer;
import com.spacegame.client.render.ShipRenderer;
import com.spacegame.client.render.TerritoryRenderer;
import com.spacegame.client.render.SpaceBackground;
import com.spacegame.client.render3d.Camera3D;
import com.spacegame.client.render3d.Scene3D;
import com.spacegame.model.AsteroidState;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PickupState;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ItemType;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.ProjectileState;
import com.spacegame.model.Region;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.ThreatClass;
import com.spacegame.network.TcpLobbyClient;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.RadialGradientPaint;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Écran de jeu : dessine le monde continu autour du vaisseau local (caméra qui le suit), les effets de
 * particules, les créatures et le HUD (PV, score, région traversée, radar circulaire, point de passage,
 * classement en direct, statut réseau), ainsi que les écrans superposés : carte du monde (Tab), salle d'attente,
 * pause, vaisseau détruit et classement de fin de partie.
 * <p>
 * Il ne connaît que {@link GameSession} : la même classe sert en solo et en réseau.
 */
@SuppressWarnings("serial")
public final class GamePanel extends JPanel {

    /** Demandes de l'écran de jeu vers l'application. */
    public interface Listener {
        /** Le joueur veut quitter la partie (retour au menu ou fermeture). */
        void onExitRequested();
    }

    private static final int FRAME_MS = 16; // ≈ 60 FPS
    private static final Font HUD_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 14);
    private static final Font SMALL_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    private static final Font LABEL_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Font BIG_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 30);
    private static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    private static final Color PANEL_BG = new Color(8, 14, 32, 190);
    private static final Color PANEL_BORDER = new Color(90, 160, 255, 110);
    private static final Color CYAN = new Color(90, 220, 255);
    private static final Color TEXT = new Color(225, 235, 255);
    private static final Color MUTED = new Color(150, 165, 200);

    private final GameSession session;
    private final KeyBindings bindings;
    private final PlayerProfile profile;
    private final Listener listener;
    private final StatsTracker tracker;
    private final InputController input;
    private final Timer timer;
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private final SpaceBackground background = new SpaceBackground();
    private final RegionMap regions = RegionMap.shared();
    private final List<Toast> toasts = new ArrayList<>();
    private final Radar radar = new Radar();
    private final WorldMap worldMap = new WorldMap(this::setWaypoint);
    private final Map<Integer, String> bountyNames = new HashMap<>();
    private Waypoint waypoint;
    private final Hotbar hotbar = new Hotbar();

    private GameSnapshot current;
    private long lastEventId;
    private long lastFrameNanos = System.nanoTime();
    private long fpsWindowStart = System.nanoTime();
    private int framesInWindow;
    private int fps;
    private double time;
    private double frameDt;

    private double camX;
    private double camY;
    private boolean cameraReady;
    private Region shownRegion;
    private double regionBannerTimer;

    private boolean paused;
    private boolean showMinimap;
    /** Rendu 3D (caméra inclinée) ou vue de dessus 2D d'origine. */
    private boolean render3d;
    private final Scene3D scene = new Scene3D();
    /** Caméra 3D de l'image en cours ({@code null} en vue 2D). */
    private Camera3D cam;
    private final double[] proj = new double[3];

    // Commandes : souris et manette
    private ControlMode controlMode;
    private final Gamepad pad = Gamepad.shared();
    private int mouseX = -1;
    private int mouseY = -1;
    private boolean mouseFire;
    private boolean mouseThrust;
    private double mouseTeleport;
    /** Bouton choisi dans le menu pause (0 reprendre, 1 quitter). */
    private int pauseSelection;

    // Son et effets visuels
    private Set<Integer> knownProjectiles = new HashSet<>();
    private boolean projectilesPrimed;
    private int lastHp = -1;
    private double alarmTimer;
    private double trauma;
    private double shakeX;
    private double shakeY;
    private double damageFlash;
    private final List<Flash> flashes = new ArrayList<>();
    private List<TcpLobbyClient.Score> ranking;
    private double rankingTimer;
    private final Rectangle resumeButton = new Rectangle();
    private final Rectangle quitButton = new Rectangle();

    /**
     * @param session  partie à afficher (solo ou réseau)
     * @param profile  profil du joueur (touches, réglages, statistiques des missions) ; {@code null} = réglages
     *                 par défaut et aucune statistique enregistrée
     * @param listener reçoit la demande de sortie (peut être {@code null})
     */
    public GamePanel(GameSession session, PlayerProfile profile, Listener listener) {
        this.session = session;
        this.profile = profile;
        this.listener = listener;
        this.bindings = profile != null ? profile.bindings() : new KeyBindings();
        this.showMinimap = profile == null || profile.showMinimap();
        this.render3d = profile == null || profile.render3d();
        this.controlMode = profile != null ? profile.controlMode() : ControlMode.KEYBOARD;
        this.tracker = profile != null
                ? new StatsTracker(profile, session.localPlayerId(), session.isOnline(), this::toast)
                : null;

        setPreferredSize(new Dimension((int) GameConfig.VIEW_WIDTH, (int) GameConfig.VIEW_HEIGHT));
        setBackground(Color.BLACK);
        setFocusable(true);
        setDoubleBuffered(true);
        setFocusTraversalKeysEnabled(false);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                mouseX = e.getX();
                mouseY = e.getY();
                if (flyingWithMouse()) {
                    if (e.getButton() == MouseEvent.BUTTON1) {
                        mouseFire = true;
                    } else if (e.getButton() == MouseEvent.BUTTON3) {
                        mouseThrust = true;
                    } else if (e.getButton() == MouseEvent.BUTTON2) {
                        requestCapture();
                    }
                    return;
                }
                if (worldMap.isOpen() && !paused) {
                    worldMap.mousePressed(e);
                } else if (paused) {
                    if (resumeButton.contains(e.getPoint())) {
                        setPausedState(false);
                    } else if (quitButton.contains(e.getPoint())) {
                        requestExit();
                    }
                } else if (ranking != null) {
                    ranking = null;
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    mouseFire = false;
                } else if (e.getButton() == MouseEvent.BUTTON3) {
                    mouseThrust = false;
                }
                if (worldMap.isOpen() && !paused) {
                    worldMap.mouseReleased(e);
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
                if (worldMap.isOpen() && !paused) {
                    worldMap.mouseDragged(e);
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
                if (worldMap.isOpen()) {
                    worldMap.mouseMoved(e);
                }
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (worldMap.isOpen() && !paused) {
                    worldMap.mouseWheel(e, e.getWheelRotation());
                } else if (flyingWithMouse()) {
                    mouseTeleport = 0.15; // molette : téléportation
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);

        if (profile != null) {
            session.declareTerritories(profile.territoryList());
        }
        input = new InputController(bindings, session::setInput, this::onCommands);
        input.attach(this);

        timer = new Timer(FRAME_MS, this::onFrame);
        timer.start();
        Sound.music(Sound.Music.GAME);
    }

    /** Arrête l'animation et enregistre les statistiques (à appeler quand on quitte l'écran). */
    public void stop() {
        timer.stop();
        Sound.setThrust(0);
        Sound.setIntensity(0);
        Sound.music(Sound.Music.MENU);
        if (tracker != null) {
            tracker.finish();
        }
    }

    /** Affiche un message temporaire en haut de l'écran (ex. mission accomplie). */
    public void toast(String message) {
        if (message.startsWith("Mission accomplie") || message.contains("jetons gagnés")) {
            Sound.play(Sfx.REWARD, 0.8, 0);
        }
        toasts.add(new Toast(message, 4.5));
    }

    /** Affiche le classement de fin de partie par-dessus le jeu. */
    public void showRanking(List<TcpLobbyClient.Score> scores) {
        this.ranking = new ArrayList<>(scores);
        this.rankingTimer = 12;
    }

    // ------------------------------------------------------------------------------------------
    // Clavier hors pilotage
    // ------------------------------------------------------------------------------------------

    /**
     * Action « une pression » venant du clavier ou de la manette. Le contexte décide : menu pause, classement,
     * carte, salle d'attente ou vol.
     */
    /**
     * Une touche ou un bouton peut servir à plusieurs actions (Échap = pause et retour, A = valider et lancer) :
     * seule la première action utile dans la situation du moment est exécutée.
     */
    private void onCommands(List<Action> actions) {
        for (Action a : actions) {
            if (onCommand(a)) {
                return;
            }
        }
    }

    /** @return vrai si l'action a servi dans la situation actuelle */
    private boolean onCommand(Action a) {
        if (paused) {
            switch (a) {
                case MENU_UP, MENU_DOWN -> {
                    pauseSelection = 1 - pauseSelection;
                    Sound.play(Sfx.UI_HOVER, 0.4, 0);
                }
                case CONFIRM -> {
                    Sound.play(Sfx.UI_CLICK, 0.6, 0);
                    if (pauseSelection == 0) {
                        setPausedState(false);
                    } else {
                        requestExit();
                    }
                }
                case CANCEL, PAUSE -> setPausedState(false);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (ranking != null) {
            if (a == Action.CONFIRM || a == Action.CANCEL || a == Action.PAUSE) {
                ranking = null;
                return true;
            }
            return false;
        }
        if (worldMap.isOpen()) {
            switch (a) {
                case CANCEL, MAP, PAUSE -> toggleMap();
                case CONFIRM -> worldMap.confirmAtCenter();
                case MAP_RECENTER -> worldMap.recenter();
                case MAP_CLEAR -> setWaypoint(null);
                case ZOOM_IN -> worldMap.zoomBy(1.25);
                case ZOOM_OUT -> worldMap.zoomBy(0.8);
                case MENU_UP -> worldMap.pan(0, -90);
                case MENU_DOWN -> worldMap.pan(0, 90);
                case MENU_LEFT -> worldMap.pan(-90, 0);
                case MENU_RIGHT -> worldMap.pan(90, 0);
                default -> {
                    return false;
                }
            }
            return true;
        }
        int item = a.itemIndex();
        if (item >= 0) {
            useItem(ItemType.of(item));
            return true;
        }
        switch (a) {
            case PAUSE -> {
                pauseSelection = 0;
                setPausedState(true);
            }
            case START_MATCH, CONFIRM -> {
                if (!(session.isOnline() && current == null && session.canControlMatch())) {
                    return false;
                }
                session.startMatch();
            }
            case END_MATCH -> {
                if (!(session.canControlMatch() && current != null)) {
                    return false;
                }
                session.endMatch();
            }
            case CONQUER -> requestCapture();
            case MAP -> {
                if (current == null) {
                    return false;
                }
                toggleMap();
            }
            case VIEW_3D -> {
                render3d = !render3d;
                if (profile != null) {
                    profile.setRender3d(render3d);
                }
                toast(render3d ? "Vue 3D" : "Vue de dessus 2D");
            }
            case RADAR -> {
                showMinimap = !showMinimap;
                if (profile != null) {
                    profile.setShowMinimap(showMinimap);
                }
            }
            case LEVEL_UP -> session.adjustLevel(+1);
            case LEVEL_DOWN -> session.adjustLevel(-1);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void setPausedState(boolean value) {
        paused = value;
        input.setEnabled(!value && !worldMap.isOpen());
        session.setPaused(value || (worldMap.isOpen() && !session.isOnline()));
    }

    /**
     * Ouvre ou ferme la carte. En solo, le jeu est suspendu pendant la consultation ; en ligne, la partie continue
     * (le vaisseau s'arrête de piloter tant que la carte est ouverte).
     */
    private void toggleMap() {
        if (worldMap.isOpen()) {
            worldMap.close();
        } else {
            worldMap.open(current == null ? null : current.findShip(session.localPlayerId()));
        }
        setPausedState(paused);
    }

    /** Touche 1 à 6 : active l'objet si le joueur en possède (le serveur confirme). */
    private void useItem(ItemType item) {
        if (item == null || paused || worldMap.isOpen() || current == null) {
            return;
        }
        if (profile == null || !profile.canUse(item)) {
            toast(item.label + " : rien dans l'inventaire — achète-le à la Boutique");
            return;
        }
        if (!hotbar.ready(item)) {
            return;
        }
        session.useItem(item);
    }

    /** Touche B : conquête du secteur courant (vérifie d'abord que le joueur peut la payer). */
    private void requestCapture() {
        ShipState me = current == null ? null : current.findShip(session.localPlayerId());
        if (me == null || paused || worldMap.isOpen() || !me.alive) {
            return;
        }
        int sx = RegionMap.sectorIndex(me.x);
        int sy = RegionMap.sectorIndex(me.y);
        if (profile != null && profile.hasTerritory() && !profile.ownsSector(sx, sy)
                && profile.tokens() < TerritoryRules.claimCost(sx, sy)) {
            toast("Conquête : il faut " + TerritoryRules.claimCost(sx, sy) + " jetons (tu en as " + profile.tokens() + ")");
            return;
        }
        session.requestCapture();
    }

    /** Nouveau point de passage choisi sur la carte ({@code null} = effacé). */
    private void setWaypoint(Waypoint value) {
        waypoint = value;
        if (value != null) {
            toast("Point de passage : " + value.label());
        }
    }

    /** Vrai si la cible de la carte a déjà été obtenue aujourd'hui (profil). */
    private boolean isTargetDone(int targetId) {
        return profile != null && profile.isTargetDone(RegionMap.currentDay(), targetId);
    }

    // ------------------------------------------------------------------------------------------
    // Souris et manette
    // ------------------------------------------------------------------------------------------

    /** Vrai si la souris pilote (mode clavier + souris, en vol, sans menu ni carte). */
    private boolean flyingWithMouse() {
        return controlMode == ControlMode.KEYBOARD_MOUSE && flying();
    }

    private boolean flying() {
        ShipState me = current == null ? null : current.findShip(session.localPlayerId());
        return me != null && me.alive && !paused && !worldMap.isOpen() && ranking == null;
    }

    /** Commandes de la souris ou de la manette pour cette image. */
    private void updateControls(double dt) {
        pad.poll(dt);
        String[] labels = new String[6];
        for (int i = 0; i < 6; i++) {
            Action a = Action.values()[Action.ITEM_1.ordinal() + i];
            labels[i] = controlMode == ControlMode.GAMEPAD ? bindings.describePad(a)
                    : KeyBindings.keyName(bindings.get(a, KeyBindings.PRIMARY));
        }
        hotbar.setKeyLabels(labels);
        worldMap.setPadMode(controlMode == ControlMode.GAMEPAD);
        if (controlMode == ControlMode.GAMEPAD && worldMap.isOpen()) {
            worldMap.setPadHint("Stick gauche / croix : déplacer   " + padPart(Action.CONFIRM, "point de passage")
                    + padPart(Action.MAP_CLEAR, "l'effacer") + padPart(Action.ZOOM_IN, "zoom +") + padPart(Action.ZOOM_OUT, "zoom −")
                    + padPart(Action.MAP_RECENTER, "recentrer") + padPart(Action.CANCEL, "fermer"));
        }
        if (pad.hadActivity() && controlMode != ControlMode.GAMEPAD) {
            setControlMode(ControlMode.GAMEPAD);
            toast("Manette détectée : pilotage à la manette");
        }
        mouseTeleport = Math.max(0, mouseTeleport - dt);
        ShipState me = current == null ? null : current.findShip(session.localPlayerId());
        boolean flying = flying();
        PlayerInput ext = PlayerInput.NONE;
        if (controlMode == ControlMode.KEYBOARD_MOUSE) {
            setCursor(Cursor.getPredefinedCursor(flying ? Cursor.CROSSHAIR_CURSOR : Cursor.DEFAULT_CURSOR));
            if (flying && mouseX >= 0) {
                double[] w = screenToWorld(mouseX, mouseY);
                boolean aim = w != null && Math.hypot(w[0] - me.x, w[1] - me.y) > 24;
                double target = w == null ? me.angle : Math.atan2(w[1] - me.y, w[0] - me.x);
                ext = steer(me, aim, target, mouseThrust, false, mouseFire, mouseTeleport > 0);
            }
        } else if (controlMode == ControlMode.GAMEPAD) {
            setCursor(Cursor.getDefaultCursor());
            handlePadButtons(dt);
            if (flying) {
                PadButton aimStick = bindings.pad(Action.AIM);
                double ax = aimStick == PadButton.RIGHT_STICK ? pad.rightX() : aimStick == PadButton.LEFT_STICK ? pad.leftX() : 0;
                double ay = aimStick == PadButton.RIGHT_STICK ? pad.rightY() : aimStick == PadButton.LEFT_STICK ? pad.leftY() : 0;
                boolean aim = Math.hypot(ax, ay) > 0.35;
                PlayerInput fromButtons = steer(me, aim, Math.atan2(ay, ax), padHeld(Action.THRUST),
                        padHeld(Action.BRAKE), padHeld(Action.FIRE), padHeld(Action.TELEPORT));
                ext = new PlayerInput(fromButtons.rotateLeft() || padHeld(Action.ROTATE_LEFT),
                        fromButtons.rotateRight() || padHeld(Action.ROTATE_RIGHT), fromButtons.thrust(),
                        fromButtons.brake(), fromButtons.fire(), fromButtons.teleport());
            }
        }
        if (!flying) {
            mouseFire = false;
            mouseThrust = false;
        }
        input.setExternal(ext);
    }

    /** Tourne le vaisseau vers l'angle visé (le clavier garde la priorité s'il est utilisé). */
    private PlayerInput steer(ShipState me, boolean aim, double target, boolean thrust, boolean brake, boolean fire,
                              boolean teleport) {
        boolean left = false;
        boolean right = false;
        if (aim && !input.keyboardSteering()) {
            double delta = Math.atan2(Math.sin(target - me.angle), Math.cos(target - me.angle));
            double dead = session.isOnline() ? 0.16 : 0.07;
            left = delta < -dead;
            right = delta > dead;
        }
        return new PlayerInput(left, right, thrust, brake, fire, teleport);
    }

    private boolean padHeld(Action a) {
        PadButton b = bindings.pad(a);
        return b.mask != 0 && pad.held(b.mask);
    }

    /**
     * Boutons « une pression » de la manette, selon les réglages : objets, carte, pause, conquête, vue, menus.
     * Le stick gauche navigue aussi dans le menu pause et déplace la carte.
     */
    private void handlePadButtons(double dt) {
        for (PadButton b : PadButton.values()) {
            if (b.mask == 0 || b.stick || !pad.pressed(b.mask)) {
                continue;
            }
            List<Action> actions = new ArrayList<>();
            for (Action a : Action.values()) {
                if (!a.held && bindings.pad(a) == b) {
                    actions.add(a);
                }
            }
            onCommands(actions);
        }
        if (paused) {
            if ((pad.pressed(Gamepad.LS_UP) || pad.pressed(Gamepad.LS_DOWN))) {
                onCommand(Action.MENU_DOWN);
            }
        } else if (worldMap.isOpen()) {
            worldMap.pan(pad.leftX() * dt * 900, pad.leftY() * dt * 900);
            if (pad.rightY() != 0) {
                worldMap.zoomBy(Math.pow(1.6, -pad.rightY() * dt * 3));
            }
        }
    }

    private void setControlMode(ControlMode mode) {
        controlMode = mode;
        if (mode != ControlMode.KEYBOARD_MOUSE) {
            setCursor(Cursor.getDefaultCursor());
        }
        if (profile != null) {
            profile.setControlMode(mode);
        }
    }

    /** Point du plan de jeu sous un pixel de l'écran. */
    private double[] screenToWorld(double sx, double sy) {
        if (render3d && cam != null) {
            double[] out = new double[2];
            return cam.unproject(sx, sy, 0, out) ? out : null;
        }
        double scale = Math.min(getWidth() / GameConfig.VIEW_WIDTH, getHeight() / GameConfig.VIEW_HEIGHT);
        return new double[]{camX + (sx - getWidth() / 2.0) / scale, camY + (sy - getHeight() / 2.0) / scale};
    }

    private void requestExit() {
        if (listener != null) {
            listener.onExitRequested();
        }
    }

    // ------------------------------------------------------------------------------------------
    // Mise à jour (une fois par image, sur l'EDT)
    // ------------------------------------------------------------------------------------------

    private void onFrame(ActionEvent ignored) {
        long now = System.nanoTime();
        double dt = Math.min(0.05, (now - lastFrameNanos) / 1e9);
        lastFrameNanos = now;
        frameDt = dt;
        time += dt;

        GameSnapshot snapshot = session.snapshot();
        current = snapshot;
        updateControls(dt);
        updateAudioAndEffects(snapshot, dt);
        if (tracker != null) {
            tracker.observe(snapshot);
        }
        if (snapshot != null) {
            consumeEvents(snapshot);
            updateCamera(snapshot, dt);
            updateWaypoint(snapshot);
        } else {
            lastEventId = 0; // pas de partie : les identifiants d'événements d'une nouvelle partie repartiront de 1
        }
        updateParticles(dt);
        hotbar.update(dt);

        regionBannerTimer = Math.max(0, regionBannerTimer - dt);
        if (ranking != null) {
            rankingTimer -= dt;
            if (rankingTimer <= 0) {
                ranking = null;
            }
        }
        Iterator<Toast> it = toasts.iterator();
        while (it.hasNext()) {
            Toast t = it.next();
            t.life -= dt;
            if (t.life <= 0) {
                it.remove();
            }
        }

        framesInWindow++;
        if (now - fpsWindowStart >= 1_000_000_000L) {
            fps = framesInWindow;
            framesInWindow = 0;
            fpsWindowStart = now;
        }
        repaint();
    }

    /** La caméra suit le vaisseau local avec un léger amorti ; détecte l'entrée dans une nouvelle région. */
    private void updateCamera(GameSnapshot snap, double dt) {
        ShipState me = snap.findShip(session.localPlayerId());
        if (me == null) {
            return;
        }
        double tx = me.x + me.vx * 0.25;
        double ty = me.y + me.vy * 0.25;
        if (!cameraReady || Math.hypot(tx - camX, ty - camY) > 900) {
            camX = tx;
            camY = ty;
            cameraReady = true;
        } else {
            double k = 1 - Math.exp(-7 * dt);
            camX += (tx - camX) * k;
            camY += (ty - camY) * k;
        }
        Region r = regions.regionAt(me.x, me.y);
        if (shownRegion == null || r.key() != shownRegion.key()) {
            shownRegion = r;
            regionBannerTimer = 3.5;
        }
    }

    /** Le point de passage disparaît une fois atteint, ou quand sa cible est obtenue. */
    private void updateWaypoint(GameSnapshot snap) {
        ShipState me = snap.findShip(session.localPlayerId());
        if (waypoint == null || me == null) {
            return;
        }
        boolean reached = waypoint.poiId() == 0 && Math.hypot(waypoint.x() - me.x, waypoint.y() - me.y) < 150;
        if (reached || (waypoint.poiId() != 0 && isTargetDone(waypoint.poiId()))) {
            toast("Point de passage atteint");
            waypoint = null;
        }
    }

    /** Transforme les nouveaux événements du monde en effets de particules (chaque événement une seule fois). */
    private void consumeEvents(GameSnapshot snapshot) {
        long maxId = lastEventId;
        for (GameEvent e : snapshot.events()) {
            if (e.id() <= lastEventId) {
                continue;
            }
            maxId = Math.max(maxId, e.id());
            eventSound(e);
            switch (e.type()) {
                case ASTEROID_BURST -> spawnBurst(e.x(), e.y(), 14 + (int) (e.size() * 0.8),
                        70 + e.size() * 4, new Color(255, 170, 60), new Color(150, 140, 130), 3.2);
                case SHIP_DESTROYED -> spawnBurst(e.x(), e.y(), 80, 320,
                        new Color(255, 80, 50), new Color(255, 240, 150), 4.5);
                case TELEPORT -> spawnBurst(e.x(), e.y(), 26, 140,
                        new Color(90, 230, 255), new Color(200, 120, 255), 2.6);
                case SHIP_HIT -> spawnBurst(e.x(), e.y(), 8, 160,
                        new Color(255, 255, 200), new Color(255, 150, 60), 2.2);
                case CREATURE_KILLED -> {
                    Color cc = CreatureRenderer.classColor(ThreatClass.of(e.tag()));
                    spawnBurst(e.x(), e.y(), 30 + e.tag() * 15, 140 + e.size() * 3,
                            cc, new Color(200, 255, 220), 3.4);
                }
                case BOUNTY_KILLED -> {
                    spawnBurst(e.x(), e.y(), 120, 420, new Color(255, 210, 60), new Color(255, 120, 40), 5);
                    String name = bountyNames.getOrDefault(e.tag(), "La prime");
                    if (e.actor() != session.localPlayerId()) {
                        toast(name + " a été abattue par un autre pilote");
                    }
                }
                case RELIC_COLLECTED -> spawnBurst(e.x(), e.y(), 40, 200,
                        new Color(80, 230, 255), Color.WHITE, 3);
                case ITEM_USED -> {
                    ItemType item = ItemType.of(e.tag());
                    if (item != null) {
                        if (e.actor() == session.localPlayerId()) {
                            hotbar.onUsed(item);
                        }
                        if (item == ItemType.SHOCKWAVE) {
                            spawnRing(e.x(), e.y(), e.size(), new Color(item.color));
                        } else {
                            spawnBurst(e.x(), e.y(), 24, 160, new Color(item.color), Color.WHITE, 2.6);
                        }
                    }
                }
                case HEAL_PICKED -> spawnBurst(e.x(), e.y(), 26, 150, new Color(110, 255, 150), Color.WHITE, 3);
                case CAPTURE_STARTED -> {
                    spawnRing(e.x(), e.y(), 160, new Color(90, 220, 255));
                    if (e.actor() == session.localPlayerId()) {
                        toast("Conquête lancée : reste près de la balise et repousse les défenseurs !");
                    }
                }
                case CAPTURE_DONE -> {
                    if (e.actor() == session.localPlayerId()) {
                        shownRegion = null; // la bannière se réaffiche avec « Ton territoire »
                    }
                    spawnRing(e.x(), e.y(), 400, new Color(255, 215, 60));
                    spawnBurst(e.x(), e.y(), 90, 360, new Color(255, 215, 60), new Color(90, 220, 255), 4);
                }
                case CAPTURE_FAILED -> {
                    if (e.actor() == session.localPlayerId()) {
                        toast("Conquête échouée : tu t'es trop éloigné de la balise ou ton vaisseau a été détruit");
                    }
                }
                case REFUSED -> {
                    if (e.actor() == session.localPlayerId()) {
                        toast(refusalText(e.tag()));
                    }
                }
                default -> {
                }
            }
        }
        lastEventId = maxId;
    }

    // ------------------------------------------------------------------------------------------
    // Son et effets visuels
    // ------------------------------------------------------------------------------------------

    /** Flash lumineux bref (explosion, tir, téléportation). */
    private static final class Flash {
        final double x;
        final double y;
        final double radius;
        final Color color;
        final double duration;
        double life;

        Flash(double x, double y, double radius, Color color, double duration) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.color = color;
            this.duration = duration;
            this.life = duration;
        }
    }

    private void flash(double x, double y, double radius, Color color, double duration) {
        if (flashes.size() < 80) {
            flashes.add(new Flash(x, y, radius, color, duration));
        }
    }

    /** Position de l'auditeur (le vaisseau du joueur, sinon la caméra). */
    private double[] listener() {
        ShipState me = current == null ? null : current.findShip(session.localPlayerId());
        return me != null ? new double[]{me.x, me.y} : new double[]{camX, camY};
    }

    /** Secousse de l'écran, plus forte près du joueur. */
    private void shakeFrom(double x, double y, double strength) {
        double[] l = listener();
        double d = Math.hypot(x - l[0], y - l[1]);
        double k = Math.max(0, 1 - d / 900);
        trauma = Math.min(1, trauma + strength * k);
        if (k > 0.3 && strength >= 0.3) {
            pad.rumble(0.8 * k, 0.5 * k, 0.35);
        }
    }

    /** Son et flash associés à un événement du monde. */
    private void eventSound(GameEvent e) {
        double[] l = listener();
        int me = session.localPlayerId();
        switch (e.type()) {
            case ASTEROID_BURST -> {
                Sound.playAt(Sfx.EXPLOSION_SMALL, e.x(), e.y(), l[0], l[1], 0.45 + Math.min(0.4, e.size() / 120));
                flash(e.x(), e.y(), e.size() * 1.6 + 20, new Color(255, 170, 70), 0.22);
                shakeFrom(e.x(), e.y(), 0.12);
            }
            case SHIP_DESTROYED -> {
                Sound.playAt(Sfx.EXPLOSION_BIG, e.x(), e.y(), l[0], l[1], 1);
                flash(e.x(), e.y(), 190, new Color(255, 120, 60), 0.45);
                shakeFrom(e.x(), e.y(), 0.6);
            }
            case TELEPORT -> {
                Sound.playAt(Sfx.TELEPORT, e.x(), e.y(), l[0], l[1], e.actor() == me ? 0.8 : 0.5);
                flash(e.x(), e.y(), 80, new Color(110, 230, 255), 0.3);
            }
            case SHIP_HIT -> Sound.playAt(Sfx.HIT, e.x(), e.y(), l[0], l[1], 0.4);
            case CREATURE_KILLED -> {
                boolean big = e.tag() >= ThreatClass.B.ordinal();
                Sound.playAt(big ? Sfx.EXPLOSION_BIG : Sfx.EXPLOSION_SMALL, e.x(), e.y(), l[0], l[1], 0.8);
                flash(e.x(), e.y(), 60 + e.size() * 2, CreatureRenderer.classColor(ThreatClass.of(e.tag())), 0.35);
                shakeFrom(e.x(), e.y(), big ? 0.45 : 0.15);
            }
            case BOUNTY_KILLED -> {
                Sound.playAt(Sfx.EXPLOSION_BIG, e.x(), e.y(), l[0], l[1], 1);
                if (e.actor() == me) {
                    Sound.play(Sfx.REWARD, 0.9, 0);
                }
                flash(e.x(), e.y(), 260, new Color(255, 210, 60), 0.5);
                shakeFrom(e.x(), e.y(), 0.7);
            }
            case RELIC_COLLECTED -> {
                if (e.actor() == me) {
                    Sound.play(Sfx.REWARD, 0.9, 0);
                }
                flash(e.x(), e.y(), 120, new Color(80, 230, 255), 0.4);
            }
            case ITEM_USED -> {
                ItemType item = ItemType.of(e.tag());
                if (item == null) {
                    return;
                }
                Sfx sfx = switch (item) {
                    case REPAIR_KIT, NANO_REPAIR -> Sfx.REPAIR;
                    case SHIELD -> Sfx.SHIELD;
                    case OVERDRIVE, AFTERBURNER -> Sfx.BOOST;
                    case SHOCKWAVE -> Sfx.SHOCKWAVE;
                };
                Sound.playAt(sfx, e.x(), e.y(), l[0], l[1], e.actor() == me ? 0.9 : 0.5);
                if (item == ItemType.SHOCKWAVE) {
                    flash(e.x(), e.y(), e.size(), new Color(item.color), 0.4);
                    shakeFrom(e.x(), e.y(), 0.55);
                }
            }
            case HEAL_PICKED -> Sound.playAt(Sfx.HEAL, e.x(), e.y(), l[0], l[1], e.actor() == me ? 0.8 : 0.35);
            case CAPTURE_STARTED -> Sound.playAt(Sfx.CAPTURE_START, e.x(), e.y(), l[0], l[1], 0.8);
            case CAPTURE_DONE -> {
                Sound.play(Sfx.CAPTURE_DONE, e.actor() == me ? 1 : 0.4, 0);
                flash(e.x(), e.y(), 300, new Color(255, 215, 60), 0.6);
            }
            case CAPTURE_FAILED -> {
                if (e.actor() == me) {
                    Sound.play(Sfx.FAIL, 0.8, 0);
                }
            }
            case REFUSED -> {
                if (e.actor() == me) {
                    Sound.play(Sfx.FAIL, 0.5, 0);
                }
            }
            default -> {
            }
        }
    }

    /** Tirs (nouveaux projectiles), dégâts reçus, alarme, réacteur, intensité de la musique, secousses. */
    private void updateAudioAndEffects(GameSnapshot snap, double dt) {
        trauma = Math.max(0, trauma - dt * 1.5);
        double amp = trauma * trauma * 16;
        shakeX = amp * (Math.sin(time * 47) * 0.6 + Math.sin(time * 83) * 0.4);
        shakeY = amp * (Math.sin(time * 53 + 1) * 0.6 + Math.sin(time * 71 + 2) * 0.4);
        damageFlash = Math.max(0, damageFlash - dt * 2.2);
        Iterator<Flash> it = flashes.iterator();
        while (it.hasNext()) {
            Flash f = it.next();
            f.life -= dt;
            if (f.life <= 0) {
                it.remove();
            }
        }
        if (snap == null) {
            Sound.setThrust(0);
            return;
        }
        double[] l = listener();
        int meId = session.localPlayerId();

        // Nouveaux projectiles : bruit de tir et éclair de bouche
        Set<Integer> seen = new HashSet<>();
        for (ProjectileState p : snap.projectiles()) {
            seen.add(p.id);
            if (projectilesPrimed && !knownProjectiles.contains(p.id)) {
                Sfx sfx = p.ownerId < 0 ? Sfx.SHOT_CREATURE : p.hostile ? Sfx.SHOT_ENEMY : Sfx.SHOT_PLAYER;
                double vol = p.ownerId == meId ? 0.55 : 0.4;
                Sound.playAt(sfx, p.x, p.y, l[0], l[1], vol);
                Color c = p.ownerId < 0 ? new Color(200, 140, 255) : p.hostile ? new Color(255, 100, 70)
                        : new Color(255, 240, 150);
                flash(p.x, p.y, 22, c, 0.09);
            }
        }
        knownProjectiles = seen;
        projectilesPrimed = true;

        ShipState me = snap.findShip(meId);
        if (me != null && me.alive) {
            if (lastHp >= 0 && me.hp < lastHp) {
                double ratio = (lastHp - me.hp) / (double) Math.max(1, me.maxHp);
                Sound.play(Sfx.HURT, Math.min(1, 0.45 + ratio * 3), 0);
                trauma = Math.min(1, trauma + 0.2 + ratio * 2);
                damageFlash = 1;
                pad.rumble(0.5 + ratio * 2, 0.7, 0.25);
            }
            lastHp = me.hp;
            if (me.hp < me.maxHp * 0.25) {
                alarmTimer -= dt;
                if (alarmTimer <= 0) {
                    Sound.play(Sfx.ALARM, 0.3, 0);
                    alarmTimer = 1.8;
                }
            } else {
                alarmTimer = 0;
            }
            Sound.setThrust(me.thrusting && !paused ? 1 : 0);
        } else {
            lastHp = -1;
            Sound.setThrust(0);
        }

        // Intensité du combat : ennemis proches
        double danger = 0;
        for (CreatureState c : snap.creatures()) {
            if (Math.hypot(c.x - l[0], c.y - l[1]) < 1100) {
                danger += 0.2 + 0.1 * c.threat.ordinal();
            }
        }
        for (ShipState s : snap.ships()) {
            if (s.alive && s.id != meId && Math.hypot(s.x - l[0], s.y - l[1]) < 1100) {
                danger += s.bot ? 0.35 : 0.5;
            }
        }
        Sound.setIntensity(paused ? 0 : Math.min(1, danger));
    }

    /** Flashs lumineux des explosions et des tirs. */
    private void drawFlashes(Graphics2D g) {
        for (Flash f : flashes) {
            double k = f.life / f.duration;
            int alpha = (int) (220 * k);
            double r = f.radius * (1.25 - 0.25 * k);
            if (cam != null) {
                scene.glow(g, cam, f.x, f.y, 0, r, f.color, alpha);
            } else {
                g.setPaint(new RadialGradientPaint((float) f.x, (float) f.y, (float) r, new float[]{0f, 0.35f, 1f},
                        new Color[]{new Color(255, 255, 255, alpha),
                                new Color(f.color.getRed(), f.color.getGreen(), f.color.getBlue(), alpha * 3 / 4),
                                new Color(f.color.getRed(), f.color.getGreen(), f.color.getBlue(), 0)}));
                g.fill(new Ellipse2D.Double(f.x - r, f.y - r, r * 2, r * 2));
            }
        }
    }

    /** Bords de l'écran rouges : dégâts reçus (flash) et PV bas (pulsation). */
    private void drawDamageVignette(Graphics2D g, GameSnapshot snap) {
        ShipState me = snap.findShip(session.localPlayerId());
        double low = 0;
        if (me != null && me.alive && me.hp < me.maxHp * 0.25) {
            low = 0.35 + 0.25 * Math.sin(time * 6);
        }
        double k = Math.max(damageFlash * 0.8, low);
        if (k <= 0.01) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float r = (float) Math.hypot(w, h) / 2;
        g.setPaint(new RadialGradientPaint(w / 2, h / 2, r, new float[]{0.55f, 1f},
                new Color[]{new Color(255, 30, 30, 0), new Color(255, 30, 30, (int) (170 * Math.min(1, k)))}));
        g.fillRect(0, 0, getWidth(), getHeight());
    }

    /** Anneau de particules qui s'étend (onde de choc, balise). */
    private void spawnRing(double x, double y, double radius, Color color) {
        int n = 48;
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            double v = radius / 0.45;
            particles.add(new Particle(x, y, Math.cos(a) * v, Math.sin(a) * v, 0.5, color, 5));
        }
    }

    private static String refusalText(int code) {
        return switch (code) {
            case 1 -> "Conquête impossible : la Station Origine est une zone neutre";
            case 2 -> "Conquête impossible : les zones de raid n'appartiennent à personne";
            case 3 -> "Ce secteur fait déjà partie de ton territoire";
            case 4 -> "Conquête impossible : le secteur doit toucher ton territoire (haut, bas, gauche ou droite)";
            case 5 -> "Une conquête est déjà en cours dans ce secteur";
            default -> "Action refusée";
        };
    }

    private void spawnBurst(double x, double y, int count, double speed, Color a, Color b, double size) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double v = speed * (0.25 + random.nextDouble() * 0.75);
            double life = 0.4 + random.nextDouble() * 0.7;
            particles.add(new Particle(x, y, Math.cos(angle) * v, Math.sin(angle) * v, life,
                    random.nextBoolean() ? a : b, size * (0.5 + random.nextDouble())));
        }
    }

    private void updateParticles(double dt) {
        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.life -= dt;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vx *= 0.985;
            p.vy *= 0.985;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Rendu
    // ------------------------------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);

            GameSnapshot snap = current;
            camX += shakeX;
            camY += shakeY;
            double scale = Math.min(getWidth() / GameConfig.VIEW_WIDTH, getHeight() / GameConfig.VIEW_HEIGHT);
            double viewW = getWidth() / scale;
            double viewH = getHeight() / scale;

            Graphics2D world = (Graphics2D) g2.create();
            world.translate(getWidth() / 2.0, getHeight() / 2.0);
            world.scale(scale, scale);
            world.translate(-camX, -camY);
            background.draw(world, camX, camY, viewW, viewH, frameDt);
            cam = render3d ? new Camera3D(camX, camY, getWidth(), getHeight(), scale) : null;
            if (cam != null) {
                world.dispose();
                paintWorld3D(g2, snap);
            } else if (snap != null) {
                TerritoryRenderer.drawTerritories(world, snap, session.localPlayerId(), camX, camY, viewW, viewH, time);
                TerritoryRenderer.drawPickups(world, snap, time);
                drawRelics(world);
                drawAsteroids(world, snap);
                drawCreatures(world, snap);
                drawProjectiles(world, snap);
                drawShips(world, snap);
            }
            if (cam == null) {
                drawParticles(world);
                drawFlashes(world);
                drawWaypointBeacon(world);
                world.dispose();
            }
            camX -= shakeX;
            camY -= shakeY;

            if (snap != null) {
                drawDamageVignette(g2, snap);
                drawOffscreenMarkers(g2, snap, scale);
                drawWaypointArrow(g2, snap, scale);
                drawHud(g2, snap);
                if (worldMap.isOpen()) {
                    worldMap.draw(g2, getWidth(), getHeight(), snap, snap.findShip(session.localPlayerId()),
                            waypoint, this::isTargetDone, time);
                }
            } else if (ranking == null) {
                drawWaitingRoom(g2);
            }
            drawToasts(g2);
            if (ranking != null) {
                drawRanking(g2);
            }
            if (paused) {
                drawPause(g2);
            }
        } finally {
            g2.dispose();
        }
        Toolkit.getDefaultToolkit().sync(); // fluidité sous Linux
    }

    private void drawAsteroids(Graphics2D g, GameSnapshot snap) {
        for (AsteroidState a : snap.asteroids()) {
            if (!onScreen(a.x, a.y, a.radius)) {
                continue;
            }
            Graphics2D ag = (Graphics2D) g.create();
            ag.translate(a.x, a.y);
            ag.rotate(a.angle);
            Path2D.Double shape = asteroidShape(a);
            ag.setPaint(new GradientPaint((float) -a.radius, (float) -a.radius, new Color(128, 116, 104),
                    (float) a.radius, (float) a.radius, new Color(52, 46, 42)));
            ag.fill(shape);
            Random r = new Random(a.shapeSeed * 31);
            ag.setColor(new Color(40, 35, 32, 150));
            for (int i = 0; i < 3; i++) {
                double cr = a.radius * (0.12 + r.nextDouble() * 0.14);
                double cx = (r.nextDouble() - 0.5) * a.radius;
                double cy = (r.nextDouble() - 0.5) * a.radius;
                ag.fill(new Ellipse2D.Double(cx - cr, cy - cr, cr * 2, cr * 2));
            }
            ag.setColor(new Color(190, 176, 156));
            ag.setStroke(new BasicStroke(1.6f));
            ag.draw(shape);
            ag.dispose();
        }
    }

    /** Silhouette irrégulière déterministe (même graine => même forme chez tous les clients). */
    private static Path2D.Double asteroidShape(AsteroidState a) {
        Random r = new Random(a.shapeSeed);
        int vertices = 11;
        Path2D.Double path = new Path2D.Double();
        for (int i = 0; i < vertices; i++) {
            double ang = Math.PI * 2 * i / vertices;
            double rad = a.radius * (0.72 + 0.38 * r.nextDouble());
            double px = Math.cos(ang) * rad;
            double py = Math.sin(ang) * rad;
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.closePath();
        return path;
    }

    /** Créatures, avec leur classe, leur nom (primes) et leur jauge de vie. */
    private void drawCreatures(Graphics2D g, GameSnapshot snap) {
        for (CreatureState c : snap.creatures()) {
            if (!onScreen(c.x, c.y, c.radius * 3)) {
                continue;
            }
            CreatureRenderer.draw(g, c, time);
            drawCreatureLabel(g, c, c.x, c.y - c.radius * 1.6 - 14, 1);
        }
    }

    /** Classe, nom et jauge de vie d'une créature ; (cx, by) = centre du haut de la jauge. */
    private void drawCreatureLabel(Graphics2D g, CreatureState c, double cx, double by, double barScale) {
        {
            boolean showLabel = c.bountyId != 0 || c.threat.ordinal() >= ThreatClass.C.ordinal() || c.hp < c.maxHp;
            if (!showLabel || c.species == com.spacegame.model.CreatureSpecies.LUCIOLES && c.hp >= c.maxHp) {
                return;
            }
            double barW = Math.max(36, c.radius * 2.2 * barScale);
            double bx = cx - barW / 2;
            g.setColor(new Color(0, 0, 0, 150));
            g.fill(new Rectangle2D.Double(bx - 1, by - 1, barW + 2, 6));
            g.setColor(CreatureRenderer.classColor(c.threat));
            g.fill(new Rectangle2D.Double(bx, by, barW * Math.max(0, Math.min(1, c.hp / (double) c.maxHp)), 4));
            String name = c.bountyId != 0 ? bountyName(c) : c.species.label;
            String label = "[" + c.threat.letter + "] " + name;
            g.setFont(LABEL_FONT);
            FontMetrics fm = g.getFontMetrics();
            g.setColor(c.bountyId != 0 ? new Color(255, 215, 70) : CreatureRenderer.classColor(c.threat));
            g.drawString(label, (float) (cx - fm.stringWidth(label) / 2.0), (float) (by - 4));
        }
    }

    private String bountyName(CreatureState c) {
        return bountyNames.computeIfAbsent(c.bountyId, id -> {
            PointOfInterest poi = regions.findPoi(id, c.x, c.y, RegionMap.currentDay());
            return poi != null ? poi.name() : c.species.label;
        });
    }

    /** Reliques du jour encore à récupérer, autour de la caméra (positions identiques pour tous les joueurs). */
    private void drawRelics(Graphics2D g) {
        for (PointOfInterest poi : regions.pointsOfInterestAround(camX, camY, 1, RegionMap.currentDay())) {
            if (poi.type() != PointOfInterest.Type.RELIC || isTargetDone(poi.id()) || !onScreen(poi.x(), poi.y(), 60)) {
                continue;
            }
            drawRelic(g, poi, true);
        }
    }

    private void drawRelic(Graphics2D g, PointOfInterest poi, boolean withLabel) {
        {
            double pulse = 0.5 + 0.5 * Math.sin(time * 3);
            double r = 34 + 8 * pulse;
            g.setPaint(new java.awt.RadialGradientPaint((float) poi.x(), (float) poi.y(), (float) r,
                    new float[]{0f, 1f}, new Color[]{new Color(80, 230, 255, 150), new Color(80, 230, 255, 0)}));
            g.fill(new Ellipse2D.Double(poi.x() - r, poi.y() - r, r * 2, r * 2));
            Graphics2D rg = (Graphics2D) g.create();
            rg.translate(poi.x(), poi.y());
            rg.rotate(time * 0.8);
            Radar.drawRelicIcon(rg, 0, 0, 14);
            rg.dispose();
            if (!withLabel) {
                return;
            }
            g.setFont(LABEL_FONT);
            FontMetrics fm = g.getFontMetrics();
            String label = poi.name() + " · " + poi.reward() + " jetons";
            g.setColor(new Color(160, 240, 255));
            g.drawString(label, (float) (poi.x() - fm.stringWidth(label) / 2.0), (float) (poi.y() - 26));
        }
    }

    /** Colonne lumineuse sur le point de passage quand il est à l'écran. */
    private void drawWaypointBeacon(Graphics2D g) {
        if (waypoint == null || !onScreen(waypoint.x(), waypoint.y(), 40)) {
            return;
        }
        double pulse = 0.5 + 0.5 * Math.sin(time * 4);
        g.setColor(new Color(255, 215, 60, (int) (60 + 60 * pulse)));
        g.setStroke(new BasicStroke(2f));
        double r = 26 + 10 * pulse;
        g.draw(new Ellipse2D.Double(waypoint.x() - r, waypoint.y() - r, r * 2, r * 2));
        Radar.drawWaypointIcon(g, waypoint.x(), waypoint.y() - 18, 10);
    }

    /** Flèche jaune au bord de l'écran vers le point de passage, avec la distance. */
    private void drawWaypointArrow(Graphics2D g, GameSnapshot snap, double scale) {
        ShipState me = snap.findShip(session.localPlayerId());
        if (waypoint == null || me == null) {
            return;
        }
        double cx = getWidth() / 2.0;
        double cy = getHeight() / 2.0;
        double[] sp = toScreen(waypoint.x(), waypoint.y(), scale);
        double sx = sp[0];
        double sy = sp[1];
        String text = waypoint.label() + "  " + Math.round(Math.hypot(waypoint.x() - me.x, waypoint.y() - me.y) / 100) / 10.0 + " k";
        g.setFont(LABEL_FONT);
        FontMetrics fm = g.getFontMetrics();
        if (sx >= 0 && sx <= getWidth() && sy >= 0 && sy <= getHeight()) {
            g.setColor(new Color(255, 225, 120));
            g.drawString(text, (float) (sx - fm.stringWidth(text) / 2.0), (float) (sy + 30));
            return;
        }
        double ang = Math.atan2(sy - cy, sx - cx);
        double margin = 46;
        double kx = (getWidth() / 2.0 - margin) / Math.max(1e-6, Math.abs(Math.cos(ang)));
        double ky = (getHeight() / 2.0 - margin) / Math.max(1e-6, Math.abs(Math.sin(ang)));
        double k = Math.min(kx, ky);
        double ax = cx + Math.cos(ang) * k;
        double ay = cy + Math.sin(ang) * k;
        Graphics2D ag = (Graphics2D) g.create();
        ag.translate(ax, ay);
        ag.rotate(ang);
        Path2D.Double arrow = new Path2D.Double();
        arrow.moveTo(16, 0);
        arrow.lineTo(-10, -11);
        arrow.lineTo(-5, 0);
        arrow.lineTo(-10, 11);
        arrow.closePath();
        ag.setColor(new Color(255, 215, 60, 230));
        ag.fill(arrow);
        ag.setColor(new Color(60, 40, 0));
        ag.draw(arrow);
        ag.dispose();
        double tx = Math.max(6, Math.min(getWidth() - fm.stringWidth(text) - 6,
                ax - fm.stringWidth(text) / 2.0 - Math.cos(ang) * 36));
        double ty = Math.max(14, Math.min(getHeight() - 6, ay - Math.sin(ang) * 28 + 4));
        g.setColor(new Color(255, 225, 120));
        g.drawString(text, (float) tx, (float) ty);
    }

    private void drawProjectiles(Graphics2D g, GameSnapshot snap) {
        Map<Integer, CreatureState> shooters = new HashMap<>();
        for (CreatureState c : snap.creatures()) {
            shooters.put(c.id, c);
        }
        for (ProjectileState p : snap.projectiles()) {
            if (!onScreen(p.x, p.y, 20)) {
                continue;
            }
            if (cam != null) {
                Graphics2D dg = cam.decal(g, p.x, p.y, 0);
                drawProjectile(dg, p, shooters);
                dg.dispose();
            } else {
                drawProjectile(g, p, shooters);
            }
        }
    }

    private void drawProjectile(Graphics2D g, ProjectileState p, Map<Integer, CreatureState> shooters) {
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        {
            boolean mine = p.ownerId == session.localPlayerId();
            boolean creature = p.ownerId < 0;
            CreatureState shooter = creature ? shooters.get(-p.ownerId) : null;
            Color creatureColor = shooter != null ? new Color(shooter.species.glowColor) : new Color(220, 140, 255);
            if (creature) {
                g.setColor(new Color(creatureColor.getRed(), creatureColor.getGreen(), creatureColor.getBlue(), 90));
                g.fill(new Ellipse2D.Double(p.x - p.radius * 2, p.y - p.radius * 2, p.radius * 4, p.radius * 4));
            }
            Color core = creature ? creatureColor : p.hostile ? new Color(255, 90, 70)
                    : mine ? new Color(255, 245, 160) : new Color(160, 255, 170);
            double len = Math.max(1e-6, Math.hypot(p.vx, p.vy));
            double tail = 14;
            g.setColor(new Color(core.getRed(), core.getGreen(), core.getBlue(), 90));
            g.draw(new Line2D.Double(p.x, p.y, p.x - p.vx / len * tail, p.y - p.vy / len * tail));
            g.setColor(core);
            g.fill(new Ellipse2D.Double(p.x - p.radius, p.y - p.radius, p.radius * 2, p.radius * 2));
        }
    }

    private void drawShips(Graphics2D g, GameSnapshot snap) {
        for (ShipState s : snap.ships()) {
            if (!s.alive || !onScreen(s.x, s.y, 60)) {
                continue;
            }
            boolean local = s.id == session.localPlayerId();
            boolean blink = s.shieldTimer <= 0 && s.invulnerableTimer > 0 && ((int) (s.invulnerableTimer * 12)) % 2 == 0;
            float alpha = blink ? 0.35f : 1f;
            if (s.afterburnerTimer > 0 || s.overdriveTimer > 0) {
                TerritoryRenderer.drawShipEffects(g, s, time);
            }
            ShipRenderer.draw(g, s.modelId, s.x, s.y, s.angle, s.thrusting, alpha, time + s.id);
            if (s.shieldTimer > 0 || s.nanoTimer > 0) {
                TerritoryRenderer.drawShipEffects(g, s, time);
            }
            drawShipLabel(g, s, local, s.x, s.y - s.model().radius() - 32);
        }
    }

    /** Nom, niveau et jauge de vie au-dessus du vaisseau. */
    private void drawShipLabel(Graphics2D g, ShipState s, boolean local, double cx, double by) {
        double barW = 44;
        double barH = 5;
        double bx = cx - barW / 2;
        g.setColor(new Color(0, 0, 0, 150));
        g.fill(new Rectangle2D.Double(bx - 1, by - 1, barW + 2, barH + 2));
        g.setColor(hpColor(s));
        g.fill(new Rectangle2D.Double(bx, by, barW * hpRatio(s), barH));

        g.setFont(LABEL_FONT);
        g.setColor(s.bot ? new Color(255, 120, 100) : local ? CYAN : TEXT);
        String label = s.bot ? "Pirate  Nv." + s.level : s.name + "  Nv." + s.level;
        FontMetrics fm = g.getFontMetrics();
        g.drawString(label, (float) (cx - fm.stringWidth(label) / 2.0), (float) (by - 4));
    }

    private void drawParticles(Graphics2D g) {
        for (Particle p : particles) {
            float alpha = (float) Math.max(0, Math.min(1, p.life / 0.6));
            Color c = p.color;
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (alpha * 255)));
            g.fill(new Ellipse2D.Double(p.x - p.size / 2, p.y - p.size / 2, p.size, p.size));
        }
    }

    /** Flèches au bord de l'écran vers les autres joueurs hors champ (avec leur distance). */
    private void drawOffscreenMarkers(Graphics2D g, GameSnapshot snap, double scale) {
        ShipState me = snap.findShip(session.localPlayerId());
        if (me == null) {
            return;
        }
        double cx = getWidth() / 2.0;
        double cy = getHeight() / 2.0;
        g.setFont(LABEL_FONT);
        for (ShipState s : snap.ships()) {
            if (s.id == me.id || !s.alive || s.bot) {
                continue;
            }
            double[] sp = toScreen(s.x, s.y, scale);
            double sx = sp[0];
            double sy = sp[1];
            if (sx >= 0 && sx <= getWidth() && sy >= 0 && sy <= getHeight()) {
                continue;
            }
            double ang = Math.atan2(sy - cy, sx - cx);
            double margin = 34;
            double kx = (getWidth() / 2.0 - margin) / Math.max(1e-6, Math.abs(Math.cos(ang)));
            double ky = (getHeight() / 2.0 - margin) / Math.max(1e-6, Math.abs(Math.sin(ang)));
            double k = Math.min(kx, ky);
            double ax = cx + Math.cos(ang) * k;
            double ay = cy + Math.sin(ang) * k;
            Graphics2D ag = (Graphics2D) g.create();
            ag.translate(ax, ay);
            ag.rotate(ang);
            Path2D.Double arrow = new Path2D.Double();
            arrow.moveTo(12, 0);
            arrow.lineTo(-8, -8);
            arrow.lineTo(-4, 0);
            arrow.lineTo(-8, 8);
            arrow.closePath();
            ag.setColor(new Color(160, 255, 170, 210));
            ag.fill(arrow);
            ag.dispose();
            String text = s.name + "  " + Math.round(Math.hypot(s.x - me.x, s.y - me.y) / 100) / 10.0 + " k";
            FontMetrics fm = g.getFontMetrics();
            double tx = Math.max(6, Math.min(getWidth() - fm.stringWidth(text) - 6, ax - fm.stringWidth(text) / 2.0
                    - Math.cos(ang) * 30));
            double ty = Math.max(14, Math.min(getHeight() - 6, ay - Math.sin(ang) * 24 + 4));
            g.setColor(new Color(200, 255, 205));
            g.drawString(text, (float) tx, (float) ty);
        }
    }

    // ------------------------------------------------------------------------------------------
    // HUD
    // ------------------------------------------------------------------------------------------

    private void drawHud(Graphics2D g, GameSnapshot snap) {
        ShipState me = snap.findShip(session.localPlayerId());
        if (me != null) {
            drawPlayerPanel(g, me);
            drawRegionPanel(g, me);
            if (showMinimap) {
                int radius = 92;
                radar.draw(g, getWidth() - radius - 26, getHeight() - radius - 52, radius, snap, me, waypoint,
                        this::isTargetDone, time);
            }
            if (!me.alive) {
                drawCentered(g, String.format("VAISSEAU DÉTRUIT — réapparition dans %.1f s", Math.max(0, me.respawnTimer)),
                        BIG_FONT, new Color(255, 90, 80), getHeight() / 2 - 20);
            }
        }
        drawRegionBanner(g);
        if (me != null) {
            int hx = (getWidth() - Hotbar.width()) / 2;
            hotbar.draw(g, hx, getHeight() - 92, profile, me);
            drawCaptureBar(g, snap);
        }

        // Statut en haut à droite
        g.setFont(SMALL_FONT);
        FontMetrics fm = g.getFontMetrics();
        String status = session.statusLine() + ((profile == null || profile.showFps()) ? "   |   " + fps + " FPS" : "");
        g.setColor(MUTED);
        g.drawString(status, getWidth() - fm.stringWidth(status) - 14, 20);

        if (session.isOnline()) {
            drawLeaderboard(g, snap);
        }

        // Aide des touches en bas
        String help = helpLine();
        g.setFont(SMALL_FONT);
        fm = g.getFontMetrics();
        g.setColor(new Color(150, 160, 190, 200));
        g.drawString(help, (getWidth() - fm.stringWidth(help)) / 2, getHeight() - 10);
    }

    /** Aide des commandes en bas de l'écran, avec les vraies touches (clavier) ou les vrais boutons (manette). */
    private String helpLine() {
        if (controlMode == ControlMode.GAMEPAD) {
            String aim = bindings.pad(Action.AIM) == PadButton.NONE ? "" : bindings.describePad(Action.AIM) + " : diriger   ";
            return "Manette :  " + aim + padPart(Action.THRUST, "avancer") + padPart(Action.BRAKE, "freiner")
                    + padPart(Action.FIRE, "tir") + padPart(Action.TELEPORT, "téléport.") + padPart(Action.CONQUER, "conquérir")
                    + padPart(Action.MAP, "carte") + padPart(Action.VIEW_3D, "vue 3D") + padPart(Action.PAUSE, "pause")
                    + (session.canControlMatch() ? padPart(Action.END_MATCH, "fin de partie") : "");
        }
        String common = keyPart(Action.CONQUER, "conquérir") + keyPart(Action.MAP, "carte")
                + keyPart(Action.RADAR, "radar") + keyPart(Action.VIEW_3D, "vue 2D/3D") + keyPart(Action.PAUSE, "pause")
                + (session.canControlMatch() ? keyPart(Action.END_MATCH, "fin de partie") : "");
        if (controlMode == ControlMode.KEYBOARD_MOUSE) {
            return "Souris : viser   clic gauche : tir   clic droit : avancer   molette : téléport.   |   "
                    + keyPart(Action.THRUST, "avancer") + common;
        }
        return bindings.describe(Action.ROTATE_LEFT) + " " + bindings.describe(Action.ROTATE_RIGHT) + " : tourner   "
                + keyPart(Action.THRUST, "avancer") + keyPart(Action.BRAKE, "freiner") + keyPart(Action.FIRE, "tir")
                + keyPart(Action.TELEPORT, "téléport.") + common;
    }

    private String keyPart(Action a, String what) {
        String k = bindings.describe(a);
        return "—".equals(k) ? "" : k + " : " + what + "   ";
    }

    private String padPart(Action a, String what) {
        PadButton b = bindings.pad(a);
        return b == PadButton.NONE ? "" : b.label + " : " + what + "   ";
    }

    /** Jauge de conquête en haut de l'écran (conquête du joueur local). */
    private void drawCaptureBar(Graphics2D g, GameSnapshot snap) {
        for (TerritoryState t : snap.territories()) {
            if (t.capturerId != session.localPlayerId()) {
                continue;
            }
            ShipState me = snap.findShip(session.localPlayerId());
            boolean near = me != null && Math.hypot(me.x - t.beaconX, me.y - t.beaconY) <= 700;
            int w = 420;
            int x = (getWidth() - w) / 2;
            int y = 40;
            panel(g, x, y, w, 54);
            g.setFont(LABEL_FONT);
            g.setColor(new Color(255, 215, 60));
            drawCentered(g, TerritoryRenderer.captureLabel(t), LABEL_FONT, new Color(255, 215, 60), y + 18);
            g.setColor(new Color(255, 255, 255, 30));
            g.fill(new RoundRectangle2D.Double(x + 14, y + 26, w - 28, 10, 8, 8));
            g.setColor(near ? new Color(90, 220, 255) : new Color(255, 120, 80));
            g.fill(new RoundRectangle2D.Double(x + 14, y + 26, (w - 28) * Math.min(1, t.captureProgress), 10, 8, 8));
            drawCentered(g, near ? "Tiens la position près de la balise" : "Reviens près de la balise !",
                    SMALL_FONT, near ? MUTED : new Color(255, 140, 100), y + 50);
        }
    }

    private void drawPlayerPanel(Graphics2D g, ShipState me) {
        int x = 14;
        int y = 14;
        int w = 300;
        int h = 118;
        panel(g, x, y, w, h);
        g.setFont(HUD_FONT);
        g.setColor(CYAN);
        g.drawString(me.name, x + 12, y + 22);
        g.setFont(SMALL_FONT);
        g.setColor(MUTED);
        String ship = ShipCatalog.get(me.modelId).name() + " · Niveau " + me.level;
        g.drawString(ship, x + w - 12 - g.getFontMetrics().stringWidth(ship), y + 22);

        // Jauge de PV
        double barW = w - 24;
        int by = y + 32;
        g.setColor(new Color(255, 255, 255, 35));
        g.fill(new RoundRectangle2D.Double(x + 12, by, barW, 14, 6, 6));
        g.setColor(hpColor(me));
        g.fill(new RoundRectangle2D.Double(x + 12, by, barW * hpRatio(me), 14, 6, 6));
        g.setFont(LABEL_FONT);
        g.setColor(Color.WHITE);
        g.drawString("PV " + me.hp + " / " + me.maxHp, x + 18, by + 11);

        g.setFont(HUD_FONT);
        g.setColor(TEXT);
        g.drawString("Score " + me.score, x + 12, y + 70);
        g.setFont(SMALL_FONT);
        g.setColor(MUTED);
        String counters = "Rochers " + me.rocks + "   Pirates " + me.pirates
                + (session.isOnline() ? "   Joueurs " + me.kills : "");
        g.drawString(counters, x + 120, y + 70);

        int speed = (int) Math.round(Math.hypot(me.vx, me.vy));
        g.drawString("Vitesse " + speed + " km/s", x + 12, y + 92);
        if (me.teleportCooldown > 0) {
            g.setColor(new Color(255, 190, 90));
            g.drawString(String.format("Téléportation %.1f s", me.teleportCooldown), x + 150, y + 92);
        } else {
            g.setColor(new Color(110, 240, 140));
            g.drawString("Téléportation prête", x + 150, y + 92);
        }
        g.setColor(MUTED);
        g.drawString("Morts " + me.deaths, x + 12, y + 110);
    }

    private void drawRegionPanel(Graphics2D g, ShipState me) {
        Region r = regions.regionAt(me.x, me.y);
        int w = 300;
        int h = 86;
        int x = 14;
        int y = getHeight() - h - 30;
        panel(g, x, y, w, h);
        g.setFont(SMALL_FONT);
        g.setColor(MUTED);
        g.drawString(r.galaxyName(), x + 12, y + 20);
        g.setFont(HUD_FONT);
        g.setColor(TEXT);
        g.drawString(r.name(), x + 12, y + 40);
        Color dc = SpaceBackground.difficultyColor(r.difficulty());
        for (int i = 0; i < 10; i++) {
            g.setColor(i < r.difficulty() ? dc : new Color(255, 255, 255, 30));
            g.fill(new RoundRectangle2D.Double(x + 12 + i * 15, y + 50, 12, 8, 3, 3));
        }
        g.setFont(LABEL_FONT);
        g.setColor(dc);
        String extra = r.isRaid() ? " · RAID x2" : r.kind() == Region.Kind.NEST ? " · nid" : r.pirates() > 0 ? " · pirates" : "";
        if (r.isRaid()) {
            g.setColor(new Color(210, 110, 255));
        }
        g.drawString(r.difficultyLabel() + extra, x + 170, y + 58);
        g.setFont(SMALL_FONT);
        g.setColor(MUTED);
        double dist = Math.hypot(me.x, me.y) / 1000.0;
        g.drawString(String.format("Position (%.1f k ; %.1f k)   ·   %.1f k du départ", me.x / 1000, me.y / 1000, dist),
                x + 12, y + 76);
    }

    private void drawRegionBanner(Graphics2D g) {
        if (regionBannerTimer <= 0 || shownRegion == null) {
            return;
        }
        float a = (float) Math.min(1, Math.min(regionBannerTimer, 3.5 - regionBannerTimer + 0.2) * 2);
        Graphics2D bg = (Graphics2D) g.create();
        bg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0, Math.min(1, a))));
        drawCentered(bg, "— " + shownRegion.galaxyName().toUpperCase() + " —", SMALL_FONT, MUTED, 78);
        drawCentered(bg, shownRegion.name(), TITLE_FONT, TEXT, 104);
        drawCentered(bg, "Difficulté " + shownRegion.difficulty() + "/10 · " + shownRegion.difficultyLabel(),
                HUD_FONT, SpaceBackground.difficultyColor(shownRegion.difficulty()), 126);
        TerritoryState owned = current == null ? null
                : current.territoryAt(shownRegion.sectorX(), shownRegion.sectorY());
        if (owned != null && owned.ownerId != 0) {
            boolean mine = owned.ownerId == session.localPlayerId();
            ShipState owner = current.findShip(owned.ownerId);
            drawCentered(bg, (mine ? "TON TERRITOIRE · niveau " + owned.level + " · " + TerritoryRules.perks(owned.level)
                    : "Territoire de " + (owner != null ? owner.name : "un autre pilote") + " · niveau " + owned.level),
                    HUD_FONT, TerritoryRenderer.ownerColor(owned.ownerId, session.localPlayerId()), 148);
        } else if (shownRegion.isRaid()) {
            drawCentered(bg, "ZONE DE RAID — " + WorldMap.zoneDetails(shownRegion), HUD_FONT,
                    new Color(210, 110, 255), 148);
        } else if (shownRegion.kind() == Region.Kind.NEST) {
            drawCentered(bg, "Attention : nid de créatures", HUD_FONT, new Color(255, 170, 80), 148);
        }
        bg.dispose();
    }

    private void drawLeaderboard(Graphics2D g, GameSnapshot snap) {
        List<ShipState> players = new ArrayList<>();
        for (ShipState s : snap.ships()) {
            if (!s.bot) {
                players.add(s);
            }
        }
        players.sort(Comparator.comparingInt((ShipState s) -> s.score).reversed());
        int w = 300;
        int rowH = 20;
        int x = getWidth() - w - 14;
        int y = 32;
        int h = 34 + players.size() * rowH;
        panel(g, x, y, w, h);
        g.setFont(LABEL_FONT);
        g.setColor(MUTED);
        g.drawString("CLASSEMENT", x + 12, y + 18);
        g.drawString("PV", x + 170, y + 18);
        g.drawString("SCORE", x + 238, y + 18);
        int rank = 1;
        int ry = y + 22;
        for (ShipState s : players) {
            boolean me = s.id == session.localPlayerId();
            if (me) {
                g.setColor(new Color(90, 220, 255, 45));
                g.fill(new Rectangle2D.Double(x + 4, ry + 2, w - 8, rowH));
            }
            g.setFont(SMALL_FONT);
            g.setColor(me ? CYAN : TEXT);
            g.drawString(rank++ + ". " + s.name, x + 12, ry + 16);
            g.setColor(MUTED);
            g.drawString(ShipCatalog.get(s.modelId).name(), x + 110, ry + 16);
            g.setColor(s.alive ? hpColor(s) : new Color(255, 90, 80));
            g.drawString(s.alive ? s.hp + "/" + s.maxHp : "détruit", x + 170, ry + 16);
            g.setColor(TEXT);
            g.drawString(Integer.toString(s.score), x + 238, ry + 16);
            ry += rowH;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Écrans superposés
    // ------------------------------------------------------------------------------------------

    private void drawWaitingRoom(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(0, 0, getWidth(), getHeight());
        if (!session.isOnline()) {
            drawCentered(g, "Préparation du vaisseau…", TITLE_FONT, TEXT, getHeight() / 2);
            return;
        }
        List<String> players = session.lobbyPlayers();
        int w = 440;
        int h = 150 + players.size() * 26;
        int x = (getWidth() - w) / 2;
        int y = (getHeight() - h) / 2;
        panel(g, x, y, w, h);
        drawCentered(g, "SALLE D'ATTENTE", TITLE_FONT, CYAN, y + 38);
        g.setFont(SMALL_FONT);
        g.setColor(MUTED);
        drawCentered(g, session.statusLine(), SMALL_FONT, MUTED, y + 60);
        int ry = y + 92;
        for (String name : players) {
            drawCentered(g, "●  " + name, HUD_FONT, TEXT, ry);
            ry += 26;
        }
        String hint = session.canControlMatch()
                ? "Appuie sur ENTRÉE pour lancer la partie"
                : "En attente du lancement par l'hôte…";
        float pulse = (float) (0.6 + 0.4 * Math.sin(time * 4));
        drawCentered(g, hint, HUD_FONT, new Color(110, 240, 140, (int) (255 * pulse)), y + h - 26);
        drawCentered(g, "Échap : menu pause", SMALL_FONT, MUTED, y + h - 8);
    }

    private void drawPause(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(0, 0, getWidth(), getHeight());
        int w = 360;
        int h = 220;
        int x = (getWidth() - w) / 2;
        int y = (getHeight() - h) / 2;
        panel(g, x, y, w, h);
        drawCentered(g, "PAUSE", BIG_FONT, TEXT, y + 50);
        if (session.isOnline()) {
            drawCentered(g, "La partie continue pour les autres joueurs", SMALL_FONT, MUTED, y + 74);
        }
        resumeButton.setBounds(x + 40, y + 96, w - 80, 40);
        quitButton.setBounds(x + 40, y + 148, w - 80, 40);
        button(g, resumeButton, "Reprendre", pauseSelection == 0);
        button(g, quitButton, session.isOnline() ? "Quitter la partie" : "Menu principal", pauseSelection == 1);
        String hint = controlMode == ControlMode.GAMEPAD
                ? bindings.describePad(Action.MENU_UP) + " " + bindings.describePad(Action.MENU_DOWN) + " : choisir   "
                + bindings.describePad(Action.CONFIRM) + " : valider   " + bindings.describePad(Action.CANCEL) + " : reprendre"
                : bindings.describe(Action.MENU_UP) + " " + bindings.describe(Action.MENU_DOWN) + " : choisir   "
                + bindings.describe(Action.CONFIRM) + " : valider   " + bindings.describe(Action.CANCEL) + " : reprendre";
        drawCentered(g, hint, SMALL_FONT, MUTED, y + h - 10);
    }

    private void drawRanking(Graphics2D g) {
        int w = 420;
        int h = 130 + ranking.size() * 28;
        int x = (getWidth() - w) / 2;
        int y = (getHeight() - h) / 2;
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(0, 0, getWidth(), getHeight());
        panel(g, x, y, w, h);
        drawCentered(g, "FIN DE PARTIE", TITLE_FONT, new Color(255, 210, 90), y + 40);
        int ry = y + 78;
        int rank = 1;
        for (TcpLobbyClient.Score s : ranking) {
            boolean me = s.playerId() == session.localPlayerId();
            String line = rank + ".  " + s.name() + "   —   " + s.score() + " pts   ·   " + s.kills() + " victoire(s)";
            drawCentered(g, line, HUD_FONT, rank == 1 ? new Color(255, 210, 90) : me ? CYAN : TEXT, ry);
            ry += 28;
            rank++;
        }
        drawCentered(g, "Retour en salle d'attente · Échap pour fermer", SMALL_FONT, MUTED, y + h - 16);
    }

    private void drawToasts(Graphics2D g) {
        int y = 150;
        for (Toast t : toasts) {
            float a = (float) Math.min(1, t.life * 2);
            g.setFont(HUD_FONT);
            FontMetrics fm = g.getFontMetrics();
            int w = fm.stringWidth(t.text) + 40;
            int x = (getWidth() - w) / 2;
            Graphics2D tg = (Graphics2D) g.create();
            tg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0, Math.min(1, a))));
            tg.setColor(new Color(20, 60, 30, 220));
            tg.fill(new RoundRectangle2D.Double(x, y, w, 32, 14, 14));
            tg.setColor(new Color(110, 240, 140));
            tg.draw(new RoundRectangle2D.Double(x, y, w, 32, 14, 14));
            tg.setColor(Color.WHITE);
            tg.drawString(t.text, x + 20, y + 21);
            tg.dispose();
            y += 40;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Utilitaires de dessin
    // ------------------------------------------------------------------------------------------

    /**
     * Position à l'écran d'un point du plan de jeu. En 3D, un point derrière la caméra est renvoyé loin dans sa
     * direction (pour les flèches de bord d'écran).
     */
    private double[] toScreen(double x, double y, double scale) {
        if (cam != null) {
            if (cam.project(x, y, 0, proj)) {
                return new double[]{proj[0], proj[1]};
            }
            return new double[]{getWidth() / 2.0 + (x - camX) * 1000, getHeight() * 2.0};
        }
        return new double[]{getWidth() / 2.0 + (x - camX) * scale, getHeight() / 2.0 + (y - camY) * scale};
    }

    /** Objet de la scène 3D à dessiner dans l'ordre de profondeur. */
    private record Drawable(double depth, Runnable painter) {
    }

    /** Le monde en 3D : sol, ombres, objets posés, objets en volume triés par profondeur, tirs, puis textes. */
    private void paintWorld3D(Graphics2D g, GameSnapshot snap) {
        scene.drawGround(g, cam, snap, session.localPlayerId(), time);
        if (snap == null) {
            drawParticles3D(g);
            return;
        }
        List<Drawable> drawables = new ArrayList<>();
        for (AsteroidState a : snap.asteroids()) {
            if (onScreen(a.x, a.y, a.radius + 120)) {
                scene.drawShadow(g, cam, a.x, a.y, a.radius * 0.95);
            }
            if (onScreen(a.x, a.y, a.radius)) {
                drawables.add(new Drawable(cam.depth(a.x, a.y, 0), () -> scene.drawAsteroid(g, cam, a)));
            }
        }
        for (CreatureState c : snap.creatures()) {
            if (onScreen(c.x, c.y, c.radius * 3 + 120)) {
                scene.drawShadow(g, cam, c.x, c.y, c.radius);
            }
            if (onScreen(c.x, c.y, c.radius * 3)) {
                drawables.add(new Drawable(cam.depth(c.x, c.y, 0), () -> scene.drawCreature(g, cam, c, time)));
            }
        }
        for (ShipState s : snap.ships()) {
            if (!s.alive) {
                continue;
            }
            if (onScreen(s.x, s.y, 180)) {
                scene.drawShadow(g, cam, s.x, s.y, s.model().radius() * 1.1);
            }
            if (onScreen(s.x, s.y, 60)) {
                boolean blink = s.shieldTimer <= 0 && s.invulnerableTimer > 0
                        && ((int) (s.invulnerableTimer * 12)) % 2 == 0;
                float alpha = blink ? 0.35f : 1f;
                drawables.add(new Drawable(cam.depth(s.x, s.y, 0), () -> scene.drawShip(g, cam, s, alpha, time)));
            }
        }
        for (PickupState p : snap.pickups()) {
            if (onScreen(p.x, p.y, 40)) {
                scene.drawShadow(g, cam, p.x, p.y, 10);
                drawables.add(new Drawable(cam.depth(p.x, p.y, 0), () -> {
                    Graphics2D dg = cam.decal(g, p.x, p.y, 0);
                    TerritoryRenderer.drawPickup(dg, p, time);
                    dg.dispose();
                }));
            }
        }
        for (PointOfInterest poi : regions.pointsOfInterestAround(camX, camY, 1, RegionMap.currentDay())) {
            if (poi.type() != PointOfInterest.Type.RELIC || isTargetDone(poi.id()) || !onScreen(poi.x(), poi.y(), 60)) {
                continue;
            }
            scene.drawPillar(g, cam, poi.x(), poi.y(), new Color(80, 230, 255), 90, time);
            Graphics2D dg = cam.decal(g, poi.x(), poi.y(), 0);
            drawRelic(dg, poi, false);
            dg.dispose();
            if (cam.project(poi.x(), poi.y(), 40, proj)) {
                String label = poi.name() + " · " + poi.reward() + " jetons";
                g.setFont(LABEL_FONT);
                g.setColor(new Color(160, 240, 255));
                g.drawString(label, (float) (proj[0] - g.getFontMetrics().stringWidth(label) / 2.0), (float) proj[1]);
            }
        }
        if (waypoint != null && onScreen(waypoint.x(), waypoint.y(), 40)) {
            scene.drawPillar(g, cam, waypoint.x(), waypoint.y(), new Color(255, 215, 60), 320, time);
            Graphics2D dg = cam.decal(g, waypoint.x(), waypoint.y(), 0);
            drawWaypointBeacon(dg);
            dg.dispose();
        }

        drawables.sort(Comparator.comparingDouble(Drawable::depth).reversed());
        for (Drawable d : drawables) {
            d.painter().run();
        }
        drawProjectiles(g, snap);
        drawParticles3D(g);
        drawFlashes(g);

        // Textes à l'écran (taille fixe), au-dessus des objets
        for (CreatureState c : snap.creatures()) {
            if (onScreen(c.x, c.y, c.radius * 3) && cam.project(c.x, c.y, c.radius * 0.9, proj)) {
                double k = cam.focalScale(proj[2]);
                drawCreatureLabel(g, c, proj[0], proj[1] - c.radius * k * 1.2 - 12, k);
            }
        }
        for (ShipState s : snap.ships()) {
            if (s.alive && onScreen(s.x, s.y, 60) && cam.project(s.x, s.y, 10, proj)) {
                double k = cam.focalScale(proj[2]);
                drawShipLabel(g, s, s.id == session.localPlayerId(), proj[0], proj[1] - s.model().radius() * k - 22);
            }
        }
    }

    private void drawParticles3D(Graphics2D g) {
        for (Particle p : particles) {
            if (!cam.project(p.x, p.y, 0, proj)) {
                continue;
            }
            double size = p.size * cam.focalScale(proj[2]);
            float alpha = (float) Math.max(0, Math.min(1, p.life / 0.6));
            Color c = p.color;
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (alpha * 255)));
            g.fill(new Ellipse2D.Double(proj[0] - size / 2, proj[1] - size / 2, size, size));
        }
    }

    private boolean onScreen(double x, double y, double margin) {
        if (cam != null) {
            return cam.visible(x, y, 0, margin);
        }
        double scale = Math.min(getWidth() / GameConfig.VIEW_WIDTH, getHeight() / GameConfig.VIEW_HEIGHT);
        double halfW = getWidth() / scale / 2 + margin;
        double halfH = getHeight() / scale / 2 + margin;
        return Math.abs(x - camX) <= halfW && Math.abs(y - camY) <= halfH;
    }

    private static void panel(Graphics2D g, int x, int y, int w, int h) {
        RoundRectangle2D.Double r = new RoundRectangle2D.Double(x, y, w, h, 14, 14);
        g.setColor(PANEL_BG);
        g.fill(r);
        g.setColor(PANEL_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(r);
    }

    private static void button(Graphics2D g, Rectangle r, String text, boolean primary) {
        RoundRectangle2D.Double shape = new RoundRectangle2D.Double(r.x, r.y, r.width, r.height, 12, 12);
        g.setColor(primary ? new Color(40, 120, 200, 220) : new Color(255, 255, 255, 30));
        g.fill(shape);
        g.setColor(primary ? CYAN : PANEL_BORDER);
        g.draw(shape);
        g.setFont(HUD_FONT);
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString(text, r.x + (r.width - fm.stringWidth(text)) / 2, r.y + (r.height + fm.getAscent()) / 2 - 3);
    }

    private void drawCentered(Graphics2D g, String text, Font font, Color color, int baseline) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, baseline);
    }

    private static double hpRatio(ShipState s) {
        return s.maxHp <= 0 ? 0 : Math.max(0, Math.min(1.0, (double) s.hp / s.maxHp));
    }

    private static Color hpColor(ShipState s) {
        double ratio = hpRatio(s);
        if (ratio > 0.5) {
            return new Color(70, 210, 90);
        }
        return ratio > 0.25 ? new Color(240, 170, 50) : new Color(230, 60, 60);
    }

    /** Particule d'effet visuel (client uniquement, non synchronisée). */
    private static final class Particle {
        double x;
        double y;
        double vx;
        double vy;
        double life;
        final Color color;
        final double size;

        Particle(double x, double y, double vx, double vy, double life, Color color, double size) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.color = color;
            this.size = size;
        }
    }

    /** Message temporaire. */
    private static final class Toast {
        final String text;
        double life;

        Toast(String text, double life) {
            this.text = text;
            this.life = life;
        }
    }
}
