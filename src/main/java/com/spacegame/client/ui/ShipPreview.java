package com.spacegame.client.ui;

import com.spacegame.client.render.ShipRenderer;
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

        double scale = size / (m.radius() * 5.0);
        double angle = rotating ? -Math.PI / 2 + Math.sin(time * 0.6) * 0.5 : -Math.PI / 2;
        Graphics2D sg = (Graphics2D) g2.create();
        sg.translate(cx, cy + Math.sin(time * 1.6) * size * 0.012);
        sg.scale(scale, scale);
        ShipRenderer.draw(sg, modelId, 0, 0, angle, true, 1f, time);
        sg.dispose();
        g2.dispose();
    }
}
