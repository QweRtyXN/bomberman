package com.bomberman.client.ui;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import javax.swing.*;
import java.awt.*;
import java.util.HashSet;
import java.util.Set;

/**
 * Pure 2D pixel-art arena renderer (24x24 Spoon-style sprites using strictly fillRect,
 * integer scaling, antialiasing disabled) inside a Crownfall obsidian & gold frame.
 */
public class ArenaCanvas extends JPanel {
    private volatile WorldSnapshot snapshot;
    private volatile String overlayBanner = "";
    private volatile boolean spectatorMode = false;
    private volatile int localPlayerSlot = -1;
    private volatile String modeBadge = "1v1 PVP • 60 HZ";

    public ArenaCanvas() {
        setBackground(Theme.BG_INPUT);
        setDoubleBuffered(true);
        setFocusable(true);
        setPreferredSize(new Dimension(680, 560));
    }

    public void setSnapshot(WorldSnapshot snapshot) {
        this.snapshot = snapshot;
        repaint();
    }

    public void setOverlayBanner(String text) {
        this.overlayBanner = text == null ? "" : text;
        repaint();
    }

    public void setViewerInfo(boolean spectator, int localSlot, String badgeText) {
        this.spectatorMode = spectator;
        this.localPlayerSlot = localSlot;
        if (badgeText != null && !badgeText.isBlank()) {
            this.modeBadge = badgeText;
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

        int w = getWidth();
        int h = getHeight();

        // Outer Crownfall obsidian container with gold corner studs
        PixelPanel.drawNotchedBevel(g2, 0, 0, w, h, Theme.BG_INPUT,
                Theme.BEVEL_HI, Theme.BEVEL_LO, Theme.BEVEL_OUTER, true);

        int mapW = snapshot != null ? snapshot.mapWidth() : Constants.MAP_WIDTH;
        int mapH = snapshot != null ? snapshot.mapHeight() : Constants.MAP_HEIGHT;

        // Exact integer pixel scaling for 24x24 sprites (at 1080x740 -> scale=2 -> 48x48px tiles!)
        int pad = 16;
        int scale = Math.max(1, Math.min(
                (w - pad * 2) / (mapW * PixelSprites.SPRITE_SIZE),
                (h - pad * 2) / (mapH * PixelSprites.SPRITE_SIZE)));
        int tile = scale * PixelSprites.SPRITE_SIZE;
        int boardW = tile * mapW;
        int boardH = tile * mapH;
        int ox = (w - boardW) / 2;
        int oy = (h - boardH) / 2;

        // Burnished gold frame around the stone temple board
        g2.setColor(Theme.BEVEL_OUTER);
        g2.fillRect(ox - 6, oy - 6, boardW + 12, boardH + 12);
        g2.setColor(Theme.ACCENT_GOLD_BTN);
        g2.drawRect(ox - 4, oy - 4, boardW + 7, boardH + 7);
        g2.drawRect(ox - 3, oy - 3, boardW + 5, boardH + 5);

        if (snapshot == null) {
            drawEmptyGrid(g2, ox, oy, scale, mapW, mapH);
            drawCenteredBanner(g2, ox, oy, boardW, boardH,
                    overlayBanner.isEmpty() ? "ОЖИДАНИЕ НАЧАЛА МАТЧА..." : overlayBanner);
            g2.dispose();
            return;
        }

        // 1. Temple Flagstone Floor, Skywrath Pillars (SOLID), and Wooden Crates (SOFT)
        for (int y = 0; y < mapH; y++) {
            for (int x = 0; x < mapW; x++) {
                int px = ox + x * tile;
                int py = oy + y * tile;
                TileType t = snapshot.tileAt(x, y);
                if (t == TileType.SOLID) {
                    PixelSprites.drawSolid(g2, px, py, scale);
                } else {
                    boolean aboveSolid = (y > 0 && snapshot.tileAt(x, y - 1) == TileType.SOLID);
                    PixelSprites.drawFloor(g2, px, py, scale, x, y, aboveSolid);
                    if (t == TileType.SOFT) {
                        PixelSprites.drawSoftBrick(g2, px, py, scale);
                    }
                }
            }
        }

        // 2. Dota-Style Gold-Framed Item Power-Ups (+B Mine, +R Fire, +S Boots of Speed)
        for (BonusState bn : snapshot.bonuses()) {
            PixelSprites.drawBonus(g2, ox + bn.gridX() * tile, oy + bn.gridY() * tile, scale, bn.type());
        }

        // 3. Techies Spiked Proximity Mines with 2-frame spark & fuse bar
        boolean altSpark = ((System.currentTimeMillis() / 160L) % 2L) == 1L;
        for (BombState b : snapshot.bombs()) {
            int bpx = ox + b.gridX() * tile;
            int bpy = oy + b.gridY() * tile;
            PixelSprites.drawBomb(g2, bpx, bpy, scale, b.ownerSlot(), altSpark);

            float ratio = Math.max(0f, Math.min(1f, b.fuseLeftMs() / (float) Constants.BOMB_FUSE_MS));
            int barX = bpx + 5;
            int barY = bpy + tile - 7;
            int barW = tile - 10;
            g2.setColor(Theme.BEVEL_OUTER);
            g2.fillRect(barX - 1, barY - 1, barW + 2, 5);
            g2.setColor(new Color(0x212530));
            g2.fillRect(barX, barY, barW, 3);
            int fillW = Math.round(barW * ratio);
            g2.setColor(ratio < 0.35f ? Theme.ACCENT_RED_HI : Theme.ACCENT_GOLD);
            g2.fillRect(barX, barY, fillW, 3);
        }

        // 4. Directional Cross Explosion Flames
        Set<Integer> flameCoords = new HashSet<>();
        for (FlameState f : snapshot.flames()) {
            flameCoords.add(f.gridY() * mapW + f.gridX());
        }
        for (FlameState f : snapshot.flames()) {
            int fx = f.gridX();
            int fy = f.gridY();
            boolean hasH = flameCoords.contains(fy * mapW + (fx - 1)) || flameCoords.contains(fy * mapW + (fx + 1));
            boolean hasV = flameCoords.contains((fy - 1) * mapW + fx) || flameCoords.contains((fy + 1) * mapW + fx);
            PixelSprites.drawFlame(g2, ox + fx * tile, oy + fy * tile, scale, hasH, hasV);
        }

        // 5. Spoon-in-Barrel Players (Radiant P1 & Dire P2)
        for (PlayerState p : snapshot.players()) {
            drawPlayerEntity(g2, ox, oy, tile, scale, p);
        }

        // 6. Top-left Crownfall Gold Mode / Spectator Pill
        String pillText = spectatorMode ? "SPECTATOR MODE" : ("BOMBERMAN • " + modeBadge);
        int pillW = Math.max(168, g2.getFontMetrics(Theme.pixelFont(8f)).stringWidth(pillText) + 20);
        Color pillBg = spectatorMode ? Theme.ACCENT_PURPLE_LO : new Color(0x2A1F12);
        Color pillHi = spectatorMode ? Theme.ACCENT_PURPLE_HI : Theme.ACCENT_GOLD;
        PixelPanel.drawNotchedBevel(g2, ox + 8, oy + 6, pillW, 24,
                pillBg, pillHi, Theme.BEVEL_OUTER, Theme.BEVEL_OUTER);
        g2.setFont(Theme.pixelFont(8f));
        g2.setColor(Theme.BEVEL_OUTER);
        g2.drawString(pillText, ox + 19, oy + 22);
        g2.setColor(spectatorMode ? Color.WHITE : Theme.ACCENT_GOLD_HI);
        g2.drawString(pillText, ox + 18, oy + 21);

        // 7. Sudden Death Warning Badge
        if (snapshot.suddenDeathActive()) {
            String sd = "SUDDEN DEATH!";
            int sdW = 166;
            int sdX = ox + (boardW - sdW) / 2;
            PixelPanel.drawNotchedBevel(g2, sdX, oy + 6, sdW, 24,
                    Theme.ACCENT_RED, Theme.ACCENT_RED_HI, Theme.ACCENT_RED_LO, Theme.BEVEL_OUTER);
            g2.setFont(Theme.pixelFont(9f));
            drawCenteredShadowText(g2, sd, ox + boardW / 2, oy + 22, Theme.ACCENT_GOLD_HI);
        }

        // 8. Center Overlay Banner
        if (!overlayBanner.isEmpty()) {
            drawCenteredBanner(g2, ox, oy, boardW, boardH, overlayBanner);
        }

        g2.dispose();
    }

    private void drawEmptyGrid(Graphics2D g2, int ox, int oy, int scale, int mapW, int mapH) {
        int tile = scale * PixelSprites.SPRITE_SIZE;
        for (int y = 0; y < mapH; y++) {
            for (int x = 0; x < mapW; x++) {
                int px = ox + x * tile;
                int py = oy + y * tile;
                boolean solid = (x == 0 || y == 0 || x == mapW - 1 || y == mapH - 1 || (x % 2 == 0 && y % 2 == 0));
                if (solid) {
                    PixelSprites.drawSolid(g2, px, py, scale);
                } else {
                    boolean aboveSolid = (y > 0) && (y - 1 == 0 || (x % 2 == 0 && (y - 1) % 2 == 0));
                    PixelSprites.drawFloor(g2, px, py, scale, x, y, aboveSolid);
                }
            }
        }
    }

    private void drawPlayerEntity(Graphics2D g2, int ox, int oy, int tile, int scale, PlayerState p) {
        int px = ox + Math.round((p.x() - 0.5f) * tile);
        int py = oy + Math.round((p.y() - 0.5f) * tile);

        if (!p.alive()) {
            Color col = (p.slot() == 0) ? Theme.ACCENT_GREEN_HI : Theme.ACCENT_RED_HI;
            int cx = px + tile / 2;
            int cy = py + tile / 2;
            int arm = Math.max(6, tile / 4);
            g2.setColor(Theme.BEVEL_OUTER);
            for (int i = -arm; i <= arm; i += 2) {
                g2.fillRect(cx + i - 1, cy + i - 1, 5, 5);
                g2.fillRect(cx + i - 1, cy - i - 1, 5, 5);
            }
            g2.setColor(col);
            for (int i = -arm; i <= arm; i += 2) {
                g2.fillRect(cx + i, cy + i, 3, 3);
                g2.fillRect(cx + i, cy - i, 3, 3);
            }
            return;
        }

        // Burnished gold pixel target brackets around the local player
        if (p.slot() == localPlayerSlot && !spectatorMode) {
            int br = Math.max(8, scale * 4);
            g2.setColor(Theme.ACCENT_GOLD);
            g2.fillRect(px - 2, py - 2, br, 2);
            g2.fillRect(px - 2, py - 2, 2, br);
            g2.fillRect(px + tile - br + 2, py - 2, br, 2);
            g2.fillRect(px + tile, py - 2, 2, br);
            g2.fillRect(px - 2, py + tile, br, 2);
            g2.fillRect(px - 2, py + tile - br + 2, 2, br);
            g2.fillRect(px + tile - br + 2, py + tile, br, 2);
            g2.fillRect(px + tile, py + tile - br + 2, 2, br);
        }

        PixelSprites.drawPlayer(g2, px, py, scale, p.slot(), p.facingDir());
    }

    private void drawCenteredBanner(Graphics2D g2, int ox, int oy, int bw, int bh, String text) {
        int h = 64;
        int y = oy + (bh - h) / 2;
        int x = ox + 16;
        int w = bw - 32;
        PixelPanel.drawNotchedBevel(g2, x, y, w, h,
                new Color(0x14161D), Theme.ACCENT_GOLD, Theme.ACCENT_GOLD_LO, Theme.BEVEL_OUTER, true);
        g2.setFont(Theme.monoFont(15f));
        drawCenteredShadowText(g2, text, ox + bw / 2, y + 38, Theme.ACCENT_GOLD_HI);
    }

    private void drawCenteredShadowText(Graphics2D g2, String text, int cx, int baselineY, Color fg) {
        FontMetrics fm = g2.getFontMetrics();
        int tx = cx - fm.stringWidth(text) / 2;
        g2.setColor(Theme.BEVEL_OUTER);
        g2.drawString(text, tx + 2, baselineY + 2);
        g2.setColor(fg);
        g2.drawString(text, tx, baselineY);
    }
}
