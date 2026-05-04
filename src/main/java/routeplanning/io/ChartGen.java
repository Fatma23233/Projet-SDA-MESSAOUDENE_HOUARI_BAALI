package routeplanning.io;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.geom.*;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

/**
 * Générateur de graphiques PNG via Java Graphics2D — zéro dépendance.
 * Produit des barplots, scatter plots et line charts publication-ready.
 */
public class ChartGen {

    static { System.setProperty("java.awt.headless", "true"); }

    static final Color BG = Color.WHITE;
    static final Color GRID = new Color(0xEC, 0xF0, 0xF1);
    static final Color AXIS = new Color(0xBD, 0xC3, 0xC7);
    static final Color TEXT = new Color(0x2C, 0x3E, 0x50);
    static final Color LABEL = new Color(0x7F, 0x8C, 0x8D);
    static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 18);
    static final Font LABEL_FONT = new Font("SansSerif", Font.PLAIN, 13);
    static final Font TICK_FONT = new Font("SansSerif", Font.PLAIN, 11);
    static final Font VALUE_FONT = new Font("SansSerif", Font.BOLD, 12);
    static final Font LEGEND_FONT = new Font("SansSerif", Font.PLAIN, 12);

    // ==================== Bar Chart ====================

    public static void barChart(String title, String[] labels, double[] values,
                                 Color[] colors, String yLabel, String path) throws IOException {
        int W = 800, H = 500;
        int mL = 90, mR = 30, mT = 60, mB = 80;
        int pW = W - mL - mR, pH = H - mT - mB;

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = setup(img, W, H);

        double maxVal = max(values) * 1.18;
        int n = labels.length;
        double barW = (double) pW / n * 0.6;
        double gap = (double) pW / n;

        // Title
        drawCenteredString(g, title, W / 2, 35, TITLE_FONT, TEXT);

        // Y grid + labels
        drawYAxis(g, mL, mT, pW, pH, maxVal, 5, yLabel);

        // Bars
        for (int i = 0; i < n; i++) {
            double x = mL + gap * i + (gap - barW) / 2;
            double barH = (values[i] / maxVal) * pH;
            double y = mT + pH - barH;

            g.setColor(colors[i % colors.length]);
            g.fill(new RoundRectangle2D.Double(x, y, barW, barH, 6, 6));

            // Value on top
            drawCenteredString(g, fmtNum(values[i]), (int)(x + barW / 2), (int)(y - 10), VALUE_FONT, TEXT);

            // Label below
            drawCenteredString(g, labels[i], (int)(x + barW / 2), mT + pH + 25, LABEL_FONT, TEXT);
        }

        // Axes
        g.setColor(AXIS); g.setStroke(new BasicStroke(2));
        g.drawLine(mL, mT + pH, mL + pW, mT + pH);
        g.drawLine(mL, mT, mL, mT + pH);

        g.dispose();
        save(img, path);
    }

    // ==================== Scatter Plot ====================

    public static void scatterPlot(String title, String xLabel, String yLabel,
                                    double[][] xData, double[][] yData,
                                    String[] names, Color[] colors, String path) throws IOException {
        int W = 850, H = 520;
        int mL = 90, mR = 160, mT = 60, mB = 70;
        int pW = W - mL - mR, pH = H - mT - mB;

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = setup(img, W, H);

        double maxX = 0, maxY = 0;
        for (double[] xs : xData) for (double x : xs) maxX = Math.max(maxX, x);
        for (double[] ys : yData) for (double y : ys) maxY = Math.max(maxY, y);
        maxX *= 1.08; maxY *= 1.12;

        drawCenteredString(g, title, W / 2, 35, TITLE_FONT, TEXT);
        drawYAxis(g, mL, mT, pW, pH, maxY, 5, yLabel);
        drawXAxis(g, mL, mT, pW, pH, maxX, 5, xLabel);

        // Points
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int s = 0; s < xData.length; s++) {
            Color c = new Color(colors[s].getRed(), colors[s].getGreen(), colors[s].getBlue(), 120);
            g.setColor(c);
            for (int i = 0; i < xData[s].length; i++) {
                int px = mL + (int)(xData[s][i] / maxX * pW);
                int py = mT + pH - (int)(yData[s][i] / maxY * pH);
                g.fillOval(px - 3, py - 3, 6, 6);
            }
        }

        // Legend
        drawLegend(g, names, colors, W - mR + 20, mT + 20);

        g.setColor(AXIS); g.setStroke(new BasicStroke(2));
        g.drawLine(mL, mT + pH, mL + pW, mT + pH);
        g.drawLine(mL, mT, mL, mT + pH);

        g.dispose();
        save(img, path);
    }

    // ==================== Line Chart ====================

    public static void lineChart(String title, String xLabel, String yLabel,
                                  double[] xVals, double[][] yData,
                                  String[] names, Color[] colors, String path) throws IOException {
        int W = 800, H = 480;
        int mL = 90, mR = 160, mT = 60, mB = 70;
        int pW = W - mL - mR, pH = H - mT - mB;

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = setup(img, W, H);

        double minX = xVals[0], maxX = xVals[xVals.length - 1];
        double maxY = 0;
        for (double[] ys : yData) for (double y : ys) maxY = Math.max(maxY, y);
        maxY *= 1.18;

        drawCenteredString(g, title, W / 2, 35, TITLE_FONT, TEXT);
        drawYAxis(g, mL, mT, pW, pH, maxY, 5, yLabel);

        // X tick labels
        g.setFont(TICK_FONT); g.setColor(LABEL);
        for (double xv : xVals) {
            int x = mL + (int)((xv - minX) / (maxX - minX) * pW);
            drawCenteredString(g, fmtNum(xv), x, mT + pH + 22, TICK_FONT, LABEL);
        }
        drawCenteredString(g, xLabel, mL + pW / 2, H - 15, LABEL_FONT, LABEL);

        // Lines + dots
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int s = 0; s < yData.length; s++) {
            g.setColor(colors[s]);
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            int[] px = new int[xVals.length];
            int[] py = new int[xVals.length];
            for (int i = 0; i < xVals.length; i++) {
                px[i] = mL + (int)((xVals[i] - minX) / (maxX - minX) * pW);
                py[i] = mT + pH - (int)(yData[s][i] / maxY * pH);
            }
            for (int i = 0; i < xVals.length - 1; i++) {
                g.drawLine(px[i], py[i], px[i + 1], py[i + 1]);
            }
            for (int i = 0; i < xVals.length; i++) {
                g.fillOval(px[i] - 5, py[i] - 5, 10, 10);
            }
        }

        drawLegend(g, names, colors, W - mR + 20, mT + 20);

        g.setColor(AXIS); g.setStroke(new BasicStroke(2));
        g.drawLine(mL, mT + pH, mL + pW, mT + pH);
        g.drawLine(mL, mT, mL, mT + pH);

        g.dispose();
        save(img, path);
    }

    // ==================== Helpers ====================

    private static Graphics2D setup(BufferedImage img, int w, int h) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(BG);
        g.fillRect(0, 0, w, h);
        return g;
    }

    private static void drawYAxis(Graphics2D g, int mL, int mT, int pW, int pH,
                                    double maxVal, int nTicks, String label) {
        for (int i = 0; i <= nTicks; i++) {
            int y = mT + pH - pH * i / nTicks;
            g.setColor(GRID); g.setStroke(new BasicStroke(1));
            g.drawLine(mL, y, mL + pW, y);
            double val = maxVal * i / nTicks;
            g.setColor(LABEL); g.setFont(TICK_FONT);
            String s = fmtNum(val);
            int sw = g.getFontMetrics().stringWidth(s);
            g.drawString(s, mL - sw - 8, y + 4);
        }
        // Rotated label
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setFont(LABEL_FONT); g2.setColor(LABEL);
        g2.rotate(-Math.PI / 2, 18, mT + pH / 2);
        int sw = g2.getFontMetrics().stringWidth(label);
        g2.drawString(label, 18 - sw / 2, mT + pH / 2 + 5);
        g2.dispose();
    }

    private static void drawXAxis(Graphics2D g, int mL, int mT, int pW, int pH,
                                    double maxVal, int nTicks, String label) {
        for (int i = 0; i <= nTicks; i++) {
            int x = mL + pW * i / nTicks;
            double val = maxVal * i / nTicks;
            drawCenteredString(g, fmtNum(val), x, mT + pH + 22, TICK_FONT, LABEL);
        }
        drawCenteredString(g, label, mL + pW / 2, mT + pH + 50, LABEL_FONT, LABEL);
    }

    private static void drawLegend(Graphics2D g, String[] names, Color[] colors, int x, int y) {
        for (int i = 0; i < names.length; i++) {
            int ly = y + i * 25;
            g.setColor(colors[i]);
            g.fillRoundRect(x, ly - 10, 16, 16, 4, 4);
            g.setColor(TEXT); g.setFont(LEGEND_FONT);
            g.drawString(names[i], x + 22, ly + 3);
        }
    }

    private static void drawCenteredString(Graphics2D g, String s, int x, int y, Font f, Color c) {
        g.setFont(f); g.setColor(c);
        int sw = g.getFontMetrics().stringWidth(s);
        g.drawString(s, x - sw / 2, y);
    }

    private static String fmtNum(double v) {
        if (v >= 10000) return String.format("%,.0f", v);
        if (v >= 100) return String.format("%.0f", v);
        if (v >= 1) return String.format("%.1f", v);
        return String.format("%.2f", v);
    }

    private static double max(double[] a) {
        double m = a[0]; for (double v : a) m = Math.max(m, v); return m;
    }

    private static void save(BufferedImage img, String path) throws IOException {
        File f = new File(path);
        f.getParentFile().mkdirs();
        ImageIO.write(img, "png", f);
    }
}
