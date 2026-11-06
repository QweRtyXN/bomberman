package com.bomberman.server.game;

import com.bomberman.shared.model.InputMask;
import com.bomberman.shared.model.TileType;

import java.util.*;

/**
 * Authoritative server-side PvE bot AI using danger-map prediction and BFS pathfinding.
 * Uses the exact same InputMask interface as human clients.
 */
public class BotAI {
    private static final int[][] DIRS = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    private static final int[] DIR_MASKS = {InputMask.UP, InputMask.DOWN, InputMask.LEFT, InputMask.RIGHT};

    private final int botSlot;
    private int bombCooldownTicks = 0;

    public BotAI(int botSlot) {
        this.botSlot = botSlot;
    }

    public int decideInput(GameEngine engine) {
        GameEngine.EnginePlayer bot = engine.getPlayer(botSlot);
        GameEngine.EnginePlayer enemy = engine.getPlayer(1 - botSlot);
        if (!bot.alive || engine.isRoundOver() || engine.isMatchOver()) {
            return 0;
        }
        if (bombCooldownTicks > 0) {
            bombCooldownTicks--;
        }

        int w = engine.getWidth();
        int h = engine.getHeight();
        int bx = (int) Math.floor(bot.x);
        int by = (int) Math.floor(bot.y);

        boolean[][] danger = buildDangerMap(engine, null);
        boolean[][] flameNow = buildFlameMap(engine);

        // Priority 1: If standing in danger (or bomb blast line), immediately escape to nearest safe tile
        if (danger[by][bx]) {
            int[] next = bfsFirstStep(engine, bx, by, (x, y) -> !danger[y][x], flameNow, false);
            if (next != null) {
                return steerTowardTile(bot, next[0], next[1]);
            }
            return 0;
        }

        // Priority 2: Pick up nearby safe bonus (within 6 steps)
        if (!engine.getBonuses().isEmpty()) {
            Set<Integer> bonusKeys = new HashSet<>();
            for (GameEngine.ActiveBonus b : engine.getBonuses()) {
                if (!danger[b.gridY][b.gridX]) {
                    bonusKeys.add(b.gridY * w + b.gridX);
                }
            }
            if (!bonusKeys.isEmpty()) {
                int[] next = bfsFirstStep(engine, bx, by, (x, y) -> bonusKeys.contains(y * w + x), danger, true);
                if (next != null) {
                    return steerTowardTile(bot, next[0], next[1]);
                }
            }
        }

        // Priority 3: Place bomb if enemy is in blast line OR adjacent to soft block, AND escape route exists
        boolean canPlace = bombCooldownTicks == 0
                && engine.countActiveBombs(botSlot) < bot.maxBombs
                && engine.findBombAt(bx, by) == null
                && centeredEnough(bot, bx, by);

        if (canPlace && (isTargetInBlastLine(engine, bx, by, bot.blastRadius, enemy) || hasAdjacentSoftBlock(engine, bx, by))) {
            boolean[][] hypotheticalDanger = buildDangerMap(engine, new int[]{bx, by, bot.blastRadius});
            int[] escape = bfsFirstStep(engine, bx, by, (x, y) -> !hypotheticalDanger[y][x], flameNow, false);
            if (escape != null) {
                bombCooldownTicks = 12;
                return InputMask.BOMB | steerTowardTile(bot, escape[0], escape[1]);
            }
        }

        // Priority 4: Move safely toward enemy or nearest cell adjacent to a destructible soft block
        int ex = (int) Math.floor(enemy.x);
        int ey = (int) Math.floor(enemy.y);
        int[] towardEnemy = bfsFirstStep(engine, bx, by,
                (x, y) -> enemy.alive && Math.abs(x - ex) + Math.abs(y - ey) <= 1, danger, true);
        if (towardEnemy != null) {
            return steerTowardTile(bot, towardEnemy[0], towardEnemy[1]);
        }

        int[] towardBrick = bfsFirstStep(engine, bx, by,
                (x, y) -> hasAdjacentSoftBlock(engine, x, y), danger, true);
        if (towardBrick != null) {
            return steerTowardTile(bot, towardBrick[0], towardBrick[1]);
        }

        // Fallback: roam toward center safely
        int[] towardCenter = bfsFirstStep(engine, bx, by,
                (x, y) -> x == w / 2 && y == h / 2, danger, true);
        if (towardCenter != null) {
            return steerTowardTile(bot, towardCenter[0], towardCenter[1]);
        }

        return 0;
    }

    private boolean centeredEnough(GameEngine.EnginePlayer p, int gx, int gy) {
        return Math.abs(p.x - (gx + 0.5f)) < 0.35f && Math.abs(p.y - (gy + 0.5f)) < 0.35f;
    }

    private int steerTowardTile(GameEngine.EnginePlayer p, int targetGx, int targetGy) {
        float tx = targetGx + 0.5f;
        float ty = targetGy + 0.5f;
        float dx = tx - p.x;
        float dy = ty - p.y;
        int mask = 0;
        if (Math.abs(dx) > Math.abs(dy)) {
            if (dx > 0.06f) mask |= InputMask.RIGHT;
            else if (dx < -0.06f) mask |= InputMask.LEFT;
        } else {
            if (dy > 0.06f) mask |= InputMask.DOWN;
            else if (dy < -0.06f) mask |= InputMask.UP;
        }
        return mask;
    }

    private boolean[][] buildFlameMap(GameEngine engine) {
        boolean[][] map = new boolean[engine.getHeight()][engine.getWidth()];
        for (GameEngine.ActiveFlame f : engine.getFlames()) {
            map[f.gridY][f.gridX] = true;
        }
        return map;
    }

    private boolean[][] buildDangerMap(GameEngine engine, int[] extraBomb) {
        int w = engine.getWidth();
        int h = engine.getHeight();
        boolean[][] danger = buildFlameMap(engine);
        for (GameEngine.ActiveBomb b : engine.getBombs()) {
            markBlastRays(engine, danger, b.gridX, b.gridY, b.radius, w, h);
        }
        if (extraBomb != null) {
            markBlastRays(engine, danger, extraBomb[0], extraBomb[1], extraBomb[2], w, h);
        }
        return danger;
    }

    private void markBlastRays(GameEngine engine, boolean[][] danger, int gx, int gy, int radius, int w, int h) {
        danger[gy][gx] = true;
        for (int[] d : DIRS) {
            for (int step = 1; step <= radius; step++) {
                int nx = gx + d[0] * step;
                int ny = gy + d[1] * step;
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) break;
                TileType t = engine.getTile(nx, ny);
                if (t == TileType.SOLID) break;
                danger[ny][nx] = true;
                if (t == TileType.SOFT) break;
            }
        }
    }

    private boolean hasAdjacentSoftBlock(GameEngine engine, int gx, int gy) {
        for (int[] d : DIRS) {
            if (engine.getTile(gx + d[0], gy + d[1]) == TileType.SOFT) {
                return true;
            }
        }
        return false;
    }

    private boolean isTargetInBlastLine(GameEngine engine, int gx, int gy, int radius, GameEngine.EnginePlayer enemy) {
        if (!enemy.alive) return false;
        int ex = (int) Math.floor(enemy.x);
        int ey = (int) Math.floor(enemy.y);
        if (gx == ex && gy == ey) return true;
        for (int[] d : DIRS) {
            for (int step = 1; step <= radius; step++) {
                int nx = gx + d[0] * step;
                int ny = gy + d[1] * step;
                TileType t = engine.getTile(nx, ny);
                if (t == TileType.SOLID || t == TileType.SOFT) break;
                if (nx == ex && ny == ey) return true;
            }
        }
        return false;
    }

    @FunctionalInterface
    private interface TilePredicate {
        boolean test(int x, int y);
    }

    private int[] bfsFirstStep(GameEngine engine, int startX, int startY,
                               TilePredicate goal, boolean[][] avoid, boolean strictAvoid) {
        int w = engine.getWidth();
        int h = engine.getHeight();
        boolean[][] visited = new boolean[h][w];
        int[][] firstStepX = new int[h][w];
        int[][] firstStepY = new int[h][w];

        Queue<int[]> queue = new ArrayDeque<>();
        visited[startY][startX] = true;
        queue.add(new int[]{startX, startY});

        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int cx = cur[0], cy = cur[1];

            if ((cx != startX || cy != startY) && goal.test(cx, cy)) {
                return new int[]{firstStepX[cy][cx], firstStepY[cy][cx]};
            }

            for (int[] d : DIRS) {
                int nx = cx + d[0];
                int ny = cy + d[1];
                if (nx <= 0 || ny <= 0 || nx >= w - 1 || ny >= h - 1 || visited[ny][nx]) {
                    continue;
                }
                if (engine.getTile(nx, ny) != TileType.EMPTY) {
                    continue;
                }
                if (engine.findBombAt(nx, ny) != null) {
                    continue;
                }
                if (strictAvoid && avoid[ny][nx]) {
                    continue;
                }
                if (!strictAvoid && avoid[ny][nx]) {
                    // Never walk straight into active burning flames
                    continue;
                }
                visited[ny][nx] = true;
                if (cx == startX && cy == startY) {
                    firstStepX[ny][nx] = nx;
                    firstStepY[ny][nx] = ny;
                } else {
                    firstStepX[ny][nx] = firstStepX[cy][cx];
                    firstStepY[ny][nx] = firstStepY[cy][cx];
                }
                queue.add(new int[]{nx, ny});
            }
        }
        return null;
    }

    @SuppressWarnings("unused")
    private int maskForDir(int index) {
        return DIR_MASKS[index];
    }
}
