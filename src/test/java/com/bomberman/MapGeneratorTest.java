package com.bomberman;
 
import com.bomberman.server.game.MapGenerator;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.TileType;
import java.util.Random;
import static com.bomberman.TestRunner.*;
 
public final class MapGeneratorTest {
    private MapGeneratorTest() {}
 
    public static void runAll() {
        int w = Constants.MAP_WIDTH;
        int h = Constants.MAP_HEIGHT;
        int[] densities = {30, 50, 65, 80};
        for (int seed = 0; seed < 50; seed++) {
            int density = densities[seed % densities.length];
            byte[] map = MapGenerator.generate(w, h, density, new Random(seed));
            assertEquals(w * h, map.length, "Map length seed=" + seed);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    TileType t = TileType.fromCode(map[y * w + x] & 0xFF);
                    boolean border = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                    boolean pillar = (x % 2 == 0 && y % 2 == 0);
                    if (border || pillar) {
                        assertEquals(TileType.SOLID, t, "Solid invariant at " + x + "," + y);
                    } else if (MapGenerator.isSpawnSafeZone(x, y, w, h)) {
                        assertEquals(TileType.EMPTY, t, "Safe spawn at " + x + "," + y);
                    }
                }
            }
        }
    }
}
