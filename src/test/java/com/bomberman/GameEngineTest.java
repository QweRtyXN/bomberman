package com.bomberman;

import com.bomberman.server.game.GameEngine;
import com.bomberman.server.game.MapGenerator;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.BonusType;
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
        testBonusPickupsAndStatCaps();
        testCornerAssistSmoothsPillarAlignment();
        testSuddenDeathSpiralCollapseKillsIdlePlayer();
        testMultiRoundBestOfThreeMatchWin();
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
    
    private static void testBombLimitAndFlameTtl() {
        GameEngine engine = new GameEngine(2, 0, new Random(7));
        assertTrue(engine.tryPlaceBomb(engine.getPlayer(0)), "First bomb allowed");
        assertTrue(!engine.tryPlaceBomb(engine.getPlayer(0)), "Second bomb blocked by maxBombs=1");
 
        engine.getPlayer(0).maxBombs = 2;
        assertTrue(!engine.tryPlaceBomb(engine.getPlayer(0)), "Duplicate bomb on same tile blocked");
 
        // Детонация бомбы (2500 мс)
        for (int i = 0; i < 80; i++) {
            engine.step(0, 0, 33);
            if (!engine.getFlames().isEmpty()) break;
        }
        assertTrue(!engine.getFlames().isEmpty(), "Flames appeared after detonation");
 
        // Истечение пламени (>500 мс)
        for (int i = 0; i < 20; i++) {
            engine.step(0, 0, 33);
        }
        assertEquals(0, engine.getFlames().size(), "Flames expired after FLAME_DURATION_MS");
    }

    private static void testMovementAndBombPassThrough() {
        GameEngine engine = new GameEngine(2, 0, new Random(1));
        engine.setCustomMap(createOpenArena());

        engine.step(InputMask.BOMB, 0, 33);
        assertEquals(1, engine.getBombs().size(), "Bomb placed at (1,1)");

        for (int i = 0; i < 15; i++) {
            engine.step(InputMask.RIGHT, 0, 33);
        }
        assertTrue(engine.getPlayer(0).x > 2.2f, "Player walked off own bomb: x=" + engine.getPlayer(0).x);

        for (int i = 0; i < 20; i++) {
            engine.step(InputMask.LEFT, 0, 33);
        }
        assertTrue(engine.getPlayer(0).x >= 2.0f + Constants.PLAYER_HALF_SIZE - 0.05f,
                "Player blocked by bomb after leaving it: x=" + engine.getPlayer(0).x);
    }

    private static void testCrossExplosionStopsAtSolidAndDestroysSoft() {
        GameEngine engine = new GameEngine(2, 0, new Random(2));
        byte[] map = createOpenArena();
        map[1 * Constants.MAP_WIDTH + 2] = TileType.SOFT.getCode();
        map[1 * Constants.MAP_WIDTH + 3] = TileType.SOFT.getCode();
        engine.setCustomMap(map);

        engine.step(InputMask.BOMB, 0, 33);
        for (int i = 0; i < 30; i++) {
            engine.step(InputMask.DOWN, 0, 33);
        }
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

        engine.step(InputMask.BOMB, 0, 33);
        for (int i = 0; i < 17; i++) {
            engine.step(InputMask.RIGHT, 0, 33);
        }
        engine.step(InputMask.BOMB, 0, 33);
        assertEquals(2, engine.getBombs().size(), "Two active bombs");
        assertEquals(1, engine.getBombs().get(0).gridX, "Bomb #1 X");
        assertEquals(3, engine.getBombs().get(1).gridX, "Bomb #2 X");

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

    private static void testBonusPickupsAndStatCaps() {
        GameEngine engine = new GameEngine(2, 0, new Random(5));
        engine.setCustomMap(createOpenArena());
        GameEngine.EnginePlayer p1 = engine.getPlayer(0);

        // Place multiple bonuses at P1 spawn tile to verify upgrades & hard caps
        for (int i = 0; i < 8; i++) {
            engine.spawnBonus(1, 1, BonusType.EXTRA_BOMB);
            engine.spawnBonus(1, 1, BonusType.BLAST_RADIUS);
            engine.spawnBonus(1, 1, BonusType.SPEED_UP);
        }
        engine.step(0, 0, 33);

        assertEquals(0, engine.getBonuses().size(), "All overlapping bonuses collected");
        assertEquals(Constants.LIMIT_MAX_BOMBS, p1.maxBombs, "maxBombs capped at LIMIT_MAX_BOMBS");
        assertEquals(Constants.LIMIT_BLAST_RADIUS, p1.blastRadius, "blastRadius capped at LIMIT_BLAST_RADIUS");
        assertEquals(Constants.MAX_SPEED_LEVEL, p1.speedLevel, "speedLevel capped at MAX_SPEED_LEVEL");
        assertEquals(24 * Constants.SCORE_BONUS_PICKUP, p1.score, "Bonus pickup score awarded");
    }

    private static void testCornerAssistSmoothsPillarAlignment() {
        GameEngine engine = new GameEngine(2, 0, new Random(6));
        engine.setCustomMap(createOpenArena());
        GameEngine.EnginePlayer p1 = engine.getPlayer(0);
        // Position slightly misaligned below row 1 corridor while moving RIGHT toward pillar at (2,2)
        p1.x = 1.5f;
        p1.y = 1.72f;
        float startY = p1.y;

        for (int i = 0; i < 10; i++) {
            engine.step(InputMask.RIGHT, 0, 33);
        }
        assertTrue(p1.y < startY, "Corner-assist nudged player toward corridor center (1.5): y=" + p1.y);
        assertTrue(p1.x > 1.7f, "Player smoothly passed pillar after corner-assist: x=" + p1.x);
    }

    private static void testSuddenDeathSpiralCollapseKillsIdlePlayer() {
        GameEngine engine = new GameEngine(2, 0, new Random(7));
        engine.setCustomMap(createOpenArena());
        // Advance round clock into Sudden Death window (<= 30s left); first spiral cell is (1,1) where P1 stands
        GameEngine.TickOutcome outcome = GameEngine.TickOutcome.NONE;
        for (int sec = 0; sec < 95; sec++) {
            outcome = engine.step(0, 0, 1000);
            if (outcome.roundEnded()) break;
        }
        assertTrue(engine.buildSnapshot(1).suddenDeathActive(), "Sudden Death activated");
        assertEquals(TileType.SOLID, engine.getTile(1, 1), "First Sudden Death spiral tile turned SOLID at (1,1)");
        assertTrue(outcome.roundEnded(), "Sudden Death block at (1,1) ended round");
        assertEquals(1, outcome.roundWinnerSlot(), "P2 wins round when P1 crushed at (1,1)");
    }

    private static void testMultiRoundBestOfThreeMatchWin() {
        GameEngine engine = new GameEngine(2, 0, new Random(8));

        for (int round = 1; round <= 2; round++) {
            engine.setCustomMap(createOpenArena());
            // Move P2 to safety, place bomb next to P1 at (1,1) so P1 dies and P2 wins round
            engine.getPlayer(0).x = 1.5f;
            engine.getPlayer(0).y = 1.5f;
            engine.step(InputMask.BOMB, 0, 33);

            GameEngine.TickOutcome out = GameEngine.TickOutcome.NONE;
            for (int i = 0; i < 90; i++) {
                out = engine.step(0, 0, 33);
                if (out.roundEnded()) break;
            }
            assertTrue(out.roundEnded(), "Round " + round + " ended");
            assertEquals(1, out.roundWinnerSlot(), "P2 won round " + round);

            if (round == 1) {
                assertTrue(!out.matchEnded(), "Match not over after 1/2 wins");
                engine.startNextRound();
                assertEquals(2, engine.getCurrentRound(), "Advanced to round 2");
            } else {
                assertTrue(out.matchEnded(), "Match ended on 2nd round win");
                assertEquals(1, out.matchWinnerSlot(), "P2 won match");
                assertEquals(2 * Constants.SCORE_ROUND_WIN + Constants.SCORE_MATCH_WIN,
                        engine.getPlayer(1).score, "Round + match win scores accumulated");
            }
        }
    }
}
