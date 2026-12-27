package be.hepl.eolien.view;

import be.hepl.eolien.model.MesureScada;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Bonus metier : rose des vents sur la fenetre courante (8 secteurs de 45 degres).
 */
public class WindRosePanel extends JPanel {

    private static final String[] LABELS = {"N", "NE", "E", "SE", "S", "SO", "O", "NO"};
    private static final int NB_SECTORS = 8;

    private int[] counts = new int[NB_SECTORS];
    private double[] sumSpeed = new double[NB_SECTORS];
    private int totalSamples = 0;

    public WindRosePanel() {
        setPreferredSize(new Dimension(240, 260));
        setMinimumSize(new Dimension(200, 220));
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createTitledBorder("Rose des vents (fenêtre)"));
    }

    public void updateWindow(List<MesureScada> fenetre) {
        int[] nextCounts = new int[NB_SECTORS];
        double[] nextSpeed = new double[NB_SECTORS];
        int total = 0;

        if (fenetre != null) {
            for (MesureScada m : fenetre) {
                double dir = m.directionVentDeg();
                int sector = (int) (((dir + 22.5) % 360.0) / 45.0);
                if (sector < 0 || sector >= NB_SECTORS) {
                    sector = 0;
                }
                nextCounts[sector]++;
                nextSpeed[sector] += m.vitesseVentMs();
                total++;
            }
        }

        this.counts = nextCounts;
        this.sumSpeed = nextSpeed;
        this.totalSamples = total;
        repaint();
    }

    public void clearData() {
        updateWindow(List.of());
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;
        int cy = (h + 10) / 2;
        int maxRadius = Math.max(40, Math.min(w, h) / 2 - 36);

        // Cercles concentriques de repere
        g2.setColor(new Color(220, 225, 232));
        g2.setStroke(new BasicStroke(1.0f));
        for (int i = 1; i <= 3; i++) {
            int r = maxRadius * i / 3;
            g2.drawOval(cx - r, cy - r, 2 * r, 2 * r);
        }

        // Axes des secteurs
        for (int i = 0; i < NB_SECTORS; i++) {
            double angleRad = Math.toRadians(i * 45.0 - 90.0);
            int xEnd = cx + (int) Math.round(maxRadius * Math.cos(angleRad));
            int yEnd = cy + (int) Math.round(maxRadius * Math.sin(angleRad));
            g2.drawLine(cx, cy, xEnd, yEnd);
        }

        // Etiquettes cardinales
        g2.setColor(new Color(70, 75, 85));
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        FontMetrics fm = g2.getFontMetrics();
        for (int i = 0; i < NB_SECTORS; i++) {
            double angleRad = Math.toRadians(i * 45.0 - 90.0);
            int lr = maxRadius + 16;
            int lx = cx + (int) Math.round(lr * Math.cos(angleRad)) - fm.stringWidth(LABELS[i]) / 2;
            int ly = cy + (int) Math.round(lr * Math.sin(angleRad)) + fm.getAscent() / 2 - 1;
            g2.drawString(LABELS[i], lx, ly);
        }

        // Secteurs proportionnels a la frequence dans la fenetre courante
        if (totalSamples > 0) {
            int maxCount = 0;
            for (int c : counts) {
                if (c > maxCount) {
                    maxCount = c;
                }
            }
            if (maxCount > 0) {
                for (int i = 0; i < NB_SECTORS; i++) {
                    if (counts[i] == 0) {
                        continue;
                    }
                    double ratio = (double) counts[i] / maxCount;
                    int r = Math.max(8, (int) Math.round(maxRadius * ratio));
                    double avgSpeed = sumSpeed[i] / counts[i];
                    g2.setColor(colorForSpeed(avgSpeed));
                    int startAngle = (int) Math.round(90.0 - i * 45.0 - 20.0);
                    g2.fillArc(cx - r, cy - r, 2 * r, 2 * r, startAngle, 40);
                    g2.setColor(new Color(20, 80, 120));
                    g2.drawArc(cx - r, cy - r, 2 * r, 2 * r, startAngle, 40);
                }
            }
        } else {
            String msg = "Aucune donnée";
            int mw = fm.stringWidth(msg);
            g2.setColor(Color.GRAY);
            g2.drawString(msg, cx - mw / 2, cy + 4);
        }

        g2.dispose();
    }

    private static Color colorForSpeed(double speedMs) {
        if (speedMs < 5.0) {
            return new Color(100, 181, 246, 180);
        }
        if (speedMs < 10.0) {
            return new Color(30, 136, 229, 195);
        }
        if (speedMs < 15.0) {
            return new Color(255, 167, 38, 200);
        }
        return new Color(229, 57, 53, 210);
    }
}
