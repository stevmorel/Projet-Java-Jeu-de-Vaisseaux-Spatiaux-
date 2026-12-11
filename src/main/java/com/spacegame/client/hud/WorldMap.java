package com.spacegame.client.hud;

import com.spacegame.client.render.CreatureRenderer;
import com.spacegame.client.render.SpaceBackground;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.Region;
import com.spacegame.model.ShipState;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/**
 * Carte complète du monde (touche Tab), comme dans les jeux en monde ouvert : on y repère les régions et leur
 * difficulté, les zones de raid, les galaxies, et surtout les <b>cibles du jour</b> (primes et reliques) avec leur
 * récompense. Un clic sur une cible (ou dans la liste) place un point de passage que le radar et le HUD suivent ;
 * clic droit pour l'effacer. Molette : zoom ; glisser : déplacer la carte ; C : recentrer.
 */
public final class WorldMap {

    private static final double MIN_ZOOM = 0.004;
    private static final double MAX_ZOOM = 0.08;
    private static final double DEFAULT_ZOOM = 0.018;
    private static final int PANEL_W = 330;
    private static final int ROW_H = 46;
    private static final int MAX_ROWS = 8;

    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 20);
    private static final Font BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    private static final Font TINY = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    private static final Color TEXT = new Color(225, 235, 255);
    private static final Color MUTED = new Color(150, 165, 200);
    private static final Color CYAN = new Color(90, 220, 255);
    private static final Color RAID = new Color(200, 70, 255);
    private static final Color GOLD = new Color(255, 210, 70);

    private final RegionMap regions = RegionMap.shared();
    private final Consumer<Waypoint> onWaypoint;

    private boolean open;
    private double centerX;
    private double centerY;
    private double zoom = DEFAULT_ZOOM;
    private Point pressPoint;
    private Point lastDrag;
    private boolean dragging;
    private Point hover;
    /** Pilotage à la manette : une mire au centre de la carte remplace le pointeur. */
    private boolean padMode;
    private String padHint = "";

    // Géométrie de la dernière image (pour les clics)
    private final Rectangle mapArea = new Rectangle();
    private final List<Rectangle> rowBounds = new ArrayList<>();
    private final List<PointOfInterest> rowTargets = new ArrayList<>();
    private final List<PointOfInterest> visibleTargets = new ArrayList<>();
    private double lastMeX;
    private double lastMeY;

    /** @param onWaypoint reçoit le nouveau point de passage ({@code null} = effacé) */
    public WorldMap(Consumer<Waypoint> onWaypoint) {
        this.onWaypoint = onWaypoint;
    }

    public boolean isOpen() {
        return open;
    }

    /** Ouvre la carte centrée sur le joueur. */
    public void open(ShipState me) {
        open = true;
        if (me != null) {
            centerX = me.x;
            centerY = me.y;
        }
        dragging = false;
        pressPoint = null;
    }

    public void close() {
        open = false;
        dragging = false;
        pressPoint = null;
    }

    /** Recentre sur le joueur. */
    public void recenter() {
        centerX = lastMeX;
        centerY = lastMeY;
    }

    // ------------------------------------------------------------------------------------------
    // Souris
    // ------------------------------------------------------------------------------------------

    public void mousePressed(MouseEvent e) {
        pressPoint = e.getPoint();
        lastDrag = e.getPoint();
        dragging = false;
    }

    public void mouseDragged(MouseEvent e) {
        if (pressPoint == null || !mapArea.contains(pressPoint)) {
            return;
        }
        if (!dragging && pressPoint.distance(e.getPoint()) > 4) {
            dragging = true;
        }
        if (dragging) {
            centerX -= (e.getX() - lastDrag.x) / zoom;
            centerY -= (e.getY() - lastDrag.y) / zoom;
        }
        lastDrag = e.getPoint();
        hover = e.getPoint();
    }

    public void mouseReleased(MouseEvent e) {
        if (pressPoint == null) {
            return;
        }
        boolean wasDrag = dragging;
        dragging = false;
        pressPoint = null;
        if (wasDrag) {
            return;
        }
        Point p = e.getPoint();
        if (e.getButton() == MouseEvent.BUTTON3) {
            onWaypoint.accept(null);
            return;
        }
        for (int i = 0; i < rowBounds.size(); i++) {
            if (rowBounds.get(i).contains(p)) {
                PointOfInterest poi = rowTargets.get(i);
                onWaypoint.accept(new Waypoint(poi.x(), poi.y(), poi.name(), poi.id()));
                centerX = poi.x();
                centerY = poi.y();
                return;
            }
        }
        if (!mapArea.contains(p)) {
            return;
        }
        PointOfInterest hit = targetAt(p);
        if (hit != null) {
            onWaypoint.accept(new Waypoint(hit.x(), hit.y(), hit.name(), hit.id()));
        } else {
            onWaypoint.accept(new Waypoint(toWorldX(p.x), toWorldY(p.y), "Point personnalisé", 0));
        }
    }

    public void mouseMoved(MouseEvent e) {
        hover = e.getPoint();
    }

    /** Zoom à la molette, centré sur le pointeur. */
    public void mouseWheel(MouseEvent e, int rotation) {
        if (!mapArea.contains(e.getPoint())) {
            return;
        }
        double wx = toWorldX(e.getX());
        double wy = toWorldY(e.getY());
        double factor = rotation < 0 ? 1.25 : 0.8;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
        centerX = wx - (e.getX() - mapCenterX()) / zoom;
        centerY = wy - (e.getY() - mapCenterY()) / zoom;
    }

    /** Mode manette (mire au centre) et texte d'aide des boutons. */
    public void setPadMode(boolean value) {
        padMode = value;
    }

    public void setPadHint(String hint) {
        padHint = hint == null ? "" : hint;
    }

    /** Déplace la carte (pixels de l'écran). */
    public void pan(double dx, double dy) {
        centerX += dx / zoom;
        centerY += dy / zoom;
    }

    /** Place le point de passage sous la mire (sur une cible si elle est assez proche). */
    public void confirmAtCenter() {
        Point p = new Point((int) Math.round(mapCenterX()), (int) Math.round(mapCenterY()));
        PointOfInterest hit = targetAt(p, 26);
        if (hit != null) {
            onWaypoint.accept(new Waypoint(hit.x(), hit.y(), hit.name(), hit.id()));
        } else {
            onWaypoint.accept(new Waypoint(centerX, centerY, "Point personnalisé", 0));
        }
    }

    /** Zoom au clavier (+ / −). */
    public void zoomBy(double factor) {
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
    }

    // ------------------------------------------------------------------------------------------
    // Dessin
    // ------------------------------------------------------------------------------------------

    /**
     * @param isDone vrai si la cible d'identifiant donné a déjà été obtenue aujourd'hui
     */
    public void draw(Graphics2D g, int width, int height, GameSnapshot snap, ShipState me, Waypoint waypoint,
                     IntPredicate isDone, double time) {
        if (me != null) {
            lastMeX = me.x;
            lastMeY = me.y;
        }
        g.setColor(new Color(2, 6, 16, 245));
        g.fillRect(0, 0, width, height);
        mapArea.setBounds(16, 58, width - PANEL_W - 40, height - 110);

        // En-tête
        g.setFont(TITLE);
        g.setColor(TEXT);
        g.drawString("CARTE DE LA GALAXIE", 20, 36);
        g.setFont(SMALL);
        g.setColor(MUTED);
        g.drawString(padMode ? padHint : "Molette : zoom   ·   Glisser : déplacer   ·   Clic : point de passage   ·   "
                + "Clic droit : l'effacer   ·   C : recentrer   ·   Tab / Échap : fermer", 260, 34);

        Graphics2D mg = (Graphics2D) g.create();
        mg.clip(mapArea);
        mg.setColor(new Color(6, 12, 26));
        mg.fill(mapArea);
        drawSectors(mg);
        drawTerritories(mg, snap, me);
        drawGalaxyRings(mg);
        long day = RegionMap.currentDay();
        drawTargets(mg, day, isDone, time);
        drawShips(mg, snap, me);
        if (waypoint != null) {
            double wx = toScreenX(waypoint.x());
            double wy = toScreenY(waypoint.y());
            if (me != null) {
                mg.setColor(new Color(255, 215, 60, 140));
                mg.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f,
                        new float[]{8f, 6f}, (float) (14 - (time * 30) % 14)));
                mg.draw(new java.awt.geom.Line2D.Double(toScreenX(me.x), toScreenY(me.y), wx, wy));
            }
            Radar.drawWaypointIcon(mg, wx, wy, 11);
        }
        if (padMode) {
            hover = new Point((int) Math.round(mapCenterX()), (int) Math.round(mapCenterY()));
            double cx = mapCenterX();
            double cy = mapCenterY();
            mg.setColor(new Color(255, 255, 255, 200));
            mg.setStroke(new BasicStroke(2f));
            mg.draw(new java.awt.geom.Ellipse2D.Double(cx - 14, cy - 14, 28, 28));
            mg.draw(new java.awt.geom.Line2D.Double(cx - 24, cy, cx - 8, cy));
            mg.draw(new java.awt.geom.Line2D.Double(cx + 8, cy, cx + 24, cy));
            mg.draw(new java.awt.geom.Line2D.Double(cx, cy - 24, cx, cy - 8));
            mg.draw(new java.awt.geom.Line2D.Double(cx, cy + 8, cx, cy + 24));
        }
        drawTooltip(mg, isDone);
        mg.dispose();
        g.setColor(new Color(90, 160, 255, 110));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(mapArea);

        drawLegend(g, mapArea.x, mapArea.y + mapArea.height + 8);
        drawSidePanel(g, width - PANEL_W - 14, 58, PANEL_W, height - 110, me, waypoint, day, isDone);
    }

    private void drawSectors(Graphics2D g) {
        double size = GameConfig.SECTOR_SIZE * zoom;
        int sx0 = RegionMap.sectorIndex(toWorldX(mapArea.x));
        int sx1 = RegionMap.sectorIndex(toWorldX(mapArea.x + mapArea.width));
        int sy0 = RegionMap.sectorIndex(toWorldY(mapArea.y));
        int sy1 = RegionMap.sectorIndex(toWorldY(mapArea.y + mapArea.height));
        g.setStroke(new BasicStroke(1f));
        for (int sx = sx0; sx <= sx1; sx++) {
            for (int sy = sy0; sy <= sy1; sy++) {
                Region r = regions.sector(sx, sy);
                double px = toScreenX(RegionMap.sectorStart(sx));
                double py = toScreenY(RegionMap.sectorStart(sy));
                Rectangle2D.Double tile = new Rectangle2D.Double(px, py, size, size);
                Color c = r.isRaid() ? RAID : SpaceBackground.difficultyColor(r.difficulty());
                g.setColor(SpaceBackground.withAlpha(c, r.isRaid() ? 75 : 45));
                g.fill(tile);
                if (r.isRaid()) {
                    Radar.hatch(g, tile, SpaceBackground.withAlpha(RAID, 90), Math.max(5, size / 8));
                }
                g.setColor(SpaceBackground.withAlpha(c, 80));
                g.draw(tile);
                if (size >= 34) {
                    g.setFont(TINY);
                    g.setColor(SpaceBackground.withAlpha(c, 230));
                    String tag = r.isRaid() ? "RAID" : r.kind() == Region.Kind.NEST ? "NID " + r.difficulty()
                            : r.kind() == Region.Kind.ORIGIN ? "BASE" : Integer.toString(r.difficulty());
                    g.drawString(tag, (float) (px + 4), (float) (py + 13));
                }
                if (size >= 110) {
                    g.setFont(TINY);
                    g.setColor(SpaceBackground.withAlpha(TEXT, 150));
                    g.drawString(r.name(), (float) (px + 4), (float) (py + size - 6));
                }
            }
        }
    }

    /** Territoires des joueurs (le tien en cyan), avec leur niveau et les conquêtes en cours. */
    private void drawTerritories(Graphics2D g, GameSnapshot snap, ShipState me) {
        if (snap == null) {
            return;
        }
        double size = GameConfig.SECTOR_SIZE * zoom;
        int localId = me != null ? me.id : 0;
        for (com.spacegame.model.TerritoryState t : snap.territories()) {
            double px = toScreenX(RegionMap.sectorStart(t.sectorX));
            double py = toScreenY(RegionMap.sectorStart(t.sectorY));
            Rectangle2D.Double tile = new Rectangle2D.Double(px, py, size, size);
            if (t.ownerId != 0) {
                Color c = com.spacegame.client.render.TerritoryRenderer.ownerColor(t.ownerId, localId);
                g.setColor(SpaceBackground.withAlpha(c, 90));
                g.fill(tile);
                g.setColor(c);
                g.setStroke(new BasicStroke(2.5f));
                g.draw(new Rectangle2D.Double(px + 1.5, py + 1.5, size - 3, size - 3));
                if (size >= 34) {
                    g.setFont(TINY);
                    g.setColor(Color.WHITE);
                    String txt = "★".repeat(Math.max(1, t.level));
                    g.drawString(txt, (float) (px + 4), (float) (py + size - 6));
                }
            }
            if (t.capturing()) {
                g.setColor(new Color(255, 215, 60));
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{6f, 4f}, 0f));
                g.draw(tile);
            }
        }
    }

    /** Frontières approximatives des galaxies (cercles centrés sur le départ) et leur nom. */
    private void drawGalaxyRings(Graphics2D g) {
        double ox = toScreenX(0);
        double oy = toScreenY(0);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f,
                new float[]{10f, 8f}, 0f));
        for (int k = 1; k <= 12; k++) {
            double rr = k * 4 * GameConfig.SECTOR_SIZE * zoom;
            g.setColor(new Color(255, 255, 255, 60));
            g.draw(new Ellipse2D.Double(ox - rr, oy - rr, rr * 2, rr * 2));
        }
        g.setFont(BOLD);
        for (int k = 0; k <= 12; k++) {
            double rr = (k * 4 + 2) * GameConfig.SECTOR_SIZE * zoom;
            if (k == 0) {
                rr = 1.2 * GameConfig.SECTOR_SIZE * zoom;
            }
            Region sample = regions.sector(0, -(k * 4 + 2));
            String name = sample.galaxyName().toUpperCase();
            FontMetrics fm = g.getFontMetrics();
            float x = (float) (ox - fm.stringWidth(name) / 2.0);
            float y = (float) (oy - rr);
            g.setColor(new Color(0, 0, 0, 140));
            g.drawString(name, x + 1, y + 1);
            g.setColor(new Color(255, 255, 255, 170));
            g.drawString(name, x, y);
        }
    }

    private void drawTargets(Graphics2D g, long day, IntPredicate isDone, double time) {
        visibleTargets.clear();
        if (GameConfig.SECTOR_SIZE * zoom < 30) {
            return; // trop dézoomé : les cibles seraient illisibles
        }
        int sx0 = RegionMap.sectorIndex(toWorldX(mapArea.x));
        int sx1 = RegionMap.sectorIndex(toWorldX(mapArea.x + mapArea.width));
        int sy0 = RegionMap.sectorIndex(toWorldY(mapArea.y));
        int sy1 = RegionMap.sectorIndex(toWorldY(mapArea.y + mapArea.height));
        for (int sx = sx0; sx <= sx1; sx++) {
            for (int sy = sy0; sy <= sy1; sy++) {
                visibleTargets.addAll(regions.pointsOfInterest(sx, sy, day));
            }
        }
        double size = Math.max(7, Math.min(13, GameConfig.SECTOR_SIZE * zoom / 6));
        for (PointOfInterest poi : visibleTargets) {
            double x = toScreenX(poi.x());
            double y = toScreenY(poi.y());
            boolean done = isDone.test(poi.id());
            Graphics2D ig = (Graphics2D) g.create();
            if (done) {
                ig.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.35f));
            }
            if (poi.type() == PointOfInterest.Type.BOUNTY) {
                Radar.drawBountyIcon(ig, x, y, size, CreatureRenderer.classColor(poi.threat()), poi.threat().letter);
            } else {
                Radar.drawRelicIcon(ig, x, y, size * 0.85);
            }
            ig.dispose();
        }
    }

    private void drawShips(Graphics2D g, GameSnapshot snap, ShipState me) {
        // Station de départ
        double ox = toScreenX(0);
        double oy = toScreenY(0);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Rectangle2D.Double(ox - 5, oy - 5, 10, 10));
        if (snap == null) {
            return;
        }
        for (ShipState s : snap.ships()) {
            if (!s.alive || s.bot || (me != null && s.id == me.id)) {
                continue;
            }
            double x = toScreenX(s.x);
            double y = toScreenY(s.y);
            g.setColor(new Color(160, 255, 170));
            g.fill(new Ellipse2D.Double(x - 5, y - 5, 10, 10));
            g.setFont(TINY);
            g.drawString(s.name, (float) (x + 8), (float) (y + 4));
        }
        if (me != null) {
            double x = toScreenX(me.x);
            double y = toScreenY(me.y);
            Path2D.Double arrow = new Path2D.Double();
            double a = me.angle;
            arrow.moveTo(x + Math.cos(a) * 12, y + Math.sin(a) * 12);
            arrow.lineTo(x + Math.cos(a + 2.5) * 9, y + Math.sin(a + 2.5) * 9);
            arrow.lineTo(x + Math.cos(a + Math.PI) * 4, y + Math.sin(a + Math.PI) * 4);
            arrow.lineTo(x + Math.cos(a - 2.5) * 9, y + Math.sin(a - 2.5) * 9);
            arrow.closePath();
            g.setColor(CYAN);
            g.fill(arrow);
            g.setColor(Color.WHITE);
            g.draw(arrow);
        }
    }

    private void drawTooltip(Graphics2D g, IntPredicate isDone) {
        if (hover == null || !mapArea.contains(hover) || dragging) {
            return;
        }
        PointOfInterest poi = targetAt(hover);
        List<String> lines = new ArrayList<>();
        if (poi != null) {
            lines.add(poi.name());
            lines.add(describe(poi));
            lines.add(isDone.test(poi.id()) ? "Déjà obtenue aujourd'hui" : "Clic : y placer un point de passage");
        } else {
            Region r = regions.regionAt(toWorldX(hover.x), toWorldY(hover.y));
            lines.add(r.name());
            lines.add(r.galaxyName() + " · difficulté " + r.difficulty() + "/10");
            lines.add(zoneDetails(r));
        }
        g.setFont(SMALL);
        FontMetrics fm = g.getFontMetrics();
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, fm.stringWidth(l));
        }
        w += 20;
        int h = lines.size() * 17 + 10;
        int x = Math.min(hover.x + 16, mapArea.x + mapArea.width - w - 4);
        int y = Math.min(hover.y + 16, mapArea.y + mapArea.height - h - 4);
        g.setColor(new Color(8, 14, 32, 235));
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 10, 10));
        g.setColor(new Color(90, 160, 255, 140));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 10, 10));
        int ly = y + 19;
        for (int i = 0; i < lines.size(); i++) {
            g.setFont(i == 0 ? BOLD : SMALL);
            g.setColor(i == 0 ? TEXT : MUTED);
            g.drawString(lines.get(i), x + 10, ly);
            ly += 17;
        }
    }

    /** Ce que l'on trouve dans une région (infobulle). */
    public static String zoneDetails(Region r) {
        return switch (r.kind()) {
            case RAID_ARENA -> "Raid : aucune météorite, combats x2";
            case RAID_RUINS -> "Raid : quelques gros rochers lents (couvert), combats x2";
            case RAID_BELT -> "Raid : fine ceinture de petits rochers, combats x2";
            case NEST -> "Nid : nombreuses créatures";
            case PIRATE -> "Territoire pirate";
            case STORM -> "Météores rapides";
            case DENSE -> "Rochers très nombreux";
            case ORIGIN -> "Point de départ, zone sûre";
            default -> r.creatures() > 0 ? "Créatures : " + speciesList(r) : "Rochers";
        };
    }

    private static String speciesList(Region r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.species().size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(r.species().get(i).label);
        }
        return sb.toString();
    }

    private static String describe(PointOfInterest poi) {
        if (poi.type() == PointOfInterest.Type.BOUNTY) {
            return "Prime · " + poi.threat().badge() + " · " + poi.reward() + " jetons";
        }
        return "Relique · " + poi.reward() + " jetons";
    }

    private void drawLegend(Graphics2D g, int x, int y) {
        g.setFont(TINY);
        g.setColor(MUTED);
        g.drawString("DIFFICULTÉ", x, y + 12);
        for (int d = 1; d <= 10; d++) {
            g.setColor(SpaceBackground.difficultyColor(d));
            g.fill(new RoundRectangle2D.Double(x + 70 + (d - 1) * 18, y + 3, 15, 10, 3, 3));
        }
        int lx = x + 270;
        g.setColor(SpaceBackground.withAlpha(RAID, 120));
        Rectangle2D.Double sw = new Rectangle2D.Double(lx, y + 2, 16, 12);
        g.fill(sw);
        Radar.hatch(g, sw, RAID, 4);
        g.setColor(MUTED);
        g.drawString("Zone de raid", lx + 22, y + 12);
        Radar.drawBountyIcon(g, lx + 115, y + 8, 7, new Color(255, 160, 60), "A");
        g.setColor(MUTED);
        g.setFont(TINY);
        g.drawString("Prime (classe)", lx + 127, y + 12);
        Radar.drawRelicIcon(g, lx + 220, y + 8, 6);
        g.setColor(MUTED);
        g.setFont(TINY);
        g.drawString("Relique", lx + 230, y + 12);
        Radar.drawWaypointIcon(g, lx + 290, y + 10, 6);
        g.setColor(MUTED);
        g.setFont(TINY);
        g.drawString("Point de passage", lx + 300, y + 12);
    }

    /** Liste des cibles les plus proches, avec distance, récompense et état. */
    private void drawSidePanel(Graphics2D g, int x, int y, int w, int h, ShipState me, Waypoint waypoint, long day,
                               IntPredicate isDone) {
        g.setColor(new Color(8, 14, 32, 230));
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
        g.setColor(new Color(90, 160, 255, 110));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
        g.setFont(BOLD);
        g.setColor(GOLD);
        g.drawString("CIBLES ET DÉFIS DU JOUR", x + 14, y + 24);
        g.setFont(SMALL);
        g.setColor(MUTED);
        g.drawString("Primes : abattre la créature nommée.", x + 14, y + 44);
        g.drawString("Reliques : passer dessus pour la récupérer.", x + 14, y + 60);

        rowBounds.clear();
        rowTargets.clear();
        if (me == null) {
            return;
        }
        List<PointOfInterest> near = new ArrayList<>(regions.pointsOfInterestAround(me.x, me.y, 4, day));
        near.sort(Comparator.comparingDouble((PointOfInterest p) -> isDone.test(p.id()) ? 1 : 0)
                .thenComparingDouble(p -> Math.hypot(p.x() - me.x, p.y() - me.y)));
        int ry = y + 74;
        int rows = Math.min(MAX_ROWS, Math.min(near.size(), (h - 140) / ROW_H));
        for (int i = 0; i < rows; i++) {
            PointOfInterest poi = near.get(i);
            boolean done = isDone.test(poi.id());
            boolean selected = waypoint != null && waypoint.poiId() == poi.id();
            Rectangle row = new Rectangle(x + 8, ry, w - 16, ROW_H - 4);
            boolean hovered = hover != null && row.contains(hover);
            g.setColor(selected ? new Color(255, 210, 70, 45) : hovered ? new Color(255, 255, 255, 22)
                    : new Color(255, 255, 255, 8));
            g.fill(new RoundRectangle2D.Double(row.x, row.y, row.width, row.height, 10, 10));
            if (poi.type() == PointOfInterest.Type.BOUNTY) {
                Radar.drawBountyIcon(g, row.x + 18, row.y + row.height / 2.0, 10,
                        CreatureRenderer.classColor(poi.threat()), poi.threat().letter);
            } else {
                Radar.drawRelicIcon(g, row.x + 18, row.y + row.height / 2.0, 9);
            }
            g.setFont(BOLD);
            g.setColor(done ? MUTED : TEXT);
            g.drawString(fit(g, poi.name(), row.width - 110), row.x + 38, row.y + 17);
            g.setFont(SMALL);
            g.setColor(MUTED);
            String sub = (poi.type() == PointOfInterest.Type.BOUNTY ? poi.threat().badge() : "Relique")
                    + " · " + regions.regionAt(poi.x(), poi.y()).galaxyName();
            g.drawString(fit(g, sub, row.width - 110), row.x + 38, row.y + 34);
            String right = done ? "obtenue" : poi.reward() + " jetons";
            g.setFont(BOLD);
            g.setColor(done ? new Color(110, 240, 140) : GOLD);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(right, row.x + row.width - 10 - fm.stringWidth(right), row.y + 17);
            String dist = String.format("%.1f k", Math.hypot(poi.x() - me.x, poi.y() - me.y) / 1000);
            g.setFont(SMALL);
            g.setColor(MUTED);
            fm = g.getFontMetrics();
            g.drawString(dist, row.x + row.width - 10 - fm.stringWidth(dist), row.y + 34);
            rowBounds.add(row);
            rowTargets.add(poi);
            ry += ROW_H;
        }
        if (rows == 0) {
            g.setFont(SMALL);
            g.setColor(MUTED);
            g.drawString("Aucune cible dans les environs.", x + 14, ry + 16);
        }

        // Point de passage actuel
        int by = y + h - 56;
        g.setColor(new Color(255, 255, 255, 25));
        g.drawLine(x + 12, by - 8, x + w - 12, by - 8);
        g.setFont(TINY);
        g.setColor(MUTED);
        g.drawString("POINT DE PASSAGE", x + 14, by + 6);
        g.setFont(BOLD);
        if (waypoint == null) {
            g.setColor(MUTED);
            g.drawString("Aucun — clique sur une cible", x + 14, by + 26);
        } else {
            g.setColor(new Color(255, 215, 60));
            g.drawString(fit(g, waypoint.label(), w - 100), x + 14, by + 26);
            g.setFont(SMALL);
            g.setColor(MUTED);
            String d = String.format("%.1f k", Math.hypot(waypoint.x() - me.x, waypoint.y() - me.y) / 1000);
            g.drawString(d, x + w - 14 - g.getFontMetrics().stringWidth(d), by + 26);
            g.drawString("Clic droit sur la carte pour l'effacer", x + 14, by + 44);
        }
    }

    private PointOfInterest targetAt(Point p) {
        return targetAt(p, 14);
    }

    private PointOfInterest targetAt(Point p, double radius) {
        PointOfInterest best = null;
        double bestD = radius;
        for (PointOfInterest poi : visibleTargets) {
            double d = Math.hypot(toScreenX(poi.x()) - p.x, toScreenY(poi.y()) - p.y);
            if (d < bestD) {
                bestD = d;
                best = poi;
            }
        }
        return best;
    }

    private static String fit(Graphics2D g, String text, int maxWidth) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && fm.stringWidth(s + "…") > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    private double mapCenterX() {
        return mapArea.x + mapArea.width / 2.0;
    }

    private double mapCenterY() {
        return mapArea.y + mapArea.height / 2.0;
    }

    private double toScreenX(double wx) {
        return mapCenterX() + (wx - centerX) * zoom;
    }

    private double toScreenY(double wy) {
        return mapCenterY() + (wy - centerY) * zoom;
    }

    private double toWorldX(double sx) {
        return centerX + (sx - mapCenterX()) / zoom;
    }

    private double toWorldY(double sy) {
        return centerY + (sy - mapCenterY()) / zoom;
    }
}
