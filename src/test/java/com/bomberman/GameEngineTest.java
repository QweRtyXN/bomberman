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
}
