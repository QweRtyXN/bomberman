package com.bomberman.client.ui;

import com.bomberman.shared.model.BonusType;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * Procedural 24x24 Dota 2 Spoon Man style pixel-art sprites rendered exclusively
 * with Graphics2D.fillRect primitives (integer pixel scaling, zero external image assets):
 * - Spoon goblin-in-a-barrel characters (Radiant P1 & Dire P2, 4 facing directions)
 * - Techies spiked Proximity Mines (2 animated spark frames)
 * - Crownfall Skywrath stone pillars (SOLID) & wooden X-braced crates (SOFT)
 * - Dota 2 pixel power-ups: Extra Mine (+B), Blast Flame (+R), Boots of Speed (+S)
 * - Fiery cross explosions & mossy temple flagstones
 */
public final class PixelSprites {
    private PixelSprites() {}

    public static final int SPRITE_SIZE = 24;

    // --- 24x24 Spoon Goblin-in-Barrel (4 directions) ---
    private static final String[] SPOON_DOWN = {
            ".........OOOOOO.........",
            "........OGGGGGGO........",
            ".....OOOOLLLLLLOOOO.....",
            "....OLLLLLLLLLLLLLLO....",
            "...OLBBBBBBBBBBBBBBLO...",
            "..OOIIIIIIIIIIIIIIIIOO..",
            ".OGGOOOOOOOOOOOOOOOOGGO.",
            ".OGKODDDYYYYDDYYYYDDOKGO",
            "..OOODDDYWWYDDYWWYDDOOO.",
            "...OODDDYYYYDDYYYYDDOO..",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBTTBBBBBBBBTTBBOO..",
            "..OOBBTTBBBBBBBBTTBBOO..",
            ".OGOBBTTBBBBBBBBTTBBOGO.",
            ".OGOBBBBTTTTTTTTBBBBOGO.",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBBBBBBBBBBBBBBBOO..",
            "...OOBBBBBBBBBBBBBBOO...",
            "....OOOFFOO..OOFFOOO....",
            ".....OOFFOO..OOFFOO.....",
            ".....OOOOOO..OOOOOO.....",
            "....ssssssssssssssss...."
    };

    private static final String[] SPOON_RIGHT = {
            ".........OOOOOO.........",
            "........OGGGGGGO........",
            ".....OOOOLLLLLLOOOO.....",
            "....OLLLLLLLLLLLLLLO....",
            "...OLBBBBBBBBBBBBBBLO...",
            "..OOIIIIIIIIIIIIIIIIOO..",
            ".OGGOOOOOOOOOOOOOOOOGGO.",
            ".OGKOOOOODDDYYYYDDYYKGO.",
            "..OOOOOOODDDYWWYDDYWO...",
            "...OOOOOODDDYYYYDDYYO...",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBBBTTBBBBBBTTBBOO..",
            "..OOBBBBTTBBBBBBTTBBOO..",
            ".OGOBBBBTTBBBBBBTTBBOGO.",
            ".OGOBBBBBBTTTTTTTBBBOGO.",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBBBBBBBBBBBBBBBOO..",
            "...OOBBBBBBBBBBBBBBOO...",
            "....OOOFFOO..OOFFOOO....",
            ".....OOFFOO..OOFFOO.....",
            ".....OOOOOO..OOOOOO.....",
            "....ssssssssssssssss...."
    };

    private static final String[] SPOON_LEFT = mirrorHorizontal(SPOON_RIGHT);

    private static final String[] SPOON_UP = {
            ".........OOOOOO.........",
            "........OGGGGGGO........",
            ".....OOOOLLLLLLOOOO.....",
            "....OLLLLLLLLLLLLLLO....",
            "...OLBBBBBBBBBBBBBBLO...",
            "..OOIIIIIIIIIIIIIIIIOO..",
            ".OGGOLLLLLLLLLLLLLLOGGO.",
            ".OGKOBBBBBBBBBBBBBBOKGO.",
            "..OOBBBBBBBBBBBBBBBBOO..",
            "...OOBBBBBBBBBBBBBBOO...",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBBBTTTTTTTTBBBBOO..",
            "..OOBBBBTGGGGGGTBBBBOO..",
            ".OGOBBBBTGGGGGGTBBBBOGO.",
            ".OGOBBBBTTTTTTTTBBBBOGO.",
            "..OOIIIIIIIIIIIIIIIIOO..",
            "..OIIRIIIIIIIIIIIIRIIO..",
            "..OOBBBBBBBBBBBBBBBBOO..",
            "...OOBBBBBBBBBBBBBBOO...",
            "....OOOFFOO..OOFFOOO....",
            ".....OOFFOO..OOFFOO.....",
            ".....OOOOOO..OOOOOO.....",
            "....ssssssssssssssss...."
    };

    private static final Map<Character, Color> SPOON_PAL_P1 = createSpoonPalette(0);
    private static final Map<Character, Color> SPOON_PAL_P2 = createSpoonPalette(1);

    private static Map<Character, Color> createSpoonPalette(int slot) {
        Map<Character, Color> m = new HashMap<>();
        if (slot == 0) {
            // Radiant Spoon: warm oak barrel, cyan/teal warband, bright green goblin ears, golden eyes
            m.put('O', new Color(0x0B0C10));
            m.put('L', new Color(0xC98C4E));
            m.put('B', new Color(0x9A602E));
            m.put('I', new Color(0x4B5568));
            m.put('R', new Color(0xCBD5E1));
            m.put('G', new Color(0x56B847));
            m.put('K', new Color(0x2E7025));
            m.put('D', new Color(0x151118));
            m.put('Y', new Color(0xFFD84D));
            m.put('W', Color.WHITE);
            m.put('T', new Color(0x29B6F6));
            m.put('F', new Color(0x3C2B1E));
            m.put('s', new Color(0x1A1F1D));
        } else {
            // Dire Spoon: charred dark oak barrel, crimson warband, fiery Dire eyes
            m.put('O', new Color(0x0B0C10));
            m.put('L', new Color(0x8B5738));
            m.put('B', new Color(0x633822));
            m.put('I', new Color(0x383D4C));
            m.put('R', new Color(0x94A3B8));
            m.put('G', new Color(0x7C9938));
            m.put('K', new Color(0x45591C));
            m.put('D', new Color(0x120B0E));
            m.put('Y', new Color(0xFF5E3A));
            m.put('W', new Color(0xFFF59D));
            m.put('T', new Color(0xE53935));
            m.put('F', new Color(0x241914));
            m.put('s', new Color(0x1A1F1D));
        }
        return m;
    }

    // --- 24x24 Skywrath Temple Stone Pillar (SOLID) ---
    public static final String[] SOLID_SPRITE = {
            "OOOOOOOOOOOOOOOOOOOOOOOO",
            "OHHHHHHHHHHHHHHHHHHHHHMO",
            "OHGGSSSSSSSSSSSSSSSSGGDO",
            "OHGMHHHHHHHHHHHHHHHHMGDO",
            "OHSHSSSSSSSSSSSSSSSSDSDO",
            "OHSHSSMMMMMMMMMMMMSSDSDO",
            "OHSHSSMDDDDDDDDDDMSSDSDO",
            "OHSHSSMDSSSSSSSSDMSSDSDO",
            "OHSHSSMDSSGGGGSSDMSSDSDO",
            "OHSHSSMDSGMMMMGSDMSSDSDO",
            "OHSHSSMDSGMGGMGSDMSSDSDO",
            "OHSHSSMDSGMGGMGSDMSSDSDO",
            "OHSHSSMDSGMMMMGSDMSSDSDO",
            "OHSHSSMDSSGGGGSSDMSSDSDO",
            "OHSHSSMDSSSSSSSSDMSSDSDO",
            "OHSHSSMDDDDDDDDDDMSSDSDO",
            "OHSHSSMMMMMMMMMMMMSSDSDO",
            "OHSDDDDDDDDDDDDDDDDDDSDO",
            "OHGMDDDDDDDDDDDDDDDDMGDO",
            "OHGGSSSSSSSSSSSSSSSSGGDO",
            "OMDDDDDDDDDDDDDDDDDDDDDO",
            "ODDDDDDDDDDDDDDDDDDDDDDO",
            "ODDDDDDDDDDDDDDDDDDDDDDO",
            "OOOOOOOOOOOOOOOOOOOOOOOO"
    };
    private static final Map<Character, Color> SOLID_PAL = Map.of(
            'O', new Color(0x0E1016),
            'H', new Color(0x8E99AD),
            'S', new Color(0x5C6578),
            'M', new Color(0x454D5E),
            'D', new Color(0x2B313D),
            'G', new Color(0xD9A741)
    );

    // --- 24x24 Wooden X-Braced Supply Crate (SOFT) ---
    public static final String[] SOFT_SPRITE = {
            "OOOOOOOOOOOOOOOOOOOOOOOO",
            "OIILLLLLLLLLLLLLLLLLLIIO",
            "OIHBBBBBBBBBBBBBBBBBBHIO",
            "OILBDMMMMMMMMMMMMMMDBLIO",
            "OLBDMLLLLLLLLLLLLLLMDBLO",
            "OLBMLLBBBBBBBBBBBBLLBMLO",
            "OLBMLBBLLBBBBBBLLBBMLBLO",
            "OLBMLBBSLLBBBBLLSBMLBBLO",
            "OLBMLBBBSLLBBLLSBBMLBBLO",
            "OLBMLBBBBSLLLLSBBBMLBBLO",
            "OLBMLBBBBBSLLSBBBBMLBBLO",
            "OLBMLBBBBBSLLSBBBBMLBBLO",
            "OLBMLBBBBSLLLLSBBBMLBBLO",
            "OLBMLBBBSLLBBLLSBBMLBBLO",
            "OLBMLBBSLLBBBBLLSBMLBBLO",
            "OLBMLBBLLBBBBBBLLBBMLBLO",
            "OLBMLLBBBBBBBBBBBBLLBMLO",
            "OLBDMSSSSSSSSSSSSSSMDBLO",
            "OILBDMMMMMMMMMMMMMMDBLIO",
            "OIHSSSSSSSSSSSSSSSSSSHIO",
            "OIISSSSSSSSSSSSSSSSSSIIO",
            "ODDDDDDDDDDDDDDDDDDDDDDO",
            "ODDDDDDDDDDDDDDDDDDDDDDO",
            "OOOOOOOOOOOOOOOOOOOOOOOO"
    };
    private static final Map<Character, Color> SOFT_PAL = Map.of(
            'O', new Color(0x120A06),
            'L', new Color(0xD19152),
            'B', new Color(0xA66532),
            'S', new Color(0x73401D),
            'M', new Color(0x3B1E0D),
            'D', new Color(0x261207),
            'I', new Color(0x525B6B),
            'H', new Color(0x9AA5B8)
    );

    // --- 24x24 Techies Spiked Proximity Mines (2 animated spark frames) ---
    private static final String[] MINE_FRAME_A = {
            "............YY..........",
            "...........YAAY.........",
            "..........YAAFY.........",
            "............FF..........",
            "...........FF...........",
            ".........OIIIIO.........",
            "........OICCCICO........",
            "....OO..OOTTTTOO..OO....",
            "...OIIOOCCCCCCCCOOIIO...",
            "...OICCCWWCCCCCCCCICO...",
            "....OCCCWWCCCCCCCCDO....",
            "..OOICCCWCCCCCCCCCDIOO..",
            "..OICCCCCCTTTTCCCCCIDO..",
            "..OICCCCCTWWWWTTCCCIDO..",
            "..OOICCCCTWWWWTTCCIDOO..",
            "....OCCCCCCTTTTCCCCO....",
            "...OICCCCCCCCCCCCDDIO...",
            "...OIIOOCCCCCCCDOOIIO...",
            "....OO..OOCDDDDCO..OO...",
            "........OODDDDDO........",
            ".........OOOOOO.........",
            "......ssssssssssss......",
            ".....ssssssssssssss.....",
            "........................"
    };
    private static final String[] MINE_FRAME_B = {
            "..........YAAYY.........",
            ".........YAYYYAY........",
            "..........AAFFY.........",
            "...........YFF..........",
            "...........FF...........",
            ".........OIIIIO.........",
            "........OICCCICO........",
            "....OO..OOTTTTOO..OO....",
            "...OIIOOCCCCCCCCOOIIO...",
            "...OICCCWWCCCCCCCCICO...",
            "....OCCCWWCCCCCCCCDO....",
            "..OOICCCWCCCCCCCCCDIOO..",
            "..OICCCCCCTTTTCCCCCIDO..",
            "..OICCCCCTWWWWTTCCCIDO..",
            "..OOICCCCTWWWWTTCCIDOO..",
            "....OCCCCCCTTTTCCCCO....",
            "...OICCCCCCCCCCCCDDIO...",
            "...OIIOOCCCCCCCDOOIIO...",
            "....OO..OOCDDDDCO..OO...",
            "........OODDDDDO........",
            ".........OOOOOO.........",
            "......ssssssssssss......",
            ".....ssssssssssssss.....",
            "........................"
    };

    private static final Map<Character, Color> MINE_PAL_P1 = createMinePalette(0);
    private static final Map<Character, Color> MINE_PAL_P2 = createMinePalette(1);

    private static Map<Character, Color> createMinePalette(int slot) {
        Map<Character, Color> m = new HashMap<>();
        m.put('O', new Color(0x090B10));
        m.put('I', new Color(0x5A657A));
        m.put('C', new Color(0x2A303E));
        m.put('D', new Color(0x171B24));
        m.put('W', new Color(0xFFF8E1));
        m.put('T', slot == 0 ? new Color(0x29B6F6) : new Color(0xFF4438));
        m.put('F', new Color(0xDEB078));
        m.put('A', new Color(0xFF6B1A));
        m.put('Y', new Color(0xFFF176));
        m.put('s', new Color(0x191E1C));
        return m;
    }

    // --- 24x24 Cross Explosion Flames ---
    private static final String[] FLAME_CENTER = {
            ".........RRRRRR.........",
            "........ROOOOOOR........",
            ".......ROOYYYYOOR.......",
            "......ROYYWWWWYYOR......",
            ".....ROYYWWWWWWYYOR.....",
            "....ROYYWWWWWWWWYYOR....",
            "...ROYYWWWWWWWWWWYYOR...",
            "..ROYYWWWWWWWWWWWWYYOR..",
            ".ROYYWWWWWWWWWWWWWWYYOR.",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            "ROYYWWWWWWWWWWWWWWWWYYOR",
            ".ROYYWWWWWWWWWWWWWWYYOR.",
            "..ROYYWWWWWWWWWWWWYYOR..",
            "...ROYYWWWWWWWWWWYYOR...",
            "....ROYYWWWWWWWWYYOR....",
            ".....ROYYWWWWWWYYOR.....",
            "......ROYYWWWWYYOR......",
            ".......ROOYYYYOOR.......",
            "........ROOOOOOR........",
            ".........RRRRRR........."
    };
    private static final String[] FLAME_H = {
            "........................",
            "........................",
            "........................",
            "RRRRRRRRRRRRRRRRRRRRRRRR",
            "OOOOOOOOOOOOOOOOOOOOOOOO",
            "OYYYYYYYYYYYYYYYYYYYYYYO",
            "YYYYWWWWWWWWWWWWWWWWYYYY",
            "YYWWWWWWWWWWWWWWWWWWWWYY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YWWWWWWWWWWWWWWWWWWWWWWY",
            "YYWWWWWWWWWWWWWWWWWWWWYY",
            "YYYYWWWWWWWWWWWWWWWWYYYY",
            "OYYYYYYYYYYYYYYYYYYYYYYO",
            "OOOOOOOOOOOOOOOOOOOOOOOO",
            "RRRRRRRRRRRRRRRRRRRRRRRR",
            "........................",
            "........................",
            "........................"
    };
    private static final String[] FLAME_V = transpose(FLAME_H);

    private static final Map<Character, Color> FLAME_PAL = Map.of(
            'R', new Color(0xC9241E),
            'O', new Color(0xFF6F1A),
            'Y', new Color(0xFFD84A),
            'W', new Color(0xFFFBE6)
    );

    // --- 24x24 Dota 2 Gold-Framed Item Power-Ups (+B Mine, +R Fire, +S Boots of Speed) ---
    private static final String[] EXTRA_MINE_SPRITE = makeItemFrame(new String[]{
            "........YY......",
            ".......YAA......",
            ".......FF.......",
            ".....OOOOOO.....",
            "....OCCCCCCOO...",
            "...OCWWCCCCCCO..",
            "..OCCWWTTTTCCCO.",
            "..OCCCCTWWTTCCO.",
            "..OCCCCCTTTTCCO.",
            "..OCCCCCCCCCCDO.",
            "...OCCCCCCCDDO..",
            "....OCCCCDDDO...",
            ".....OOOOOOO....",
            "................",
            "................",
            "................"
    });
    private static final Map<Character, Color> EXTRA_MINE_PAL = Map.of(
            'O', new Color(0x090B0F),
            'G', new Color(0xE8B94B),
            'C', new Color(0x173C5C),
            'W', Color.WHITE,
            'T', new Color(0x38BDF8),
            'D', new Color(0x151A26),
            'F', new Color(0xDEB078),
            'A', new Color(0xFF6B1A),
            'Y', new Color(0xFFF176)
    );

    private static final String[] FIRE_RADIUS_SPRITE = makeItemFrame(new String[]{
            "................",
            ".......RR.......",
            "......RAAR......",
            ".....RAAYYR.....",
            "....RAAYYYYR....",
            "...RAAYYWWYYR...",
            "..RAAYYWWWWYYR..",
            "..OAYYWWWWWWYO..",
            "..OAYYWWWWWWYO..",
            "...OAYYWWWWYO...",
            "...OAAYYYYAAO...",
            "....RAAYYAAR....",
            ".....RAAAAR.....",
            "......RRRR......",
            "................",
            "................"
    });
    private static final Map<Character, Color> FIRE_RADIUS_PAL = Map.of(
            'O', new Color(0x090B0F),
            'G', new Color(0xE8B94B),
            'C', new Color(0x542018),
            'R', new Color(0xDC2626),
            'A', new Color(0xFF7A1A),
            'Y', new Color(0xFFE047),
            'W', new Color(0xFFFDE6)
    );

    private static final String[] BOOTS_SPRITE = makeItemFrame(new String[]{
            "................",
            "......OOOOOO....",
            ".....OLLLLLLO...",
            ".....OLBBBBBO...",
            ".....OLLLLLLO...",
            ".....OBBBBBBO...",
            ".....OBBBBGGO...",
            ".....OBBBBBBO...",
            "....OOBBBBBBBO..",
            "..OOLLBBBBBBBO..",
            ".OLLBBBBBBBBBO..",
            ".OLBBBBBBBBBBO..",
            ".OSSSSSSSSSSSO..",
            "..OOOOOOOOOOO...",
            "................",
            "................"
    });
    private static final Map<Character, Color> BOOTS_PAL = Map.of(
            'O', new Color(0x090B0F),
            'G', new Color(0xE8B94B),
            'C', new Color(0x1B4D38),
            'L', new Color(0xD99B58),
            'B', new Color(0x9E5B28),
            'S', new Color(0x542C12)
    );

    // Temple flagstone floor colors
    private static final Color FLOOR_LIGHT = new Color(0x343D3B);
    private static final Color FLOOR_DARK = new Color(0x2E3635);
    private static final Color FLOOR_EDGE_HI = new Color(0x3E4846);
    private static final Color FLOOR_EDGE_LO = new Color(0x252C2B);
    private static final Color MOSS_DARK = new Color(0x3E6142);
    private static final Color MOSS_LIGHT = new Color(0x4E7A4F);
    private static final Color STONE_CRACK = new Color(0x222827);
    private static final Color WALL_SHADOW = new Color(0x191E1E);

    private static String[] makeItemFrame(String[] inner16) {
        String[] res = new String[24];
        res[0] = "........................";
        res[1] = "..OOOOOOOOOOOOOOOOOOOO..";
        res[2] = ".OGGGGGGGGGGGGGGGGGGGGO.";
        res[3] = ".OGCCCCCCCCCCCCCCCCCCGO.";
        for (int i = 0; i < 16; i++) {
            res[4 + i] = ".OGC" + inner16[i] + "CGO.";
        }
        res[20] = ".OGCCCCCCCCCCCCCCCCCCGO.";
        res[21] = ".OGGGGGGGGGGGGGGGGGGGGO.";
        res[22] = "..OOOOOOOOOOOOOOOOOOOO..";
        res[23] = "........................";
        return res;
    }

    private static String[] mirrorHorizontal(String[] src) {
        String[] out = new String[src.length];
        for (int i = 0; i < src.length; i++) {
            out[i] = new StringBuilder(src[i]).reverse().toString();
        }
        return out;
    }

    private static String[] transpose(String[] m) {
        int n = m.length;
        String[] out = new String[n];
        for (int r = 0; r < n; r++) {
            StringBuilder sb = new StringBuilder(n);
            for (int c = 0; c < n; c++) {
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

    public static void drawFloor(Graphics2D g2, int px, int py, int scale, int gx, int gy, boolean aboveSolid) {
        int tile = scale * SPRITE_SIZE;
        g2.setColor(((gx + gy) % 2 == 0) ? FLOOR_LIGHT : FLOOR_DARK);
        g2.fillRect(px, py, tile, tile);

        g2.setColor(FLOOR_EDGE_HI);
        g2.fillRect(px, py, tile, scale);
        g2.setColor(FLOOR_EDGE_LO);
        g2.fillRect(px, py + tile - scale, tile, scale);

        if ((gx * 7 + gy * 11) % 3 == 0) {
            g2.setColor(MOSS_DARK);
            g2.fillRect(px + 4 * scale, py + 17 * scale, 2 * scale, 2 * scale);
            g2.setColor(MOSS_LIGHT);
            g2.fillRect(px + 6 * scale, py + 16 * scale, scale, 2 * scale);
        }
        if ((gx * 5 + gy * 13) % 4 == 0) {
            g2.setColor(STONE_CRACK);
            g2.fillRect(px + 15 * scale, py + 8 * scale, 3 * scale, scale);
            g2.fillRect(px + 17 * scale, py + 9 * scale, 2 * scale, scale);
        }
        if (aboveSolid) {
            g2.setColor(WALL_SHADOW);
            g2.fillRect(px, py, tile, 3 * scale);
        }
    }

    public static void drawPlayer(Graphics2D g2, int px, int py, int scale, int slot, int facingDir) {
        String[] sprite = switch (facingDir) {
            case 0 -> SPOON_UP;
            case 2 -> SPOON_LEFT;
            case 3 -> SPOON_RIGHT;
            default -> SPOON_DOWN;
        };
        drawMatrix(g2, px, py, scale, sprite, slot == 0 ? SPOON_PAL_P1 : SPOON_PAL_P2);
    }

    public static void drawBomb(Graphics2D g2, int px, int py, int scale, int ownerSlot, boolean altSparkFrame) {
        drawMatrix(g2, px, py, scale, altSparkFrame ? MINE_FRAME_B : MINE_FRAME_A,
                ownerSlot == 0 ? MINE_PAL_P1 : MINE_PAL_P2);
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
            case EXTRA_BOMB -> drawMatrix(g2, px, py, scale, EXTRA_MINE_SPRITE, EXTRA_MINE_PAL);
            case BLAST_RADIUS -> drawMatrix(g2, px, py, scale, FIRE_RADIUS_SPRITE, FIRE_RADIUS_PAL);
            case SPEED_UP -> drawMatrix(g2, px, py, scale, BOOTS_SPRITE, BOOTS_PAL);
        }
    }

    public static ImageIcon createPlayerIcon(int slot, int scale) {
        return createPlayerIcon(slot, scale, 1);
    }

    public static ImageIcon createPlayerIcon(int slot, int scale, int facingDir) {
        int size = SPRITE_SIZE * scale;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        Map<Character, Color> pal = new HashMap<>(slot == 0 ? SPOON_PAL_P1 : SPOON_PAL_P2);
        pal.remove('s'); // Transparent background under HUD portrait
        String[] sprite = switch (facingDir) {
            case 0 -> SPOON_UP;
            case 2 -> SPOON_LEFT;
            case 3 -> SPOON_RIGHT;
            default -> SPOON_DOWN;
        };
        drawMatrix(g2, 0, 0, scale, sprite, pal);
        g2.dispose();
        return new ImageIcon(img);
    }

    public static ImageIcon createBonusIcon(BonusType type, int scale) {
        int size = SPRITE_SIZE * scale;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        drawBonus(g2, 0, 0, scale, type);
        g2.dispose();
        return new ImageIcon(img);
    }

    public static void drawPixelLed(Graphics2D g2, int x, int y, Color col) {
        g2.setColor(new Color(0x050608));
        g2.fillRect(x - 1, y - 1, 12, 12);
        g2.setColor(col);
        g2.fillRect(x, y, 10, 10);
        g2.setColor(col.brighter().brighter());
        g2.fillRect(x + 2, y + 2, 3, 3);
    }
}
