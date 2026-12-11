package com.spacegame.client.ui;

import com.spacegame.client.render3d.Camera3D;
import com.spacegame.client.render3d.Scene3D;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipModel;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;

/** Aperçu animé d'un vaisseau (garage, menu) : il tourne lentement au-dessus d'un socle lumineux. */
@SuppressWarnings("serial")
public final class ShipPreview extends JComponent {

    /** Moteur 3D partagé par les aperçus (tous dessinés sur le fil Swing). */
    private static final Scene3D SCENE = new Scene3D();

    private final Timer timer;
    private int modelId;
    private double time;
    private final boolean rotating;

    public ShipPreview(int modelId, int size, boolean rotating) {
        this.modelId = modelId;
        this.rotating = rotating;
        setPreferredSize(new Dimension(size, size));
        setOpaque(false);
        timer = new Timer(33, e -> {
            time += 0.033;
            repaint();
        });
    }

    public void setModel(int id) {
        modelId = id;
        repaint();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        timer.start();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        UiKit.smooth(g2);
        double w = getWidth();
        double h = getHeight();
        double cx = w / 2;
        double cy = h / 2;
        double size = Math.min(w, h);
        ShipModel m = ShipCatalog.get(modelId);
        Color accent = new Color(m.accentColor());

        // Socle lumineux
        double pr = size * 0.42;
        g2.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) pr, new float[]{0f, 1f},
                new Color[]{new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 70), new Color(0, 0, 0, 0)}));
        g2.fill(new Ellipse2D.Double(cx - pr, cy - pr, pr * 2, pr * 2));
        g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 90));
        g2.setStroke(new BasicStroke(1.5f));
        double ring = size * 0.36;
        g2.draw(new Ellipse2D.Double(cx - ring, cy - ring, ring * 2, ring * 2));

        // Modèle 3D qui tourne lentement sur lui-même, vu en plongée
        double scale = size / (m.radius() * 7.0);
        double yaw = rotating ? -Math.PI / 2 + time * 0.7 : -Math.PI / 2 - 0.6;
        Camera3D cam = new Camera3D(0, 0, (int) w, (int) h, scale, Math.toRadians(55));
        SCENE.drawShipModel(g2, cam, modelId, 0, 0, Math.sin(time * 1.6) * m.radius() * 0.08, yaw,
                Math.sin(time * 0.9) * 0.12, 1f, true, time);
        g2.dispose();
    }
}
