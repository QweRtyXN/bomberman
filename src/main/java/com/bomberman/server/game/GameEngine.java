package com.bomberman.server.game;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import java.util.*;

    /**
     * Выполняет один авторитарный шаг симуляции длительностью {@code dtMs} миллисекунд:
     * движение с Corner Assist, постановка бомб, сбор бонусов, взрывы с цепной реакцией и Sudden Death.
     *
     * @param p1InputMask битовая маска ввода игрока 1 ({@link InputMask})
     * @param p2InputMask битовая маска ввода игрока 2 ({@link InputMask})
     * @param dtMs        длительность тика в мс (по умолчанию 33 мс / 30 Гц)
     */

public class GameEngine {

    public static final class EnginePlayer {
        public final int slot;
        public float x;
        public float y;
        public boolean alive;
        public int roundsWon;
        public int maxBombs;
        public int blastRadius;
        public int speedLevel;
        public int score;
        public int facingDir; // 0=UP, 1=DOWN, 2=LEFT, 3=RIGHT

        // Per-match telemetry for achievements & stats
        public int blocksDestroyed;
        public int bombsPlaced;
        public int chainReactionsTriggered;
        public boolean prevBombKeyDown;

        public EnginePlayer(int slot) {
            this.slot = slot;
        }

        public float moveSpeed() {
            return Constants.PLAYER_BASE_SPEED + speedLevel * Constants.PLAYER_SPEED_BONUS_STEP;
        }
    }

    public static final class ActiveBomb {
        public final int id;
        public final int gridX;
        public final int gridY;
        public final int ownerSlot;
        public final int radius;
        public int fuseLeftMs;
        public int passThroughMask; // bitmask of player slots still overlapping this bomb on spawn
        public boolean detonated;

        public ActiveBomb(int id, int gx, int gy, int ownerSlot, int radius, int fuseLeftMs, int passThroughMask) {
            this.id = id;
            this.gridX = gx;
            this.gridY = gy;
            this.ownerSlot = ownerSlot;
            this.radius = radius;
            this.fuseLeftMs = fuseLeftMs;
            this.passThroughMask = passThroughMask;
        }
    }

    public static final class ActiveFlame {
        public final int gridX;
        public final int gridY;
        public int ttlMs;

        public ActiveFlame(int gridX, int gridY, int ttlMs) {
            this.gridX = gridX;
            this.gridY = gridY;
            this.ttlMs = ttlMs;
        }
    }

    public static final class ActiveBonus {
        public final int gridX;
        public final int gridY;
        public final BonusType type;

        public ActiveBonus(int gridX, int gridY, BonusType type) {
            this.gridX = gridX;
            this.gridY = gridY;
            this.type = type;
        }
    }

    public record TickOutcome(
            boolean roundEnded,
            int roundWinnerSlot, // 0, 1, or -1 (draw)
            String roundEndReason,
            boolean matchEnded,
            int matchWinnerSlot,
            String matchEndReason,
            List<Integer> chainReactionSlots
    ) {
        public static final TickOutcome NONE =
                new TickOutcome(false, -1, "", false, -1, "", List.of());
    }

    private final int width;
    private final int height;
    private final int roundsToWin;
    private final int softBlockPercent;
    private final Random random;

    private byte[] tiles;
    private final EnginePlayer[] players = new EnginePlayer[2];
    private final List<ActiveBomb> bombs = new ArrayList<>();
    private final List<ActiveFlame> flames = new ArrayList<>();
    private final List<ActiveBonus> bonuses = new ArrayList<>();

    private long serverTick;
    private int currentRound;
    private int roundTimeLeftMs;
    private boolean suddenDeathActive;
    private int suddenDeathCooldownMs;
    private List<int[]> suddenDeathSpiral;
    private int suddenDeathIndex;
    private boolean roundOver;
    private boolean matchOver;
    private int nextBombId = 1;

    public GameEngine(int roundsToWin, int softBlockPercent, Random random) {
        this(Constants.MAP_WIDTH, Constants.MAP_HEIGHT, roundsToWin, softBlockPercent, random);
    }

    public GameEngine(int width, int height, int roundsToWin, int softBlockPercent, Random random) {
        this.width = width;
        this.height = height;
        this.roundsToWin = Math.max(1, Math.min(5, roundsToWin));
        this.softBlockPercent = softBlockPercent;
        this.random = random;
        this.players[0] = new EnginePlayer(0);
        this.players[1] = new EnginePlayer(1);
        this.suddenDeathSpiral = buildSpiralOrder(width, height);
        startNewMatch();
    }

    public void startNewMatch() {
        serverTick = 0;
        currentRound = 0;
        matchOver = false;
        for (EnginePlayer p : players) {
            p.roundsWon = 0;
            p.score = 0;
            p.blocksDestroyed = 0;
            p.bombsPlaced = 0;
            p.chainReactionsTriggered = 0;
        }
        startNextRound();
    }

    public void startNextRound() {
        currentRound++;
        tiles = MapGenerator.generate(width, height, softBlockPercent, random);
        bombs.clear();
        flames.clear();
        bonuses.clear();
        roundTimeLeftMs = Constants.ROUND_DURATION_MS;
        suddenDeathActive = false;
        suddenDeathCooldownMs = 0;
        suddenDeathIndex = 0;
        roundOver = false;

        resetPlayerForRound(players[0], 1.5f, 1.5f, 3);
        resetPlayerForRound(players[1], width - 1.5f, height - 1.5f, 2);
    }

    /**
     * Allows deterministic map injection for unit testing.
     */
    public void setCustomMap(byte[] customTiles) {
        if (customTiles.length != width * height) {
            throw new IllegalArgumentException("Map size mismatch");
        }
        this.tiles = Arrays.copyOf(customTiles, customTiles.length);
    }

    /**
     * Allows deterministic bonus placement for unit testing.
     */
    public void spawnBonus(int gx, int gy, BonusType type) {
        bonuses.add(new ActiveBonus(gx, gy, type));
    }

    private void resetPlayerForRound(EnginePlayer p, float spawnX, float spawnY, int facing) {
        p.x = spawnX;
        p.y = spawnY;
        p.alive = true;
        p.maxBombs = Constants.DEFAULT_MAX_BOMBS;
        p.blastRadius = Constants.DEFAULT_BLAST_RADIUS;
        p.speedLevel = 0;
        p.facingDir = facing;
        p.prevBombKeyDown = false;
    }

    public TickOutcome step(int p1InputMask, int p2InputMask, int dtMs) {
        if (matchOver || roundOver) {
            return TickOutcome.NONE;
        }
        serverTick++;
        float dtSec = dtMs / 1000.0f;

        // 1. Process player movement and bomb placement
        int[] inputs = {p1InputMask, p2InputMask};
        for (int slot = 0; slot < 2; slot++) {
            EnginePlayer p = players[slot];
            if (!p.alive) continue;
            processMovement(p, inputs[slot], dtSec);
            boolean bombDown = InputMask.has(inputs[slot], InputMask.BOMB);
            if (bombDown && !p.prevBombKeyDown) {
                tryPlaceBomb(p);
            }
            p.prevBombKeyDown = bombDown;
        }

        // 2. Update pass-through flags for bombs (clear once player steps off)
        for (ActiveBomb b : bombs) {
            if (b.passThroughMask != 0) {
                for (int slot = 0; slot < 2; slot++) {
                    if ((b.passThroughMask & (1 << slot)) != 0) {
                        if (!playerOverlapsTile(players[slot], b.gridX, b.gridY)) {
                            b.passThroughMask &= ~(1 << slot);
                        }
                    }
                }
            }
        }

        // 3. Collect bonuses
        collectBonuses();

        // 4. Tick active flames & remove expired ones
        Iterator<ActiveFlame> flameIt = flames.iterator();
        while (flameIt.hasNext()) {
            ActiveFlame f = flameIt.next();
            f.ttlMs -= dtMs;
            if (f.ttlMs <= 0) {
                flameIt.remove();
            }
        }

        // 5. Tick bombs & detonate (with chain reactions)
        List<Integer> chainSlots = tickBombsAndExplode(dtMs);

        // 6. Tick round timer & Sudden Death collapsing walls
        roundTimeLeftMs = Math.max(0, roundTimeLeftMs - dtMs);
        if (roundTimeLeftMs <= Constants.SUDDEN_DEATH_START_MS) {
            suddenDeathActive = true;
            suddenDeathCooldownMs -= dtMs;
            if (suddenDeathCooldownMs <= 0 && suddenDeathIndex < suddenDeathSpiral.size()) {
                int[] cell = suddenDeathSpiral.get(suddenDeathIndex++);
                applySuddenDeathBlock(cell[0], cell[1]);
                suddenDeathCooldownMs = Constants.SUDDEN_DEATH_STEP_MS;
            }
        }

        // 7. Check player-vs-flame hazards
        for (EnginePlayer p : players) {
            if (!p.alive) continue;
            for (ActiveFlame f : flames) {
                if (playerOverlapsFlame(p, f.gridX, f.gridY)) {
                    p.alive = false;
                    break;
                }
            }
        }

        // 8. Evaluate round & match outcome
        boolean p0Alive = players[0].alive;
        boolean p1Alive = players[1].alive;

        if (!p0Alive || !p1Alive || roundTimeLeftMs == 0) {
            roundOver = true;
            int roundWinner;
            String reason;
            if (!p0Alive && !p1Alive) {
                roundWinner = -1;
                reason = "Взаимный подрыв! Ничья в раунде.";
            } else if (!p0Alive) {
                roundWinner = 1;
                players[1].roundsWon++;
                players[1].score += Constants.SCORE_ROUND_WIN;
                reason = "Игрок 1 попал в зону взрыва.";
            } else if (!p1Alive) {
                roundWinner = 0;
                players[0].roundsWon++;
                players[0].score += Constants.SCORE_ROUND_WIN;
                reason = "Игрок 2 попал в зону взрыва.";
            } else {
                // Time expired with both alive
                roundWinner = -1;
                reason = "Время раунда истекло — ничья.";
            }

            boolean isMatchEnd = false;
            int matchWinner = -1;
            String matchReason = "";
            if (players[0].roundsWon >= roundsToWin) {
                isMatchEnd = true;
                matchOver = true;
                matchWinner = 0;
                players[0].score += Constants.SCORE_MATCH_WIN;
                matchReason = "Победа по раундам (" + players[0].roundsWon + ":" + players[1].roundsWon + ")";
            } else if (players[1].roundsWon >= roundsToWin) {
                isMatchEnd = true;
                matchOver = true;
                matchWinner = 1;
                players[1].score += Constants.SCORE_MATCH_WIN;
                matchReason = "Победа по раундам (" + players[0].roundsWon + ":" + players[1].roundsWon + ")";
            }

            return new TickOutcome(true, roundWinner, reason, isMatchEnd, matchWinner, matchReason, chainSlots);
        }

        if (!chainSlots.isEmpty()) {
            return new TickOutcome(false, -1, "", false, -1, "", chainSlots);
        }
        return TickOutcome.NONE;
    }

    private void processMovement(EnginePlayer p, int mask, float dtSec) {
        float dx = 0f;
        float dy = 0f;
        if (InputMask.has(mask, InputMask.UP)) {
            dy -= 1f;
            p.facingDir = 0;
        }
        if (InputMask.has(mask, InputMask.DOWN)) {
            dy += 1f;
            p.facingDir = 1;
        }
        if (InputMask.has(mask, InputMask.LEFT)) {
            dx -= 1f;
            p.facingDir = 2;
        }
        if (InputMask.has(mask, InputMask.RIGHT)) {
            dx += 1f;
            p.facingDir = 3;
        }
        if (dx == 0f && dy == 0f) {
            return;
        }

        // Normalize diagonal so speed isn't sqrt(2) faster
        if (dx != 0f && dy != 0f) {
            float inv = 0.70710678f;
            dx *= inv;
            dy *= inv;
        }

        float dist = p.moveSpeed() * dtSec;

        // Move X with corner assist
        if (dx != 0f) {
            float nx = p.x + dx * dist;
            if (!collidesWithWorld(nx, p.y, p.slot)) {
                p.x = nx;
            } else if (dy == 0f) {
                // Corner-assist: nudge toward corridor center if slightly misaligned
                float targetY = (float) Math.floor(p.y) + 0.5f;
                float diffY = targetY - p.y;
                if (Math.abs(diffY) > 0.01f && Math.abs(diffY) < 0.36f) {
                    float stepY = Math.signum(diffY) * Math.min(Math.abs(diffY), dist);
                    if (!collidesWithWorld(p.x, p.y + stepY, p.slot)) {
                        p.y += stepY;
                    }
                }
            }
        }

        // Move Y with corner assist
        if (dy != 0f) {
            float ny = p.y + dy * dist;
            if (!collidesWithWorld(p.x, ny, p.slot)) {
                p.y = ny;
            } else if (dx == 0f) {
                float targetX = (float) Math.floor(p.x) + 0.5f;
                float diffX = targetX - p.x;
                if (Math.abs(diffX) > 0.01f && Math.abs(diffX) < 0.36f) {
                    float stepX = Math.signum(diffX) * Math.min(Math.abs(diffX), dist);
                    if (!collidesWithWorld(p.x + stepX, p.y, p.slot)) {
                        p.x += stepX;
                    }
                }
            }
        }
    }

    public boolean collidesWithWorld(float cx, float cy, int playerSlot) {
        float eps = 0.001f;
        float minX = cx - Constants.PLAYER_HALF_SIZE + eps;
        float maxX = cx + Constants.PLAYER_HALF_SIZE - eps;
        float minY = cy - Constants.PLAYER_HALF_SIZE + eps;
        float maxY = cy + Constants.PLAYER_HALF_SIZE - eps;

        int tx0 = (int) Math.floor(minX);
        int tx1 = (int) Math.floor(maxX);
        int ty0 = (int) Math.floor(minY);
        int ty1 = (int) Math.floor(maxY);

        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                if (isTileBlockedForPlayer(tx, ty, playerSlot)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isTileBlockedForPlayer(int tx, int ty, int playerSlot) {
        if (tx < 0 || ty < 0 || tx >= width || ty >= height) {
            return true;
        }
        TileType tile = TileType.fromCode(tiles[ty * width + tx] & 0xFF);
        if (tile == TileType.SOLID || tile == TileType.SOFT) {
            return true;
        }
        for (ActiveBomb b : bombs) {
            if (!b.detonated && b.gridX == tx && b.gridY == ty) {
                if ((b.passThroughMask & (1 << playerSlot)) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean tryPlaceBomb(EnginePlayer p) {
        if (!p.alive || roundOver || matchOver) {
            return false;
        }
        int activeOwn = countActiveBombs(p.slot);
        if (activeOwn >= p.maxBombs) {
            return false;
        }
        int gx = (int) Math.floor(p.x);
        int gy = (int) Math.floor(p.y);
        if (gx <= 0 || gy <= 0 || gx >= width - 1 || gy >= height - 1) {
            return false;
        }
        if (getTile(gx, gy) != TileType.EMPTY) {
            return false;
        }
        if (findBombAt(gx, gy) != null) {
            return false;
        }

        int passMask = 0;
        for (int slot = 0; slot < 2; slot++) {
            if (players[slot].alive && playerOverlapsTile(players[slot], gx, gy)) {
                passMask |= (1 << slot);
            }
        }
        bombs.add(new ActiveBomb(nextBombId++, gx, gy, p.slot, p.blastRadius, Constants.BOMB_FUSE_MS, passMask));
        p.bombsPlaced++;
        return true;
    }

    private List<Integer> tickBombsAndExplode(int dtMs) {
        Queue<ActiveBomb> toDetonate = new ArrayDeque<>();
        for (ActiveBomb b : bombs) {
            b.fuseLeftMs -= dtMs;
            if (b.fuseLeftMs <= 0 && !b.detonated) {
                toDetonate.add(b);
            }
        }

        List<Integer> chainSlots = new ArrayList<>();
        int[][] dirs = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};

        while (!toDetonate.isEmpty()) {
            ActiveBomb b = toDetonate.poll();
            if (b.detonated) continue;
            b.detonated = true;

            addOrRefreshFlame(b.gridX, b.gridY);
            EnginePlayer owner = players[b.ownerSlot];

            for (int[] d : dirs) {
                for (int step = 1; step <= b.radius; step++) {
                    int nx = b.gridX + d[0] * step;
                    int ny = b.gridY + d[1] * step;
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) {
                        break;
                    }
                    TileType t = getTile(nx, ny);
                    if (t == TileType.SOLID) {
                        break;
                    }
                    if (t == TileType.SOFT) {
                        setTile(nx, ny, TileType.EMPTY);
                        addOrRefreshFlame(nx, ny);
                        owner.blocksDestroyed++;
                        owner.score += Constants.SCORE_BLOCK_DESTROYED;
                        maybeSpawnBonus(nx, ny);
                        break; // Blast stops on destructible block
                    }

                    // EMPTY cell
                    addOrRefreshFlame(nx, ny);

                    // Chain reaction check
                    ActiveBomb chained = findBombAt(nx, ny);
                    if (chained != null && !chained.detonated) {
                        chained.fuseLeftMs = 0;
                        toDetonate.add(chained);
                        owner.chainReactionsTriggered++;
                        owner.score += Constants.SCORE_CHAIN_REACTION;
                        if (!chainSlots.contains(owner.slot)) {
                            chainSlots.add(owner.slot);
                        }
                    }
                }
            }
        }

        bombs.removeIf(b -> b.detonated);
        return chainSlots;
    }

    private void addOrRefreshFlame(int gx, int gy) {
        for (ActiveFlame f : flames) {
            if (f.gridX == gx && f.gridY == gy) {
                f.ttlMs = Math.max(f.ttlMs, Constants.FLAME_DURATION_MS);
                return;
            }
        }
        flames.add(new ActiveFlame(gx, gy, Constants.FLAME_DURATION_MS));
    }

    private void maybeSpawnBonus(int gx, int gy) {
        if (random.nextInt(100) < 32) {
            BonusType[] types = BonusType.values();
            BonusType chosen = types[random.nextInt(types.length)];
            bonuses.add(new ActiveBonus(gx, gy, chosen));
        }
    }

    private void collectBonuses() {
        Iterator<ActiveBonus> it = bonuses.iterator();
        while (it.hasNext()) {
            ActiveBonus bonus = it.next();
            for (EnginePlayer p : players) {
                if (!p.alive) continue;
                int pgx = (int) Math.floor(p.x);
                int pgy = (int) Math.floor(p.y);
                if (pgx == bonus.gridX && pgy == bonus.gridY) {
                    applyBonus(p, bonus.type);
                    it.remove();
                    break;
                }
            }
        }
    }

    private void applyBonus(EnginePlayer p, BonusType type) {
        p.score += Constants.SCORE_BONUS_PICKUP;
        switch (type) {
            case EXTRA_BOMB -> p.maxBombs = Math.min(Constants.LIMIT_MAX_BOMBS, p.maxBombs + 1);
            case BLAST_RADIUS -> p.blastRadius = Math.min(Constants.LIMIT_BLAST_RADIUS, p.blastRadius + 1);
            case SPEED_UP -> p.speedLevel = Math.min(Constants.MAX_SPEED_LEVEL, p.speedLevel + 1);
        }
    }

    private void applySuddenDeathBlock(int gx, int gy) {
        setTile(gx, gy, TileType.SOLID);
        bombs.removeIf(b -> b.gridX == gx && b.gridY == gy);
        bonuses.removeIf(b -> b.gridX == gx && b.gridY == gy);
        for (EnginePlayer p : players) {
            if (p.alive && playerOverlapsTile(p, gx, gy)) {
                p.alive = false;
            }
        }
    }

    private boolean playerOverlapsTile(EnginePlayer p, int gx, int gy) {
        float eps = 0.01f;
        return (p.x + Constants.PLAYER_HALF_SIZE - eps) > gx
                && (p.x - Constants.PLAYER_HALF_SIZE + eps) < (gx + 1)
                && (p.y + Constants.PLAYER_HALF_SIZE - eps) > gy
                && (p.y - Constants.PLAYER_HALF_SIZE + eps) < (gy + 1);
    }

    private boolean playerOverlapsFlame(EnginePlayer p, int gx, int gy) {
        float inset = 0.12f;
        return (p.x + Constants.PLAYER_HALF_SIZE) > (gx + inset)
                && (p.x - Constants.PLAYER_HALF_SIZE) < (gx + 1 - inset)
                && (p.y + Constants.PLAYER_HALF_SIZE) > (gy + inset)
                && (p.y - Constants.PLAYER_HALF_SIZE) < (gy + 1 - inset);
    }

    private List<int[]> buildSpiralOrder(int w, int h) {
        List<int[]> order = new ArrayList<>();
        int left = 1, right = w - 2, top = 1, bottom = h - 2;
        while (left <= right && top <= bottom) {
            for (int x = left; x <= right; x++) order.add(new int[]{x, top});
            top++;
            for (int y = top; y <= bottom; y++) order.add(new int[]{right, y});
            right--;
            if (top <= bottom) {
                for (int x = right; x >= left; x--) order.add(new int[]{x, bottom});
                bottom--;
            }
            if (left <= right) {
                for (int y = bottom; y >= top; y--) order.add(new int[]{left, y});
                left++;
            }
        }
        return order;
    }

    public int countActiveBombs(int ownerSlot) {
        int count = 0;
        for (ActiveBomb b : bombs) {
            if (!b.detonated && b.ownerSlot == ownerSlot) count++;
        }
        return count;
    }

    public ActiveBomb findBombAt(int gx, int gy) {
        for (ActiveBomb b : bombs) {
            if (!b.detonated && b.gridX == gx && b.gridY == gy) return b;
        }
        return null;
    }

    public TileType getTile(int gx, int gy) {
        if (gx < 0 || gy < 0 || gx >= width || gy >= height) return TileType.SOLID;
        return TileType.fromCode(tiles[gy * width + gx] & 0xFF);
    }

    public void setTile(int gx, int gy, TileType type) {
        if (gx >= 0 && gy >= 0 && gx < width && gy < height) {
            tiles[gy * width + gx] = type.getCode();
        }
    }

    public WorldSnapshot buildSnapshot(int roomId) {
        List<PlayerState> ps = new ArrayList<>(2);
        for (EnginePlayer p : players) {
            ps.add(new PlayerState(
                    p.slot, p.x, p.y, p.alive, p.roundsWon,
                    p.maxBombs, countActiveBombs(p.slot), p.blastRadius,
                    p.speedLevel, p.score, p.facingDir
            ));
        }
        List<BombState> bs = new ArrayList<>(bombs.size());
        for (ActiveBomb b : bombs) {
            bs.add(new BombState(b.gridX, b.gridY, b.ownerSlot, b.radius, Math.max(0, b.fuseLeftMs)));
        }
        List<FlameState> fs = new ArrayList<>(flames.size());
        for (ActiveFlame f : flames) {
            fs.add(new FlameState(f.gridX, f.gridY, Math.max(0, f.ttlMs)));
        }
        List<BonusState> bns = new ArrayList<>(bonuses.size());
        for (ActiveBonus bn : bonuses) {
            bns.add(new BonusState(bn.gridX, bn.gridY, bn.type));
        }
        return new WorldSnapshot(
                roomId, serverTick, currentRound, roundsToWin,
                roundTimeLeftMs, suddenDeathActive, width, height,
                Arrays.copyOf(tiles, tiles.length), ps, bs, fs, bns
        );
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getRoundsToWin() { return roundsToWin; }
    public int getCurrentRound() { return currentRound; }
    public int getRoundTimeLeftMs() { return roundTimeLeftMs; }
    public boolean isRoundOver() { return roundOver; }
    public boolean isMatchOver() { return matchOver; }
    public EnginePlayer getPlayer(int slot) { return players[slot]; }
    public List<ActiveBomb> getBombs() { return Collections.unmodifiableList(bombs); }
    public List<ActiveFlame> getFlames() { return Collections.unmodifiableList(flames); }
    public List<ActiveBonus> getBonuses() { return Collections.unmodifiableList(bonuses); }
}
