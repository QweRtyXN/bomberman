package com.bomberman.client.ui;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import javax.swing.*;
import java.awt.*;

/**
 * Pure 2D primitive renderer (rectangles, circles, lines) displaying authoritative
 * WorldSnapshot frames received from the Bomberman server.
 */
public class ArenaCanvas extends JPanel {
    private volatile WorldSnapshot snapshot;
    private volatile String overlayBanner = "";
    private volatile boolean spectatorMode = false;
    private volatile int localPlayerSlot = -1;

    public ArenaCanvas() {
        setBackground(Theme.BG_DARK);
        setDoubleBuffered(true);
        setFocusable(true);
        setPreferredSize(new Dimension(650, 550));
    }

    public void setSnapshot(WorldSnapshot snapshot) {
        this.snapshot = snapshot;
        repaint();
    }

    public void setOverlayBanner(String text) {
        this.overlayBanner = text == null ? "" : text;
        repaint();
    }

    public void setViewerInfo(boolean spectator, int localSlot) {
        this.spectatorMode = spectator;
        this.localPlayerSlot = localSlot;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int mapW = snapshot != null ? snapshot.mapWidth() : Constants.MAP_WIDTH;
        int mapH = snapshot != null ? snapshot.mapHeight() : Constants.MAP_HEIGHT;

        int pad = 16;
        int tile = Math.max(18, Math.min((getWidth() - pad * 2) / mapW, (getHeight() - pad * 2) / mapH));
        int boardW = tile * mapW;
        int boardH = tile * mapH;
        int ox = (getWidth() - boardW) / 2;
        int oy = (getHeight() - boardH) / 2;

        // Board frame
        g2.setColor(new Color(14, 18, 26));
        g2.fillRect(ox - 4, oy - 4, boardW + 8, boardH + 8);
        g2.setColor(Theme.BORDER);
        g2.drawRect(ox - 4, oy - 4, boardW + 8, boardH + 8);

        if (snapshot == null) {
            drawEmptyGrid(g2, ox, oy, tile, mapW, mapH);
            drawCenteredBanner(g2, ox, oy, boardW, boardH,
                    overlayBanner.isEmpty() ? "Ожидание начала матча..." : overlayBanner);
            g2.dispose();
            return;
        }

        // 1. Floor and Walls
        for (int y = 0; y < mapH; y++) {
            for (int x = 0; x < mapW; x++) {
                int px = ox + x * tile;
                int py = oy + y * tile;
                TileType t = snapshot.tileAt(x, y);

                if (t == TileType.SOLID) {
                    drawSolidBlock(g2, px, py, tile);
                } else {
                    g2.setColor(((x + y) % 2 == 0) ? new Color(34, 42, 56) : new Color(30, 37, 50));
                    g2.fillRect(px, py, tile, tile);
                    if (t == TileType.SOFT) {
                        drawSoftBrick(g2, px, py, tile);
                    }
                }
            }
        }

        // 2. Bonuses
        for (BonusState bn : snapshot.bonuses()) {
            drawBonus(g2, ox + bn.gridX() * tile, oy + bn.gridY() * tile, tile, bn.type());
        }

        // 3. Bombs (black circles with pulsing fuse & remaining timer bar)
        for (BombState b : snapshot.bombs()) {
            drawBomb(g2, ox + b.gridX() * tile, oy + b.gridY() * tile, tile, b);
        }

        // 4. Cross Explosion Flames
        for (FlameState f : snapshot.flames()) {
            drawFlame(g2, ox + f.gridX() * tile, oy + f.gridY() * tile, tile, f);
        }

        // 5. Players
        for (PlayerState p : snapshot.players()) {
            drawPlayer(g2, ox, oy, tile, p);
        }

        // 6. Badges & Banners
        if (snapshot.suddenDeathActive()) {
            g2.setColor(new Color(239, 68, 68, 210));
            g2.fillRect(ox + boardW / 2 - 90, oy + 6, 180, 22);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.FONT_BOLD);
            drawCenteredString(g2, "SUDDEN DEATH!", ox + boardW / 2, oy + 21);
        }

        if (spectatorMode) {
            g2.setColor(new Color(168, 85, 247, 220));
            g2.fillRect(ox + 8, oy + 6, 170, 22);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.FONT_BOLD);
            drawCenteredString(g2, "SPECTATOR MODE", ox + 93, oy + 21);
        }

        if (!overlayBanner.isEmpty()) {
            drawCenteredBanner(g2, ox, oy, boardW, boardH, overlayBanner);
        }

        g2.dispose();
    }

    private void drawEmptyGrid(Graphics2D g2, int ox, int oy, int tile, int mapW, int mapH) {
        for (int y = 0; y < mapH; y++) {
            for (int x = 0; x < mapW; x++) {
                int px = ox + x * tile;
                int py = oy + y * tile;
                boolean solid = (x == 0 || y == 0 || x == mapW - 1 || y == mapH - 1 || (x % 2 == 0 && y % 2 == 0));
                if (solid) {
                    drawSolidBlock(g2, px, py, tile);
                } else {
                    g2.setColor(((x + y) % 2 == 0) ? new Color(34, 42, 56) : new Color(30, 37, 50));
                    g2.fillRect(px, py, tile, tile);
                }
            }
        }
    }

    private void drawSolidBlock(Graphics2D g2, int px, int py, int tile) {
        g2.setColor(new Color(78, 88, 108));
        g2.fillRect(px, py, tile, tile);
        g2.setColor(new Color(108, 120, 144));
        g2.drawLine(px, py, px + tile - 1, py);
        g2.drawLine(px, py, px, py + tile - 1);
        g2.setColor(new Color(48, 55, 70));
        g2.drawLine(px, py + tile - 1, px + tile - 1, py + tile - 1);
        g2.drawLine(px + tile - 1, py, px + tile - 1, py + tile - 1);
        int inner = Math.max(4, tile / 6);
        g2.drawRect(px + inner, py + inner, tile - inner * 2, tile - inner * 2);
    }

    private void drawSoftBrick(Graphics2D g2, int px, int py, int tile) {
        g2.setColor(new Color(176, 94, 58));
        g2.fillRect(px + 1, py + 1, tile - 2, tile - 2);
        g2.setColor(new Color(122, 62, 36));
        g2.drawRect(px + 1, py + 1, tile - 3, tile - 3);
        int midY = py + tile / 2;
        g2.drawLine(px + 1, midY, px + tile - 2, midY);
        g2.drawLine(px + tile / 2, py + 1, px + tile / 2, midY);
        g2.drawLine(px + tile / 4, midY, px + tile / 4, py + tile - 2);
        g2.drawLine(px + (3 * tile) / 4, midY, px + (3 * tile) / 4, py + tile - 2);
    }

    private void drawBonus(Graphics2D g2, int px, int py, int tile, BonusType type) {
        int m = Math.max(4, tile / 6);
        Color bg = switch (type) {
            case EXTRA_BOMB -> new Color(14, 165, 233);
            case BLAST_RADIUS -> new Color(249, 115, 22);
            case SPEED_UP -> new Color(34, 197, 94);
        };
        String label = switch (type) {
            case EXTRA_BOMB -> "+B";
            case BLAST_RADIUS -> "+R";
            case SPEED_UP -> "+S";
        };
        g2.setColor(bg);
        g2.fillOval(px + m, py + m, tile - m * 2, tile - m * 2);
        g2.setColor(Color.WHITE);
        g2.drawOval(px + m, py + m, tile - m * 2, tile - m * 2);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(10, tile / 3)));
        drawCenteredString(g2, label, px + tile / 2, py + tile / 2 + 4);
    }

    private void drawBomb(Graphics2D g2, int px, int py, int tile, BombState b) {
        float ratio = Math.max(0f, Math.min(1f, b.fuseLeftMs() / (float) Constants.BOMB_FUSE_MS));
        double pulse = Math.sin((1.0 - ratio) * 20.0) * (tile * 0.05);
        int diam = (int) (tile * 0.66 + pulse);
        int bx = px + (tile - diam) / 2;
        int by = py + (tile - diam) / 2 + 2;

        // Bomb body
        g2.setColor(new Color(18, 20, 28));
        g2.fillOval(bx, by, diam, diam);
        g2.setColor(b.ownerSlot() == 0 ? Theme.ACCENT_BLUE : Theme.ACCENT_RED);
        g2.setStroke(new BasicStroke(2f));
        g2.drawOval(bx, by, diam, diam);
        g2.setStroke(new BasicStroke(1f));

        // Fuse wire + spark
        int cx = px + tile / 2;
        g2.setColor(Theme.ACCENT_GOLD);
        g2.drawLine(cx, by, cx + 4, by - 5);
        g2.setColor(ratio < 0.35f ? Theme.ACCENT_RED : Theme.ACCENT_ORANGE);
        g2.fillOval(cx + 2, by - 8, 6, 6);

        // Countdown bar under bomb
        int barW = tile - 8;
        int filled = (int) (barW * ratio);
        g2.setColor(new Color(40, 40, 50));
        g2.fillRect(px + 4, py + tile - 6, barW, 4);
        g2.setColor(ratio < 0.35f ? Theme.ACCENT_RED : Theme.ACCENT_GOLD);
        g2.fillRect(px + 4, py + tile - 6, filled, 4);
    }

    private void drawFlame(Graphics2D g2, int px, int py, int tile, FlameState f) {
        float alpha = Math.max(0.35f, Math.min(1f, f.ttlMs() / (float) Constants.FLAME_DURATION_MS));
        g2.setColor(new Color(249, 115, 22, (int) (220 * alpha)));
        g2.fillRect(px + 2, py + 2, tile - 4, tile - 4);
        int m = Math.max(4, tile / 5);
        g2.setColor(new Color(253, 224, 71, (int) (240 * alpha)));
        g2.fillRect(px + m, py + m, tile - m * 2, tile - m * 2);
        int c = Math.max(6, tile / 3);
        g2.setColor(new Color(255, 255, 255, (int) (220 * alpha)));
        g2.fillOval(px + c, py + c, tile - c * 2, tile - c * 2);
    }

    private void drawPlayer(Graphics2D g2, int ox, int oy, int tile, PlayerState p) {
        int cx = ox + Math.round(p.x() * tile);
        int cy = oy + Math.round(p.y() * tile);
        int diam = Math.round(Constants.PLAYER_HITBOX_SIZE * tile);
        int r = diam / 2;

        Color primary = (p.slot() == 0) ? Theme.ACCENT_BLUE : Theme.ACCENT_RED;

        if (!p.alive()) {
            g2.setColor(new Color(primary.getRed(), primary.getGreen(), primary.getBlue(), 110));
            g2.setStroke(new BasicStroke(3f));
            g2.drawLine(cx - r / 2, cy - r / 2, cx + r / 2, cy + r / 2);
            g2.drawLine(cx + r / 2, cy - r / 2, cx - r / 2, cy + r / 2);
            g2.setStroke(new BasicStroke(1f));
            return;
        }

        // Highlight ring for local player
        if (p.slot() == localPlayerSlot && !spectatorMode) {
            g2.setColor(new Color(250, 204, 21, 160));
            g2.setStroke(new BasicStroke(2f));
            g2.drawOval(cx - r - 3, cy - r - 3, diam + 6, diam + 6);
            g2.setStroke(new BasicStroke(1f));
        }

        g2.setColor(primary);
        g2.fillOval(cx - r, cy - r, diam, diam);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2f));
        g2.drawOval(cx - r, cy - r, diam, diam);
        g2.setStroke(new BasicStroke(1f));

        // Direction indicator eyes
        int ex = 0, ey = 0;
        switch (p.facingDir()) {
            case 0 -> ey = -r / 3;
            case 1 -> ey = r / 3;
            case 2 -> ex = -r / 3;
            default -> ex = r / 3;
        }
        g2.setColor(Color.WHITE);
        g2.fillOval(cx + ex - 4, cy + ey - 4, 8, 8);
        g2.setColor(Color.BLACK);
        g2.fillOval(cx + ex - 2, cy + ey - 2, 4, 4);
    }

    private void drawCenteredBanner(Graphics2D g2, int ox, int oy, int bw, int bh, String text) {
        g2.setColor(new Color(12, 16, 24, 195));
        int h = 58;
        int y = oy + (bh - h) / 2;
        g2.fillRect(ox + 20, y, bw - 40, h);
        g2.setColor(Theme.ACCENT_ORANGE);
        g2.drawRect(ox + 20, y, bw - 40, h);
        g2.setColor(Theme.TEXT_PRIMARY);
        g2.setFont(Theme.FONT_SUBTITLE);
        drawCenteredString(g2, text, ox + bw / 2, y + 34);
    }

    private void drawCenteredString(Graphics2D g2, String text, int cx, int baselineY) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, cx - fm.stringWidth(text) / 2, baselineY);
    }
}
