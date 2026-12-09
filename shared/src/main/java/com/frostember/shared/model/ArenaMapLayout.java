package com.frostember.shared.model;

import com.frostember.shared.net.Protocol;
import java.util.Random;

/**
 * Deterministic seeded random PvP arena map layout shared identically between
 * the dedicated ArenaServer and Android game client.
 */
public class ArenaMapLayout {
    public static final int TILE_FLOOR = 0;
    public static final int TILE_WALL = 1;
    public static final int TILE_PILLAR = 2;
    public static final int TILE_ICE_PATCH = 3;
    public static final int TILE_LAVA_CRACK = 4; // Damages ground units; Angel flies safely!
    public static final int TILE_SPEED_RUNE = 5;
    public static final int TILE_HEAL_PAD = 6;

    public final int size = Protocol.ARENA_MAP_TILES;
    public final int[][] tiles;
    public final long seed;

    public ArenaMapLayout(long seed) {
        this.seed = seed;
        this.tiles = new int[size][size];
        generate();
    }

    private void generate() {
        Random rng = new Random(seed);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (x <= 1 || y <= 1 || x >= size - 2 || y >= size - 2) {
                    tiles[y][x] = TILE_WALL;
                } else {
                    tiles[y][x] = TILE_FLOOR;
                }
            }
        }

        // Symmetrical + randomized arena obstacles, ice sheets, speed runes, and lava hazards
        int pillars = 10 + rng.nextInt(8);
        for (int i = 0; i < pillars; i++) {
            int px = 5 + rng.nextInt(size - 10);
            int py = 5 + rng.nextInt(size - 10);
            if (Math.abs(px - size / 2) < 4 && Math.abs(py - size / 2) < 4) continue;
            tiles[py][px] = TILE_PILLAR;
            if (rng.nextFloat() < 0.45f) tiles[py][px + 1] = TILE_PILLAR;
        }

        int patches = 14 + rng.nextInt(10);
        for (int i = 0; i < patches; i++) {
            int cx = 4 + rng.nextInt(size - 8);
            int cy = 4 + rng.nextInt(size - 8);
            int kind = rng.nextBoolean() ? TILE_ICE_PATCH : TILE_LAVA_CRACK;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (tiles[cy + dy][cx + dx] == TILE_FLOOR && rng.nextFloat() < 0.72f) {
                        tiles[cy + dy][cx + dx] = kind;
                    }
                }
            }
        }

        // Four corner-ish Speed Runes & two mid-side Healing Pads
        tiles[8][size / 2] = TILE_HEAL_PAD;
        tiles[size - 9][size / 2] = TILE_HEAL_PAD;
        tiles[8][8] = TILE_SPEED_RUNE;
        tiles[size - 9][8] = TILE_SPEED_RUNE;
        tiles[8][size - 9] = TILE_SPEED_RUNE;
        tiles[size - 9][size - 9] = TILE_SPEED_RUNE;

        // Clear center drop plaza so 30s drops & spawns are never blocked
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                tiles[size / 2 + dy][size / 2 + dx] = TILE_FLOOR;
            }
        }
    }

    public boolean isSolid(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= size || ty >= size) return true;
        int t = tiles[ty][tx];
        return t == TILE_WALL || t == TILE_PILLAR;
    }

    public boolean isSolidWorld(float wx, float wy) {
        int tx = (int) Math.floor(wx / Protocol.TILE_SIZE);
        int ty = (int) Math.floor(wy / Protocol.TILE_SIZE);
        return isSolid(tx, ty);
    }

    public float[] randomOpenWorldPos(Random rng) {
        for (int attempt = 0; attempt < 80; attempt++) {
            int tx = 4 + rng.nextInt(size - 8);
            int ty = 4 + rng.nextInt(size - 8);
            if (!isSolid(tx, ty) && tiles[ty][tx] != TILE_LAVA_CRACK) {
                return new float[] {
                    (tx + 0.5f) * Protocol.TILE_SIZE,
                    (ty + 0.5f) * Protocol.TILE_SIZE
                };
            }
        }
        return new float[] { size * 0.5f * Protocol.TILE_SIZE, size * 0.5f * Protocol.TILE_SIZE };
    }
}
