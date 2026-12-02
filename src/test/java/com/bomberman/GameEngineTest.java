package com.bomberman;

import com.bomberman.server.game.BotAI;
import com.bomberman.server.game.GameEngine;
import com.bomberman.server.game.MapGenerator;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.InputMask;
import com.bomberman.shared.model.TileType;

import java.util.Random;

import static com.bomberman.TestRunner.*;

public final class GameEngineTest {

    public static void runAll() {
        testMapGeneratorSafeZonesAndWalls();
        testMovementAndBombPassThrough();
        testCrossExplosionStopsAtSolidAndDestroysSoft();
        testChainReactionDetonatesBothBombs();
        testSimultaneousDeathProducesDraw();
        testBotEscapesOwnDangerZone();
        testBotSurvivesAndClearsAcross20RandomMaps();
        testBotMaxSpeedAndMultiBombNoSelfKill();
    }

    private static byte[] createOpenArena() {
        int w = Constants.MAP_WIDTH;
        int h = Constants.MAP_HEIGHT;
        byte[] tiles = new byte[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean border = (x == 0 || y == 0 || x == w - 1 || y == h - 1);
                boolean pillar = (x % 2 == 0 && y % 2 == 0);
                tiles[y * w + x] = (border || pillar) ? TileType.SOLID.getCode() : TileType.EMPTY.getCode();
            }
        }
        return tiles;
    }

    private static void testMapGeneratorSafeZonesAndWalls() {
        byte[] map = MapGenerator.generateDefault(80, new Random(42));
        int w = Constants.MAP_WIDTH;
        int h = Constants.MAP_HEIGHT;
        assertEquals(TileType.SOLID.getCode(), map[0], "Border solid");
        assertEquals(TileType.SOLID.getCode(), map[2 * w + 2], "Pillar (2,2) solid");
        assertEquals(TileType.EMPTY.getCode(), map[1 * w + 1], "P1 spawn clear");
        assertEquals(TileType.EMPTY.getCode(), map[1 * w + 2], "P1 right safe clear");
        assertEquals(TileType.EMPTY.getCode(), map[2 * w + 1], "P1 down safe clear");
        assertEquals(TileType.EMPTY.getCode(), map[(h - 2) * w + (w - 2)], "P2 spawn clear");
    }

    private static void testMovementAndBombPassThrough() {
        GameEngine engine = new GameEngine(2, 0, new Random(1));
        engine.setCustomMap(createOpenArena());

        // Place bomb at (1,1)
        engine.step(InputMask.BOMB, 0, 33);
        assertEquals(1, engine.getBombs().size(), "Bomb placed at (1,1)");

        // Player 1 must be able to walk right off the newly placed bomb
        for (int i = 0; i < 15; i++) {
            engine.step(InputMask.RIGHT, 0, 33);
        }
        assertTrue(engine.getPlayer(0).x > 2.2f, "Player walked off own bomb: x=" + engine.getPlayer(0).x);

        // Now bomb at (1,1) is solid — walking left must stop before entering tile (1,1)
        for (int i = 0; i < 20; i++) {
            engine.step(InputMask.LEFT, 0, 33);
        }
        assertTrue(engine.getPlayer(0).x >= 2.0f + Constants.PLAYER_HALF_SIZE - 0.05f,
                "Player blocked by bomb after leaving it: x=" + engine.getPlayer(0).x);
    }

    private static void testCrossExplosionStopsAtSolidAndDestroysSoft() {
        GameEngine engine = new GameEngine(2, 0, new Random(2));
        byte[] map = createOpenArena();
        // Put SOFT bricks at (2,1) and (3,1); SOLID pillar already at (2,2) and border at (0,1)
        map[1 * Constants.MAP_WIDTH + 2] = TileType.SOFT.getCode();
        map[1 * Constants.MAP_WIDTH + 3] = TileType.SOFT.getCode();
        engine.setCustomMap(map);

        engine.step(InputMask.BOMB, 0, 33);
        // Move P1 safely down out of radius (radius=2 -> move to (1,4))
        for (int i = 0; i < 30; i++) {
            engine.step(InputMask.DOWN, 0, 33);
        }
        // Advance time until bomb explodes (> 2500ms)
        for (int i = 0; i < 60; i++) {
            engine.step(0, 0, 33);
        }

        assertEquals(0, engine.getBombs().size(), "Bomb detonated");
        assertEquals(TileType.EMPTY, engine.getTile(2, 1), "First soft brick destroyed");
        assertEquals(TileType.SOFT, engine.getTile(3, 1), "Second soft brick protected because blast stopped");
        assertEquals(TileType.SOLID, engine.getTile(0, 1), "Solid border intact");
        assertTrue(engine.getPlayer(0).score >= Constants.SCORE_BLOCK_DESTROYED, "Score awarded for block");
    }

    private static void testChainReactionDetonatesBothBombs() {
        GameEngine engine = new GameEngine(2, 0, new Random(3));
        engine.setCustomMap(createOpenArena());
        engine.getPlayer(0).maxBombs = 2;

        // Place bomb #1 at (1,1)
        engine.step(InputMask.BOMB, 0, 33);
        // Release bomb key and walk ~2 tiles right to (3,1) within blast radius=2
        for (int i = 0; i < 17; i++) {
            engine.step(InputMask.RIGHT, 0, 33);
        }
        // Place bomb #2 at (3,1) (placed later -> longer fuse left!)
        engine.step(InputMask.BOMB, 0, 33);
        assertEquals(2, engine.getBombs().size(), "Two active bombs");
        assertEquals(1, engine.getBombs().get(0).gridX, "Bomb #1 X");
        assertEquals(3, engine.getBombs().get(1).gridX, "Bomb #2 X");

        // Escape safely down from (3,1) -> (3,3) -> (4,3)
        for (int i = 0; i < 17; i++) engine.step(InputMask.DOWN, 0, 33);
        for (int i = 0; i < 12; i++) engine.step(InputMask.RIGHT, 0, 33);

        boolean chainDetected = false;
        for (int i = 0; i < 60; i++) {
            GameEngine.TickOutcome out = engine.step(0, 0, 33);
            if (out.chainReactionSlots().contains(0)) {
                chainDetected = true;
                assertEquals(0, engine.getBombs().size(), "Both bombs detonated in same tick");
                break;
            }
        }
        assertTrue(chainDetected, "Chain reaction must trigger");
        assertTrue(engine.getPlayer(0).chainReactionsTriggered >= 1, "Chain reaction stat incremented");
    }

    private static void testSimultaneousDeathProducesDraw() {
        GameEngine engine = new GameEngine(2, 0, new Random(4));
        engine.setCustomMap(createOpenArena());
        // Place both players right next to (1,1)
        engine.getPlayer(0).x = 1.5f;
        engine.getPlayer(0).y = 1.5f;
        engine.getPlayer(1).x = 2.5f;
        engine.getPlayer(1).y = 1.5f;

        engine.step(InputMask.BOMB, 0, 33);
        GameEngine.TickOutcome ended = null;
        for (int i = 0; i < 90; i++) {
            GameEngine.TickOutcome out = engine.step(0, 0, 33);
            if (out.roundEnded()) {
                ended = out;
                break;
            }
        }
        assertNotNull(ended, "Round must end when both players die");
        assertEquals(-1, ended.roundWinnerSlot(), "Simultaneous death is a round draw");
        assertTrue(!ended.matchEnded(), "Match continues after draw");
    }

    private static void testBotEscapesOwnDangerZone() {
        GameEngine engine = new GameEngine(2, 0, new Random(5));
        engine.setCustomMap(createOpenArena());
        BotAI bot = new BotAI(1);

        // Place a bomb right on the bot's starting position (11,9)
        engine.step(0, InputMask.BOMB, 33);
        assertEquals(1, engine.getBombs().size(), "Bot bomb placed");

        // Let BotAI control slot 1 until after the bomb explodes
        for (int i = 0; i < 100; i++) {
            int botMask = bot.decideInput(engine);
            engine.step(0, botMask, 33);
        }
        assertTrue(engine.getPlayer(1).alive, "Bot must escape its own bomb blast safely");
    }

    /**
     * Stress test: runs BotAI solo across 20 random maps (60% bricks, 900 ticks = 30s each = 18,000 ticks)
     * verifying ZERO self-kills, active brick clearing, and smooth non-jittery movement.
     */
    private static void testBotSurvivesAndClearsAcross20RandomMaps() {
        int totalBlocksCleared = 0;
        int totalBombsPlaced = 0;
        int totalReversals = 0;

        for (int seed = 100; seed < 120; seed++) {
            GameEngine engine = new GameEngine(1, 60, new Random(seed));
            BotAI bot = new BotAI(1);
            int prevMoveDir = 0;

            for (int tick = 0; tick < 900; tick++) {
                int mask = bot.decideInput(engine);
                int moveDir = mask & 0x0F;
                if (isOppositeDir(prevMoveDir, moveDir)) {
                    totalReversals++;
                }
                if (moveDir != 0) {
                    prevMoveDir = moveDir;
                }
                engine.step(0, mask, Constants.TICK_INTERVAL_MS);
                assertTrue(engine.getPlayer(1).alive,
                        "Bot killed itself on seed=" + seed + " tick=" + tick
                                + " pos=(" + engine.getPlayer(1).x + "," + engine.getPlayer(1).y + ")");
                if (engine.isRoundOver()) {
                    break;
                }
            }
            assertTrue(engine.getPlayer(1).bombsPlaced >= 3,
                    "Bot should actively place bombs on seed=" + seed + " (placed=" + engine.getPlayer(1).bombsPlaced + ")");
            assertTrue(engine.getPlayer(1).blocksDestroyed >= 2,
                    "Bot should destroy bricks on seed=" + seed + " (destroyed=" + engine.getPlayer(1).blocksDestroyed + ")");
            totalBlocksCleared += engine.getPlayer(1).blocksDestroyed;
            totalBombsPlaced += engine.getPlayer(1).bombsPlaced;
        }
        assertTrue(totalBlocksCleared >= 120, "Bot cleared bricks actively across 20 maps: " + totalBlocksCleared);
        assertTrue(totalBombsPlaced >= 100, "Bot planted bombs actively across 20 maps: " + totalBombsPlaced);
        // Very few immediate direction reversals (only legit turns when retreating from a newly placed bomb!)
        assertTrue(totalReversals < totalBombsPlaced * 2 + 40,
                "Bot movement must be smooth without jitter (reversals=" + totalReversals + ", bombs=" + totalBombsPlaced + ")");
    }

    /**
     * Verifies zero vibration and zero self-kills even when bot has max speed (level 3),
     * multiple bombs (3), and long blast radius (4).
     */
    private static void testBotMaxSpeedAndMultiBombNoSelfKill() {
        for (int seed = 200; seed < 210; seed++) {
            GameEngine engine = new GameEngine(1, 55, new Random(seed));
            GameEngine.EnginePlayer bp = engine.getPlayer(1);
            bp.speedLevel = Constants.MAX_SPEED_LEVEL;
            bp.maxBombs = 3;
            bp.blastRadius = 4;

            BotAI bot = new BotAI(1);
            int prevMove = 0;
            int reversals = 0;
            for (int tick = 0; tick < 600; tick++) {
                int mask = bot.decideInput(engine);
                int move = mask & 0x0F;
                if (isOppositeDir(prevMove, move)) reversals++;
                if (move != 0) prevMove = move;
                engine.step(0, mask, Constants.TICK_INTERVAL_MS);
                assertTrue(bp.alive, "Max-speed bot killed itself on seed=" + seed + " tick=" + tick);
                if (engine.isRoundOver()) break;
            }
            assertTrue(reversals < bp.bombsPlaced * 3 + 15,
                    "High-speed bot must not vibrate (seed=" + seed + ", reversals=" + reversals + ")");
        }
    }

    private static boolean isOppositeDir(int a, int b) {
        return (a == InputMask.LEFT && b == InputMask.RIGHT)
                || (a == InputMask.RIGHT && b == InputMask.LEFT)
                || (a == InputMask.UP && b == InputMask.DOWN)
                || (a == InputMask.DOWN && b == InputMask.UP);
    }
}
