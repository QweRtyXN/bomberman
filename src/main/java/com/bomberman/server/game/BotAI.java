package com.bomberman.server.game;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.InputMask;
import com.bomberman.shared.model.TileType;

import java.util.*;

/**
 * Authoritative server-side PvE Bot AI with:
 * - Full-hitbox danger checks (never stops with edge of hitbox hanging inside a blast line)
 * - Time-to-detonation danger map with chain-reaction propagation
 * - Corridor-aligned steering (zero corner snagging / vibration)
 * - Committed goal tracking & safe hold-position (zero back-and-forth jitter)
 * - Guaranteed timed escape verification before planting any bomb
 */
public class BotAI {
    private static final int[][] DIRS = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    private static final int INF_MS = 1_000_000;

    private final int botSlot;
    private int lastRound = -1;
    private int bombCooldownTicks = 0;

    // Committed single-step navigation target to eliminate tick-to-tick oscillation
    private int committedStepX = -1;
    private int committedStepY = -1;
    private int goalTileX = -1;
    private int goalTileY = -1;

    public BotAI(int botSlot) {
        this.botSlot = botSlot;
    }

    private void resetState() {
        bombCooldownTicks = 0;
        committedStepX = -1;
        committedStepY = -1;
        goalTileX = -1;
        goalTileY = -1;
    }

    public int decideInput(GameEngine engine) {
        GameEngine.EnginePlayer bot = engine.getPlayer(botSlot);
        GameEngine.EnginePlayer enemy = engine.getPlayer(1 - botSlot);
        if (!bot.alive || engine.isRoundOver() || engine.isMatchOver()) {
            resetState();
            return 0;
        }
        if (lastRound != engine.getCurrentRound()) {
            lastRound = engine.getCurrentRound();
            resetState();
        }
        if (bombCooldownTicks > 0) {
            bombCooldownTicks--;
        }

        int w = engine.getWidth();
        int h = engine.getHeight();
        int bx = (int) Math.floor(bot.x);
        int by = (int) Math.floor(bot.y);
        float speed = bot.moveSpeed();
        int msPerTile = Math.max(120, Math.round(1000f / speed));

        // Time-aware danger map (INF_MS = safe, 0 = active flame, >0 = ms until explosion including chains)
        int[][] dangerTime = buildDangerTimeMap(engine, null);

        // Check ALL tiles currently overlapped by the bot's hitbox (not just floor(x, y)!)
        boolean hitboxInDanger = isHitboxInDanger(bot, dangerTime, w, h);

        // =====================================================================
        // PRIORITY 1: ESCAPE DANGER (highest priority — interrupts everything!)
        // =====================================================================
        if (hitboxInDanger) {
            goalTileX = -1;
            goalTileY = -1;

            // If our center tile itself is already safe, simply finish centering into it
            // so the trailing edge of our hitbox clears the neighboring blast tile!
            if (dangerTime[by][bx] == INF_MS) {
                committedStepX = bx;
                committedStepY = by;
                return steerToCenter(bot, bx, by);
            }

            // Otherwise find nearest completely safe tile reachable before bombs detonate
            int[] escapeStep = findTimedFirstStep(engine, bx, by, dangerTime, msPerTile,
                    (x, y) -> dangerTime[y][x] == INF_MS, false, 8);
            if (escapeStep != null) {
                committedStepX = escapeStep[0];
                committedStepY = escapeStep[1];
                return steerTowardAdjacentTile(bot, bx, by, escapeStep[0], escapeStep[1]);
            }

            // Last-resort fallback: move toward whichever reachable tile has the longest time before blast
            int[] bestDelayStep = findMaxSafetyStep(engine, bx, by, dangerTime, msPerTile);
            if (bestDelayStep != null) {
                committedStepX = bestDelayStep[0];
                committedStepY = bestDelayStep[1];
                return steerTowardAdjacentTile(bot, bx, by, bestDelayStep[0], bestDelayStep[1]);
            }
            return 0;
        }

        // If we are currently moving to finish entering a committed step tile that is still safe, finish it smoothly
        float centerStopTol = centerToleranceFor(bot);
        if (committedStepX >= 0 && committedStepY >= 0) {
            boolean reached = (bx == committedStepX && by == committedStepY) && isCentered(bot, bx, by, centerStopTol + 0.04f);
            boolean stillValid = isStepTileSafeAndWalkable(engine, committedStepX, committedStepY, dangerTime, bx, by);
            if (!reached && stillValid) {
                if (bx == committedStepX && by == committedStepY) {
                    return steerToCenter(bot, bx, by);
                }
                if (Math.abs(committedStepX - bx) + Math.abs(committedStepY - by) == 1) {
                    return steerTowardAdjacentTile(bot, bx, by, committedStepX, committedStepY);
                }
            }
            committedStepX = -1;
            committedStepY = -1;
        }

        // =====================================================================
        // PRIORITY 2: PLANT BOMB (only if safe, centered, valuable target, AND guaranteed escape!)
        // =====================================================================
        boolean bombSlotReady = bombCooldownTicks == 0
                && engine.countActiveBombs(botSlot) < bot.maxBombs
                && engine.findBombAt(bx, by) == null;

        if (bombSlotReady && shouldPlantHere(engine, bx, by, bot.blastRadius, enemy)) {
            int[][] hypoDanger = buildDangerTimeMap(engine, new int[]{bx, by, bot.blastRadius, Constants.BOMB_FUSE_MS});
            // Require a completely safe tile reachable well before fuse expires (at least 750ms margin)
            int maxSafeSteps = Math.max(2, (Constants.BOMB_FUSE_MS - 750) / msPerTile);
            int[] escapeStep = findTimedFirstStep(engine, bx, by, hypoDanger, msPerTile,
                    (x, y) -> hypoDanger[y][x] == INF_MS, false, maxSafeSteps);
            if (escapeStep != null) {
                if (!isCentered(bot, bx, by, 0.18f)) {
                    // Finish centering cleanly before dropping bomb so escape turn is immediate
                    return steerToCenter(bot, bx, by);
                }
                bombCooldownTicks = 18;
                goalTileX = -1;
                goalTileY = -1;
                committedStepX = escapeStep[0];
                committedStepY = escapeStep[1];
                return InputMask.BOMB | steerTowardAdjacentTile(bot, bx, by, escapeStep[0], escapeStep[1]);
            }
        }

        // =====================================================================
        // PRIORITY 3: COLLECT NEARBY SAFE BONUS
        // =====================================================================
        if (!engine.getBonuses().isEmpty()) {
            Set<Integer> safeBonuses = new HashSet<>();
            for (GameEngine.ActiveBonus b : engine.getBonuses()) {
                if (dangerTime[b.gridY][b.gridX] == INF_MS) {
                    safeBonuses.add(b.gridY * w + b.gridX);
                }
            }
            if (!safeBonuses.isEmpty()) {
                int[] step = findTimedFirstStep(engine, bx, by, dangerTime, msPerTile,
                        (x, y) -> safeBonuses.contains(y * w + x), true, 9);
                if (step != null) {
                    committedStepX = step[0];
                    committedStepY = step[1];
                    return steerTowardAdjacentTile(bot, bx, by, step[0], step[1]);
                }
            }
        }

        // =====================================================================
        // PRIORITY 4: IF ALREADY AT A GOOD TARGET TILE (waiting for bomb cooldown), HOLD STEADY!
        // Prevents annoying left-right jitter while waiting for active bomb to explode.
        // =====================================================================
        if (engine.countActiveBombs(botSlot) >= bot.maxBombs || bombCooldownTicks > 0) {
            // If standing near Sudden Death edges, walk calmly toward safer inner center
            if (engine.getRoundTimeLeftMs() <= Constants.SUDDEN_DEATH_START_MS + 5000
                    && (bx <= 2 || by <= 2 || bx >= w - 3 || by >= h - 3)) {
                int[] toCenter = findTimedFirstStep(engine, bx, by, dangerTime, msPerTile,
                        (x, y) -> x >= 3 && x <= w - 4 && y >= 3 && y <= h - 4, true, 12);
                if (toCenter != null) {
                    committedStepX = toCenter[0];
                    committedStepY = toCenter[1];
                    return steerTowardAdjacentTile(bot, bx, by, toCenter[0], toCenter[1]);
                }
            }
            // Gently center in current safe tile and wait without jittering
            return steerToCenter(bot, bx, by);
        }

        // =====================================================================
        // PRIORITY 5: NAVIGATE SMOOTHLY TO COMMITTED GOAL (Enemy attack spot or Soft Brick)
        // =====================================================================
        if (goalTileX == bx && goalTileY == by) {
            goalTileX = -1;
            goalTileY = -1;
            return steerToCenter(bot, bx, by);
        }

        // Re-validate committed goal
        if (goalTileX >= 0 && goalTileY >= 0) {
            boolean goalStillGood = dangerTime[goalTileY][goalTileX] == INF_MS
                    && engine.getTile(goalTileX, goalTileY) == TileType.EMPTY
                    && (hasAdjacentSoftBlock(engine, goalTileX, goalTileY)
                    || isTargetInBlastLine(engine, goalTileX, goalTileY, bot.blastRadius, enemy));
            if (goalStillGood) {
                int[] step = findTimedFirstStep(engine, bx, by, dangerTime, msPerTile,
                        (x, y) -> x == goalTileX && y == goalTileY, true, 24);
                if (step != null) {
                    committedStepX = step[0];
                    committedStepY = step[1];
                    return steerTowardAdjacentTile(bot, bx, by, step[0], step[1]);
                }
            }
            goalTileX = -1;
            goalTileY = -1;
        }

        // Pick a new reachable safe goal: first prefer attacking enemy, then clearing soft blocks
        int ex = (int) Math.floor(enemy.x);
        int ey = (int) Math.floor(enemy.y);
        int[] attackPlan = findGoalAndFirstStep(engine, bx, by, dangerTime, msPerTile,
                (x, y) -> enemy.alive
                        && (Math.abs(x - ex) + Math.abs(y - ey) <= Math.max(2, bot.blastRadius))
                        && isTargetInBlastLine(engine, x, y, bot.blastRadius, enemy)
                        && hasSafeEscapeIfPlanted(engine, x, y, bot.blastRadius, msPerTile),
                true, 20);
        if (attackPlan != null) {
            committedStepX = attackPlan[0];
            committedStepY = attackPlan[1];
            goalTileX = attackPlan[2];
            goalTileY = attackPlan[3];
            return steerTowardAdjacentTile(bot, bx, by, committedStepX, committedStepY);
        }

        // Next prefer a tile adjacent to a destructible brick where planting is actually safe!
        int[] brickPlan = findGoalAndFirstStep(engine, bx, by, dangerTime, msPerTile,
                (x, y) -> hasAdjacentSoftBlock(engine, x, y)
                        && hasSafeEscapeIfPlanted(engine, x, y, bot.blastRadius, msPerTile),
                true, 22);
        if (brickPlan != null) {
            committedStepX = brickPlan[0];
            committedStepY = brickPlan[1];
            goalTileX = brickPlan[2];
            goalTileY = brickPlan[3];
            return steerTowardAdjacentTile(bot, bx, by, committedStepX, committedStepY);
        }

        // Otherwise move safely closer to the enemy
        int[] chasePlan = findGoalAndFirstStep(engine, bx, by, dangerTime, msPerTile,
                (x, y) -> enemy.alive && Math.abs(x - ex) + Math.abs(y - ey) <= 2,
                true, 24);
        if (chasePlan != null) {
            committedStepX = chasePlan[0];
            committedStepY = chasePlan[1];
            goalTileX = chasePlan[2];
            goalTileY = chasePlan[3];
            return steerTowardAdjacentTile(bot, bx, by, committedStepX, committedStepY);
        }

        return steerToCenter(bot, bx, by);
    }

    // --- Safety & Danger Timing ---

    private boolean isHitboxInDanger(GameEngine.EnginePlayer p, int[][] dangerTime, int w, int h) {
        // Include a small safety pad so bot never hovers 1 pixel from a blast tile
        float pad = Constants.PLAYER_HALF_SIZE + 0.04f;
        int tx0 = Math.max(0, (int) Math.floor(p.x - pad));
        int tx1 = Math.min(w - 1, (int) Math.floor(p.x + pad));
        int ty0 = Math.max(0, (int) Math.floor(p.y - pad));
        int ty1 = Math.min(h - 1, (int) Math.floor(p.y + pad));
        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                if (dangerTime[ty][tx] < INF_MS) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Builds per-cell minimum time (in ms) until an explosion hits that cell,
     * propagating chain reactions across all active bombs (plus optional hypothetical bomb).
     */
    private int[][] buildDangerTimeMap(GameEngine engine, int[] extraBomb) {
        int w = engine.getWidth();
        int h = engine.getHeight();
        int[][] timeMap = new int[h][w];
        for (int y = 0; y < h; y++) {
            Arrays.fill(timeMap[y], INF_MS);
        }

        for (GameEngine.ActiveFlame f : engine.getFlames()) {
            timeMap[f.gridY][f.gridX] = 0;
        }

        // Collect all bombs (x, y, radius, effectiveFuseMs)
        List<int[]> bombs = new ArrayList<>();
        for (GameEngine.ActiveBomb b : engine.getBombs()) {
            bombs.add(new int[]{b.gridX, b.gridY, b.radius, Math.max(1, b.fuseLeftMs)});
        }
        if (extraBomb != null) {
            bombs.add(new int[]{extraBomb[0], extraBomb[1], extraBomb[2], extraBomb[3]});
        }

        // Propagate chain reactions: if bomb A's blast hits bomb B, bomb B explodes at min(fuseA, fuseB)
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 10) {
            changed = false;
            for (int i = 0; i < bombs.size(); i++) {
                int[] a = bombs.get(i);
                for (int j = 0; j < bombs.size(); j++) {
                    if (i == j) continue;
                    int[] b = bombs.get(j);
                    if (a[3] < b[3] && blastHitsTile(engine, a[0], a[1], a[2], b[0], b[1])) {
                        b[3] = a[3];
                        changed = true;
                    }
                }
            }
        }

        // Paint each bomb's cross rays onto timeMap
        for (int[] b : bombs) {
            int gx = b[0], gy = b[1], rad = b[2], fuse = b[3];
            timeMap[gy][gx] = Math.min(timeMap[gy][gx], fuse);
            for (int[] d : DIRS) {
                for (int step = 1; step <= rad; step++) {
                    int nx = gx + d[0] * step;
                    int ny = gy + d[1] * step;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) break;
                    TileType t = engine.getTile(nx, ny);
                    if (t == TileType.SOLID) break;
                    timeMap[ny][nx] = Math.min(timeMap[ny][nx], fuse);
                    if (t == TileType.SOFT) break;
                }
            }
        }
        return timeMap;
    }

    private boolean blastHitsTile(GameEngine engine, int bx, int by, int radius, int tx, int ty) {
        if (bx == tx && by == ty) return true;
        if (bx != tx && by != ty) return false;
        int dx = Integer.compare(tx, bx);
        int dy = Integer.compare(ty, by);
        int dist = Math.abs(tx - bx) + Math.abs(ty - by);
        if (dist > radius) return false;
        for (int step = 1; step < dist; step++) {
            TileType t = engine.getTile(bx + dx * step, by + dy * step);
            if (t == TileType.SOLID || t == TileType.SOFT) return false;
        }
        return true;
    }

    private boolean hasSafeEscapeIfPlanted(GameEngine engine, int gx, int gy, int radius, int msPerTile) {
        int[][] hypo = buildDangerTimeMap(engine, new int[]{gx, gy, radius, Constants.BOMB_FUSE_MS});
        int maxSteps = Math.max(2, (Constants.BOMB_FUSE_MS - 750) / msPerTile);
        return findTimedFirstStep(engine, gx, gy, hypo, msPerTile,
                (x, y) -> hypo[y][x] == INF_MS, false, maxSteps) != null;
    }

    private boolean shouldPlantHere(GameEngine engine, int gx, int gy, int radius, GameEngine.EnginePlayer enemy) {
        if (hasAdjacentSoftBlock(engine, gx, gy)) return true;
        if (enemy.alive && isTargetInBlastLine(engine, gx, gy, radius, enemy)) return true;
        return false;
    }

    private boolean isStepTileSafeAndWalkable(GameEngine engine, int tx, int ty, int[][] dangerTime, int bx, int by) {
        if (tx <= 0 || ty <= 0 || tx >= engine.getWidth() - 1 || ty >= engine.getHeight() - 1) return false;
        if (dangerTime[ty][tx] < INF_MS) return false;
        if (engine.getTile(tx, ty) != TileType.EMPTY) return false;
        if ((tx != bx || ty != by) && engine.findBombAt(tx, ty) != null) return false;
        return true;
    }

    // --- Smooth Corridor-Aligned Steering (Zero Snagging & Zero Jitter) ---

    private float centerToleranceFor(GameEngine.EnginePlayer p) {
        // Must exceed half of one tick's displacement so high-speed bots never overshoot and vibrate
        float halfTickStep = p.moveSpeed() * Constants.TICK_DT_SEC * 0.60f;
        return Math.max(0.08f, halfTickStep);
    }

    private boolean isCentered(GameEngine.EnginePlayer p, int gx, int gy, float tol) {
        return Math.abs(p.x - (gx + 0.5f)) <= tol && Math.abs(p.y - (gy + 0.5f)) <= tol;
    }

    private int steerToCenter(GameEngine.EnginePlayer p, int gx, int gy) {
        float tol = centerToleranceFor(p);
        float dx = (gx + 0.5f) - p.x;
        float dy = (gy + 0.5f) - p.y;
        int mask = 0;
        if (dx > tol) mask |= InputMask.RIGHT;
        else if (dx < -tol) mask |= InputMask.LEFT;
        if (dy > tol) mask |= InputMask.DOWN;
        else if (dy < -tol) mask |= InputMask.UP;
        return mask;
    }

    /**
     * Moves cleanly from current tile (bx, by) into cardinal neighbor (nx, ny).
     * First aligns on the perpendicular axis if misaligned beyond lane tolerance so the bot
     * NEVER catches its hitbox corner on an indestructible pillar!
     */
    private int steerTowardAdjacentTile(GameEngine.EnginePlayer p, int bx, int by, int nx, int ny) {
        if (nx == bx && ny == by) {
            return steerToCenter(p, bx, by);
        }
        float alignTol = Math.max(0.14f, centerToleranceFor(p) + 0.03f);
        float centerX = bx + 0.5f;
        float centerY = by + 0.5f;

        if (nx != bx) {
            // Moving horizontally: align Y with corridor center first if needed
            float dy = centerY - p.y;
            if (Math.abs(dy) > alignTol) {
                return dy > 0 ? InputMask.DOWN : InputMask.UP;
            }
            return nx > bx ? InputMask.RIGHT : InputMask.LEFT;
        } else {
            // Moving vertically: align X with corridor center first if needed
            float dx = centerX - p.x;
            if (Math.abs(dx) > alignTol) {
                return dx > 0 ? InputMask.RIGHT : InputMask.LEFT;
            }
            return ny > by ? InputMask.DOWN : InputMask.UP;
        }
    }

    // --- Timed BFS Pathfinding ---

    @FunctionalInterface
    private interface TilePredicate {
        boolean test(int x, int y);
    }

    private int[] findTimedFirstStep(GameEngine engine, int startX, int startY,
                                     int[][] dangerTime, int msPerTile,
                                     TilePredicate goal, boolean avoidAllDanger, int maxDepth) {
        int[] plan = findGoalAndFirstStep(engine, startX, startY, dangerTime, msPerTile, goal, avoidAllDanger, maxDepth);
        return plan == null ? null : new int[]{plan[0], plan[1]};
    }

    /**
     * Returns {firstStepX, firstStepY, goalX, goalY} or null.
     */
    private int[] findGoalAndFirstStep(GameEngine engine, int startX, int startY,
                                       int[][] dangerTime, int msPerTile,
                                       TilePredicate goal, boolean avoidAllDanger, int maxDepth) {
        int w = engine.getWidth();
        int h = engine.getHeight();
        boolean[][] visited = new boolean[h][w];
        int[][] firstX = new int[h][w];
        int[][] firstY = new int[h][w];

        // Queue element: {x, y, dist}
        Queue<int[]> q = new ArrayDeque<>();
        visited[startY][startX] = true;
        q.add(new int[]{startX, startY, 0});

        while (!q.isEmpty()) {
            int[] cur = q.poll();
            int cx = cur[0], cy = cur[1], dist = cur[2];

            if (dist > 0 && goal.test(cx, cy)) {
                return new int[]{firstX[cy][cx], firstY[cy][cx], cx, cy};
            }
            if (dist >= maxDepth) {
                continue;
            }

            int nextDist = dist + 1;
            // Arrival time + clearance margin (must pass completely through tile before detonation)
            int arrivalWithMarginMs = nextDist * msPerTile + 420;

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
                int cellTime = dangerTime[ny][nx];
                if (avoidAllDanger) {
                    if (cellTime < INF_MS) continue;
                } else {
                    // During escape: NEVER step into active flames or a tile that explodes before we leave it
                    if (cellTime <= arrivalWithMarginMs) continue;
                }

                visited[ny][nx] = true;
                if (dist == 0) {
                    firstX[ny][nx] = nx;
                    firstY[ny][nx] = ny;
                } else {
                    firstX[ny][nx] = firstX[cy][cx];
                    firstY[ny][nx] = firstY[cy][cx];
                }
                q.add(new int[]{nx, ny, nextDist});
            }
        }
        return null;
    }

    private int[] findMaxSafetyStep(GameEngine engine, int startX, int startY, int[][] dangerTime, int msPerTile) {
        int bestScore = dangerTime[startY][startX];
        int[] best = null;
        for (int[] d : DIRS) {
            int nx = startX + d[0];
            int ny = startY + d[1];
            if (engine.getTile(nx, ny) != TileType.EMPTY || engine.findBombAt(nx, ny) != null) continue;
            if (dangerTime[ny][nx] > msPerTile + 100 && dangerTime[ny][nx] > bestScore) {
                bestScore = dangerTime[ny][nx];
                best = new int[]{nx, ny};
            }
        }
        return best;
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
}
