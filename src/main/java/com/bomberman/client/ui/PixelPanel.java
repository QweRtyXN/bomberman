package com.bomberman.client.ui;

import javax.swing.*;
import java.awt.*;

/**
 * Crownfall obsidian-stone notched pixel-bevel container panel with optional
 * burnished gold corner rivets.
 */
public class PixelPanel extends JPanel {
    private Color fillColor;
    private Color bevelHi;
    private Color bevelLo;
    private Color outerColor = Theme.BEVEL_OUTER;
    private boolean goldCorners = false;

    public PixelPanel(Color fillColor) {
        this(fillColor, Theme.BEVEL_HI, Theme.BEVEL_LO, false);
    }

    public PixelPanel(Color fillColor, boolean sunken) {
        this(fillColor,
                sunken ? Theme.BEVEL_SUNKEN_HI : Theme.BEVEL_HI,
                sunken ? Theme.BEVEL_SUNKEN_LO : Theme.BEVEL_LO,
                false);
    }

    public PixelPanel(Color fillColor, Color bevelHi, Color bevelLo, boolean goldCorners) {
        this.fillColor = fillColor;
        this.bevelHi = bevelHi;
        this.bevelLo = bevelLo;
        this.goldCorners = goldCorners;
        setOpaque(false);
    }

    public PixelPanel withGoldCorners() {
        this.goldCorners = true;
        repaint();
        return this;
    }

    public void setPixelColors(Color fill, Color hi, Color lo) {
        this.fillColor = fill;
        this.bevelHi = hi;
        this.bevelLo = lo;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        int w = getWidth();
        int h = getHeight();
        if (w > 6 && h > 6) {
            drawNotchedBevel(g2, 0, 0, w, h, fillColor, bevelHi, bevelLo, outerColor, goldCorners);
        }
        g2.dispose();
        super.paintComponent(g);
    }

    public static void drawNotchedBevel(Graphics2D g2, int x, int y, int w, int h,
                                        Color fill, Color hi, Color lo, Color outer) {
        drawNotchedBevel(g2, x, y, w, h, fill, hi, lo, outer, false);
    }

    public static void drawNotchedBevel(Graphics2D g2, int x, int y, int w, int h,
                                        Color fill, Color hi, Color lo, Color outer, boolean goldCorners) {
        // Outer dark outline with 2px notched corners
        g2.setColor(outer);
        g2.fillRect(x + 2, y, w - 4, h);
        g2.fillRect(x, y + 2, w, h - 4);
        // Main body
        g2.setColor(fill);
        g2.fillRect(x + 2, y + 2, w - 4, h - 4);
        // Top & left 2px bevel highlight
        g2.setColor(hi);
        g2.fillRect(x + 2, y + 2, w - 6, 2);
        g2.fillRect(x + 2, y + 2, 2, h - 6);
        // Bottom & right 2px bevel shadow
        g2.setColor(lo);
        g2.fillRect(x + 4, y + h - 4, w - 6, 2);
        g2.fillRect(x + w - 4, y + 4, 2, h - 6);

        if (goldCorners) {
            int[][] corners = {
                    {x + 2, y + 2}, {x + w - 6, y + 2},
                    {x + 2, y + h - 6}, {x + w - 6, y + h - 6}
            };
            for (int[] c : corners) {
                g2.setColor(Theme.ACCENT_GOLD);
                g2.fillRect(c[0], c[1], 4, 4);
                g2.setColor(Theme.ACCENT_GOLD_HI);
                g2.fillRect(c[0], c[1], 2, 2);
            }
        }
    }
}
