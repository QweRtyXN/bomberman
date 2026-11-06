package com.bomberman.server.game;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.TileType;

import java.util.Random;

/**
 * Generates classic odd-dimension Bomberman arenas with indestructible pillars,
 * configurable destructible brick density, and guaranteed safe L-shaped spawn corners.
 */
public final class MapGenerator {
    private MapGenerator() {}

    public static byte[] generate(int width, int height, int softBlockPercent, Random random) {
        int density = Math.max(20, Math.min(85, softBlockPercent));
        byte[] tiles = new byte[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean border = (x == 0 || y == 0 || x == width - 1 || y == height - 1);
                boolean pillar = (x % 2 == 0 && y % 2 == 0);
                if (border || pillar) {
                    tiles[y * width + x] = TileType.SOLID.getCode();
                } else if (isSpawnSafeZone(x, y, width, height)) {
                    tiles[y * width + x] = TileType.EMPTY.getCode();
                } else {
                    boolean soft = random.nextInt(100) < density;
                    tiles[y * width + x] = soft ? TileType.SOFT.getCode() : TileType.EMPTY.getCode();
                }
            }
        }
        return tiles;
    }

    public static byte[] generateDefault(int softBlockPercent, Random random) {
        return generate(Constants.MAP_WIDTH, Constants.MAP_HEIGHT, softBlockPercent, random);
    }

    public static boolean isSpawnSafeZone(int x, int y, int width, int height) {
        // Player 1 top-left L-zone: (1,1), (2,1), (1,2)
        if ((x == 1 && y == 1) || (x == 2 && y == 1) || (x == 1 && y == 2)) {
            return true;
        }
        // Player 2 bottom-right L-zone: (W-2,H-2), (W-3,H-2), (W-2,H-3)
        int rx = width - 2;
        int ry = height - 2;
        return (x == rx && y == ry) || (x == rx - 1 && y == ry) || (x == rx && y == ry - 1);
    }
}
