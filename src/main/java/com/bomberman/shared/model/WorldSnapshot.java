package com.bomberman.shared.model;

import java.util.List;

public record WorldSnapshot(
        int roomId,
        long serverTick,
        int roundNumber,
        int roundsToWin,
        int roundTimeLeftMs,
        boolean suddenDeathActive,
        int mapWidth,
        int mapHeight,
        byte[] tiles,
        List<PlayerState> players,
        List<BombState> bombs,
        List<FlameState> flames,
        List<BonusState> bonuses
) {
    public TileType tileAt(int x, int y) {
        if (x < 0 || y < 0 || x >= mapWidth || y >= mapHeight) {
            return TileType.SOLID;
        }
        return TileType.fromCode(tiles[y * mapWidth + x] & 0xFF);
    }
}
