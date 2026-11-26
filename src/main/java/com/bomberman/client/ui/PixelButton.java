package com.bomberman.client.ui;

import javax.swing.*;
import java.awt.*;

/**
 * Chunky retro 16-bit arcade button with stepped pixel bevel, 3D bottom lip,
 * hover brighten, pressed sink-down animation, and 2px pixel text drop shadow.
 */
public class PixelButton extends JButton {
    private Color baseBg;
    private Color bevelHi;
    private Color bevelLo;

    public PixelButton(String text, Color baseBg, Color bevelHi, Color bevelLo, Font font) {
        super(text);
        this.baseBg = baseBg;
        this.bevelHi = bevelHi;
        this.bevelLo = bevelLo;
        setFont(font);
        setForeground(Color.WHITE);
        setFocusPainted(false);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(9, 14, 11, 14));
    }

    public void setPalette(Color bg, Color hi, Color lo) {
        this.baseBg = bg;
        this.bevelHi = hi;
        this.bevelLo = lo;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

        int w = getWidth();
        int h = getHeight();
        boolean pressed = getModel().isArmed() && getModel().isPressed();
        boolean hover = getModel().isRollover();

        Color fill = baseBg;
        Color hi = bevelHi;
        Color lo = bevelLo;
        if (!isEnabled()) {
            fill = Theme.BG_CARD;
            hi = Theme.BORDER;
            lo = Theme.BEVEL_LO;
        } else if (pressed) {
            fill = baseBg.darker();
            hi = bevelLo;
            lo = bevelHi;
        } else if (hover) {
            fill = blend(baseBg, Color.WHITE, 0.14f);
        }

        PixelPanel.drawNotchedBevel(g2, 0, 0, w, h, fill, hi, lo, Theme.BEVEL_OUTER);
        if (!pressed) {
            // Extra 3D bottom arcade lip
            g2.setColor(lo);
            g2.fillRect(2, h - 6, w - 4, 4);
        }

        // Centered text with crisp 2px pixel drop shadow
        String label = getText();
        if (label != null && !label.isEmpty()) {
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(label);
            int tx = (w - tw) / 2;
            int ty = (h - fm.getHeight()) / 2 + fm.getAscent() + (pressed ? 1 : -1);

            g2.setColor(Theme.BEVEL_OUTER);
            g2.drawString(label, tx + 2, ty + 2);
            g2.setColor(isEnabled() ? getForeground() : Theme.TEXT_MUTED);
            g2.drawString(label, tx, ty);
        }

        g2.dispose();
    }

    private static Color blend(Color a, Color b, float t) {
        int r = Math.min(255, Math.round(a.getRed() * (1 - t) + b.getRed() * t));
        int g = Math.min(255, Math.round(a.getGreen() * (1 - t) + b.getGreen() * t));
        int bl = Math.min(255, Math.round(a.getBlue() * (1 - t) + b.getBlue() * t));
        return new Color(r, g, bl);
    }
}
