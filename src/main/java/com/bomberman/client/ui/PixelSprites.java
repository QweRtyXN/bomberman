package com.bomberman.client.ui;

import com.bomberman.shared.model.BonusType;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * Procedural 16x16 retro pixel-art sprite matrices rendered exclusively with
 * 2D Graphics2D.fillRect primitives (no external image assets, razor-sharp integer scaling).
 */
public final class PixelSprites {
    private PixelSprites() {}

    // --- 16x16 Indestructible Steel Pillar ---
    public static final String[] SOLID_SPRITE = {
            "OOOOOOOOOOOOOOOO",
            "OHHHHHHHHHHHHHMO",
            "OHRMMMMMMMMMMRDO",
            "OHMMMMMMMMMMMMDO",
            "OHMMHHHHHHHHMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMHMMMMMMDMMDO",
            "OHMMDDDDDDDDMMDO",
            "OHMMMMMMMMMMMMDO",
            "OHRMMMMMMMMMMRDO",
            "OMDDDDDDDDDDDDDO",
            "OOOOOOOOOOOOOOOO"
    };
    private static final Map<Character, Color> SOLID_PAL = Map.of(
            'O', new Color(0x141824),
            'H', new Color(0xCBD5E1),
            'M', new Color(0x7B8BA6),
            'D', new Color(0x475569),
            'R', new Color(0xE2E8F0)
    );

    // --- 16x16 Destructible Terracotta Brick ---
    public static final String[] SOFT_SPRITE = {
            "MMMMMMMMMMMMMMMM",
            "HHHHHHHMHHHHHHHM",
            "BBBBBBBMBBBBBBBM",
            "BBBBBBSMBBBBBBSM",
            "MMMMMMMSMMMMMMMS",
            "MMHHHHHHHMHHHHMM",
            "MMBBBBBBBMBBBBMM",
            "SSBBBBBBSMBBBBSS",
            "MMMMMMMMMMMMMMMM",
            "HHHHHHHMHHHHHHHM",
            "BBBBBBBMBBBBBBBM",
            "BBBBBBSMBBBBBBSM",
            "MMMMMMMMMMMMMMMM",
            "MMHHHHHHHMHHHHMM",
            "MMBBBBBBSMBBBBSS",
            "MMMMMMMMMMMMMMMM"
    };
    private static final Map<Character, Color> SOFT_PAL = Map.of(
            'M', new Color(0x3D1B0F),
            'H', new Color(0xEB8A54),
            'B', new Color(0xC95A2E),
            'S', new Color(0x8C3517)
    );

    // --- 16x16 Bomb (2 spark frames for lively retro fuse flicker) ---
    private static final String[] BOMB_FRAME_A = {
            "........YY......",
            ".......YAAY.....",
            "........FFY.....",
            ".......FF.......",
            ".....TTTTTT.....",
            "....OCCCCCCOO...",
            "...OCWWCCCCCCO..",
            "..OCCWWCCCCCCCO.",
            "..OCCCCCCCCCCDO.",
            "..OCCCCCCCCCCDO.",
            "..OCCCCCCCCCDDO.",
            "..OCCCCCCCCDDDO.",
            "...OCCCCCCDDDO..",
            "....OCCCCDDDO...",
            ".....OOOOOOO....",
            "....sssssssss..."
    };
    private static final String[] BOMB_FRAME_B = {
            ".......YAAY.....",
            "......YAYYYA....",
            ".......AFF......",
            ".......FF.......",
            ".....TTTTTT.....",
            "....OCCCCCCOO...",
            "...OCWWCCCCCCO..",
            "..OCCWWCCCCCCCO.",
            "..OCCCCCCCCCCDO.",
            "..OCCCCCCCCCCDO.",
            "..OCCCCCCCCCDDO.",
            "..OCCCCCCCCDDDO.",
            "...OCCCCCCDDDO..",
            "....OCCCCDDDO...",
            ".....OOOOOOO....",
            "....sssssssss..."
    };

    private static final Map<Character, Color> BOMB_PAL_P1 = createBombPalette(Theme.ACCENT_BLUE);
    private static final Map<Character, Color> BOMB_PAL_P2 = createBombPalette(Theme.ACCENT_RED);

    private static Map<Character, Color> createBombPalette(Color teamColor) {
        Map<Character, Color> m = new HashMap<>();
        m.put('O', new Color(0x0A0C12));
        m.put('C', new Color(0x293044));
        m.put('D', new Color(0x171B28));
        m.put('W', new Color(0xF8FAFC));
        m.put('T', teamColor);
        m.put('F', new Color(0xE2B07E));
        m.put('A', Theme.ACCENT_ORANGE);
        m.put('Y', new Color(0xFFF275));
        m.put('s', new Color(0x19481E));
        return m;
    }

    // --- 16x16 Bomberman Character (4 facing directions: 0=UP, 1=DOWN, 2=LEFT, 3=RIGHT) ---
    private static final String[] PLAYER_DOWN = {
            "......TTTT......",
            "......TTTT......",
            "....OOOOOOOO....",
            "...OWWWWWWWWO...",
            "..OWWPPPPPPWWO..",
            "..OWPPEPPEPPWO..",
            "..OWPPEPPEPPWO..",
            "..OWWPPPPPPWWO..",
            "...OOOOOOOOOO...",
            "...OTTTTTTTTO...",
            "..OTTTGGGGTTTO..",
            "..OWOTTTTTTOWO..",
            "...OOTTTTTTOO...",
            "....OOTTTTOO....",
            "...OOBB..BBOO...",
            "...ssssssssss..."
    };
    private static final String[] PLAYER_UP = {
            "......TTTT......",
            "......TTTT......",
            "....OOOOOOOO....",
            "...OWWWWWWWWO...",
            "..OWWWWWWWWWWO..",
            "..OWWWWWWWWWWO..",
            "..OWWWWWWWWWWO..",
            "..OWWWWWWWWWWO..",
            "...OOOOOOOOOO...",
            "...OTTTTTTTTO...",
            "..OTTTTTTTTTTO..",
            "..OWOTTTTTTOWO..",
            "...OOTTTTTTOO...",
            "....OOTTTTOO....",
            "...OOBB..BBOO...",
            "...ssssssssss..."
    };
    private static final String[] PLAYER_LEFT = {
            "......TTTT......",
            "......TTTT......",
            "....OOOOOOOO....",
            "...OWWWWWWWWO...",
            "..OWPPPPPPWWWO..",
            "..OPEPPEPPWWWO..",
            "..OPEPPEPPWWWO..",
            "..OWPPPPPPWWWO..",
            "...OOOOOOOOOO...",
            "...OTTTTTTTTO...",
            "..OOGGGTTTTTTO..",
            "..OWOTTTTTTOWO..",
            "...OOTTTTTTOO...",
            "....OOTTTTOO....",
            "...OOBB..BBOO...",
            "...ssssssssss..."
    };
    private static final String[] PLAYER_RIGHT = {
            "......TTTT......",
            "......TTTT......",
            "....OOOOOOOO....",
            "...OWWWWWWWWO...",
            "..OWWWPPPPPPWO..",
            "..OWWWPPEPPEPO..",
            "..OWWWPPEPPEPO..",
            "..OWWWPPPPPPWO..",
            "...OOOOOOOOOO...",
            "...OTTTTTTTTO...",
            "..OTTTTTTGGOO...",
            "..OWOTTTTTTOWO..",
            "...OOTTTTTTOO...",
            "....OOTTTTOO....",
            "...OOBB..BBOO...",
            "...ssssssssss..."
    };

    private static final Map<Character, Color> PLAYER_PAL_P1 = createPlayerPalette(Theme.ACCENT_BLUE);
    private static final Map<Character, Color> PLAYER_PAL_P2 = createPlayerPalette(Theme.ACCENT_RED);

    private static Map<Character, Color> createPlayerPalette(Color teamColor) {
        Map<Character, Color> m = new HashMap<>();
        m.put('O', new Color(0x0D101B));
        m.put('W', Color.WHITE);
        m.put('P', new Color(0xFFD4B2));
        m.put('E', new Color(0x141824));
        m.put('T', teamColor);
        m.put('G', Theme.ACCENT_GOLD);
        m.put('B', new Color(0x1E293B));
        m.put('s', new Color(0x18461C));
        return m;
    }

    // --- 16x16 Cross Explosion Flames (Center, Horizontal, Vertical) ---
    private static final String[] FLAME_CENTER = {
            "......RRRR......",
            ".....ROOOOR.....",
            "....ROYYYYOR....",
            "....OYYWWYYO....",
            "..RROYYWWYYORR..",
            ".ROOYYWWWWYYOOR.",
            "ROYYYWWWWWWYYYOR",
            "ROYYWWWWWWWWYYOR",
            "ROYYWWWWWWWWYYOR",
            "ROYYYWWWWWWYYYOR",
            ".ROOYYWWWWYYOOR.",
            "..RROYYWWYYORR..",
            "....OYYWWYYO....",
            "....ROYYYYOR....",
            ".....ROOOOR.....",
            "......RRRR......"
    };
    private static final String[] FLAME_H = {
            "................",
            "................",
            "RRRRRRRRRRRRRRRR",
            "OOOOOOOOOOOOOOOO",
            "OYYYYYYYYYYYYYYO",
            "YYYYWWWWWWWWYYYY",
            "YYWWWWWWWWWWWWYY",
            "YWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWY",
            "YYWWWWWWWWWWWWYY",
            "YYYYWWWWWWWWYYYY",
            "OYYYYYYYYYYYYYYO",
            "OOOOOOOOOOOOOOOO",
            "RRRRRRRRRRRRRRRR",
            "................",
            "................"
    };
    private static final String[] FLAME_V = transpose(FLAME_H);

    private static final Map<Character, Color> FLAME_PAL = Map.of(
            'R', new Color(0xD92626),
            'O', new Color(0xFF7A1A),
            'Y', new Color(0xFFE047),
            'W', new Color(0xFFFBE6)
    );

    // --- 16x16 Arcade Power-Up Tiles ---
    private static final String[] BONUS_BOMB_SPRITE = {
            "..OOOOOOOOOOOO..",
            ".OCCCCCCCCCCCCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCW....YY..WCO.",
            ".OCW...YAA..WCO.",
            ".OCW..TTTT..WCO.",
            ".OCW.OCCCCO.WCO.",
            ".OCW.OCWWCO.WCO.",
            ".OCW.OCCCCO.WCO.",
            ".OCW.OCCCCO.WCO.",
            ".OCW..OOOO..WCO.",
            ".OCW........WCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCCCCCCCCCCCCO.",
            "..OOOOOOOOOOOO..",
            "................"
    };
    private static final String[] BONUS_FIRE_SPRITE = {
            "..OOOOOOOOOOOO..",
            ".OCCCCCCCCCCCCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCW....R...WCO.",
            ".OCW...RAR..WCO.",
            ".OCW..RAYYR.WCO.",
            ".OCW..AYYYA.WCO.",
            ".OCW.RAYWYARWCO.",
            ".OCW.RAWYWARWCO.",
            ".OCW..AYYYA.WCO.",
            ".OCW...RRR..WCO.",
            ".OCW........WCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCCCCCCCCCCCCO.",
            "..OOOOOOOOOOOO..",
            "................"
    };
    private static final String[] BONUS_SPEED_SPRITE = {
            "..OOOOOOOOOOOO..",
            ".OCCCCCCCCCCCCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCW.....YY.WCO.",
            ".OCW....YY..WCO.",
            ".OCW...YYY..WCO.",
            ".OCW..YYYYY.WCO.",
            ".OCW.....YY.WCO.",
            ".OCW....YY..WCO.",
            ".OCW...YY...WCO.",
            ".OCW..YY....WCO.",
            ".OCW........WCO.",
            ".OCWWWWWWWWWWCO.",
            ".OCCCCCCCCCCCCO.",
            "..OOOOOOOOOOOO..",
            "................"
    };

    private static final Map<Character, Color> BONUS_BOMB_PAL = Map.of(
            'O', new Color(0x090B14),
            'C', Theme.ACCENT_CYAN,
            'W', new Color(0xE0F9FF),
            'T', Theme.ACCENT_BLUE,
            'A', Theme.ACCENT_ORANGE,
            'Y', Theme.ACCENT_GOLD
    );
    private static final Map<Character, Color> BONUS_FIRE_PAL = Map.of(
            'O', new Color(0x090B14),
            'C', Theme.ACCENT_ORANGE,
            'W', new Color(0xFFF1E6),
            'R', new Color(0xE11D48),
            'A', new Color(0xFF7A1A),
            'Y', Theme.ACCENT_GOLD
    );
    private static final Map<Character, Color> BONUS_SPEED_PAL = Map.of(
            'O', new Color(0x090B14),
            'C', Theme.ACCENT_GREEN,
            'W', new Color(0xE6FFF0),
            'Y', Theme.ACCENT_GOLD
    );

    // Grass colors
    private static final Color GRASS_LIGHT = new Color(0x2F7D33);
    private static final Color GRASS_DARK = new Color(0x29702E);
    private static final Color GRASS_TUFT_HI = new Color(0x3B9640);
    private static final Color GRASS_TUFT_LO = new Color(0x225E26);
    private static final Color WALL_SHADOW = new Color(0x1C4F20);

    private static String[] transpose(String[] m) {
        String[] out = new String[16];
        for (int r = 0; r < 16; r++) {
            StringBuilder sb = new StringBuilder(16);
            for (int c = 0; c < 16; c++) {
                sb.append(m[c].charAt(r));
            }
            out[r] = sb.toString();
        }
        return out;
    }

    public static void drawMatrix(Graphics2D g2, int ox, int oy, int scale, String[] rows,
                                  Map<Character, Color> palette) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                Color col = palette.get(row.charAt(c));
                if (col != null) {
                    g2.setColor(col);
                    g2.fillRect(ox + c * scale, oy + r * scale, scale, scale);
                }
            }
        }
    }

    public static void drawSolid(Graphics2D g2, int px, int py, int scale) {
        drawMatrix(g2, px, py, scale, SOLID_SPRITE, SOLID_PAL);
    }

    public static void drawSoftBrick(Graphics2D g2, int px, int py, int scale) {
        drawMatrix(g2, px, py, scale, SOFT_SPRITE, SOFT_PAL);
    }

    public static void drawGrass(Graphics2D g2, int px, int py, int scale, int gx, int gy, boolean aboveSolid) {
        int tile = scale * 16;
        g2.setColor(((gx + gy) % 2 == 0) ? GRASS_LIGHT : GRASS_DARK);
        g2.fillRect(px, py, tile, tile);

        if ((gx * 7 + gy * 13) % 3 == 0) {
            g2.setColor(GRASS_TUFT_HI);
            g2.fillRect(px + 3 * scale, py + 11 * scale, scale, scale);
            g2.fillRect(px + 4 * scale, py + 10 * scale, scale, scale);
        }
        if ((gx * 11 + gy * 5) % 4 == 0) {
            g2.setColor(GRASS_TUFT_LO);
            g2.fillRect(px + 11 * scale, py + 5 * scale, scale, scale);
        }
        if (aboveSolid) {
            g2.setColor(WALL_SHADOW);
            g2.fillRect(px, py, tile, 2 * scale);
        }
    }

    public static void drawPlayer(Graphics2D g2, int px, int py, int scale, int slot, int facingDir) {
        String[] sprite = switch (facingDir) {
            case 0 -> PLAYER_UP;
            case 2 -> PLAYER_LEFT;
            case 3 -> PLAYER_RIGHT;
            default -> PLAYER_DOWN;
        };
        drawMatrix(g2, px, py, scale, sprite, slot == 0 ? PLAYER_PAL_P1 : PLAYER_PAL_P2);
    }

    public static void drawBomb(Graphics2D g2, int px, int py, int scale, int ownerSlot, boolean altSparkFrame) {
        drawMatrix(g2, px, py, scale, altSparkFrame ? BOMB_FRAME_B : BOMB_FRAME_A,
                ownerSlot == 0 ? BOMB_PAL_P1 : BOMB_PAL_P2);
    }

    public static void drawFlame(Graphics2D g2, int px, int py, int scale, boolean hasHoriz, boolean hasVert) {
        String[] sprite;
        if (hasHoriz && !hasVert) {
            sprite = FLAME_H;
        } else if (hasVert && !hasHoriz) {
            sprite = FLAME_V;
        } else {
            sprite = FLAME_CENTER;
        }
        drawMatrix(g2, px, py, scale, sprite, FLAME_PAL);
    }

    public static void drawBonus(Graphics2D g2, int px, int py, int scale, BonusType type) {
        switch (type) {
            case EXTRA_BOMB -> drawMatrix(g2, px, py, scale, BONUS_BOMB_SPRITE, BONUS_BOMB_PAL);
            case BLAST_RADIUS -> drawMatrix(g2, px, py, scale, BONUS_FIRE_SPRITE, BONUS_FIRE_PAL);
            case SPEED_UP -> drawMatrix(g2, px, py, scale, BONUS_SPEED_SPRITE, BONUS_SPEED_PAL);
        }
    }

    public static ImageIcon createPlayerIcon(int slot, int scale) {
        int size = 16 * scale;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        Map<Character, Color> pal = new HashMap<>(slot == 0 ? PLAYER_PAL_P1 : PLAYER_PAL_P2);
        pal.remove('s'); // Transparent background under HUD portrait
        drawMatrix(g2, 0, 0, scale, PLAYER_DOWN, pal);
        g2.dispose();
        return new ImageIcon(img);
    }

    public static void drawPixelLed(Graphics2D g2, int x, int y, Color col) {
        g2.setColor(new Color(0x06080F));
        g2.fillRect(x - 1, y - 1, 12, 12);
        g2.setColor(col);
        g2.fillRect(x, y, 10, 10);
        g2.setColor(col.brighter().brighter());
        g2.fillRect(x + 2, y + 2, 3, 3);
    }
}
