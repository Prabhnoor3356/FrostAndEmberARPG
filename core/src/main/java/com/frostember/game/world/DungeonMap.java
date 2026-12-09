package com.frostember.game.world;

import com.frostember.shared.net.Protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Procedural connected-room dungeon generator for the 12 Story Mode levels.
 * Includes start room, combat wave rooms, shrine/treasure side rooms, hazards
 * (over which Angels fly safely), and a final Boss arena room.
 */
public class DungeonMap {
    public static final int VOID = 0;
    public static final int FLOOR = 1;
    public static final int WALL = 2;
    public static final int PILLAR = 3;
    public static final int ICE_PATCH = 4;
    public static final int HAZARD_SPIKE = 5;
    public static final int DOOR_OPEN = 6;
    public static final int DOOR_LOCKED = 7;

    public enum RoomType { START, COMBAT, TREASURE, SHRINE, BOSS }

    public static class Room {
        public final int id;
        public final int tx, ty, tw, th; // tile bounds
        public final RoomType type;
        public boolean entered = false;
        public boolean cleared = false;
        public boolean waveSpawned = false;
        public int waveIndex = 0;
        public int maxWaves = 1;
        public final List<int[]> doorTiles = new ArrayList<>();

        public Room(int id, int tx, int ty, int tw, int th, RoomType type) {
            this.id = id;
            this.tx = tx;
            this.ty = ty;
            this.tw = tw;
            this.th = th;
            this.type = type;
            if (type == RoomType.START || type == RoomType.TREASURE || type == RoomType.SHRINE) {
                this.cleared = true;
            }
        }

        public float centerWorldX() { return (tx + tw * 0.5f) * Protocol.TILE_SIZE; }
        public float centerWorldY() { return (ty + th * 0.5f) * Protocol.TILE_SIZE; }

        public boolean containsWorld(float wx, float wy) {
            float x0 = (tx + 0.4f) * Protocol.TILE_SIZE;
            float y0 = (ty + 0.4f) * Protocol.TILE_SIZE;
            float x1 = (tx + tw - 0.4f) * Protocol.TILE_SIZE;
            float y1 = (ty + th - 0.4f) * Protocol.TILE_SIZE;
            return wx >= x0 && wx <= x1 && wy >= y0 && wy <= y1;
        }
    }

    public final int width = 96;
    public final int height = 96;
    public final int[][] tiles = new int[height][width];
    public final boolean[][] explored = new boolean[height][width];
    public final List<Room> rooms = new ArrayList<>();
    public Room startRoom;
    public Room bossRoom;

    public DungeonMap(int storyLevel, long seed) {
        generate(storyLevel, seed);
    }

    private void generate(int storyLevel, long seed) {
        Random rng = new Random(seed);
        int targetRooms = Math.min(8, 4 + storyLevel / 3);

        // Place main spine + optional side rooms with guaranteed spacing
        int curX = 12;
        int curY = 44;

        for (int i = 0; i < targetRooms; i++) {
            RoomType rt;
            int rw, rh;
            if (i == 0) {
                rt = RoomType.START;
                rw = 10; rh = 10;
            } else if (i == targetRooms - 1) {
                rt = RoomType.BOSS;
                rw = 16; rh = 15;
            } else if (i == targetRooms / 2 && rng.nextFloat() < 0.75f) {
                rt = RoomType.SHRINE;
                rw = 9; rh = 9;
            } else {
                rt = RoomType.COMBAT;
                rw = 12 + rng.nextInt(4);
                rh = 11 + rng.nextInt(4);
            }

            curX = Math.min(width - rw - 4, curX);
            curY = Math.max(6, Math.min(height - rh - 6, curY));
            Room room = new Room(i, curX, curY, rw, rh, rt);
            if (rt == RoomType.COMBAT) {
                room.maxWaves = storyLevel >= 6 ? 2 : 1;
            }
            carveRoom(room, rng);
            rooms.add(room);

            if (i > 0) {
                connectRooms(rooms.get(i - 1), room);
            }

            // Optional side Treasure room off a combat room
            if (rt == RoomType.COMBAT && rooms.size() < 9 && i == 1) {
                int tySide = (curY > 36) ? curY - 12 : curY + rh + 4;
                if (tySide > 4 && tySide + 8 < height - 4) {
                    Room treas = new Room(99, curX + 2, tySide, 8, 8, RoomType.TREASURE);
                    carveRoom(treas, rng);
                    connectRooms(room, treas);
                    rooms.add(treas);
                }
            }

            curX += rw + 4 + rng.nextInt(2);
            curY += rng.nextInt(13) - 6;
        }

        buildWallsAroundFloor();

        startRoom = rooms.get(0);
        for (Room r : rooms) {
            if (r.type == RoomType.BOSS) bossRoom = r;
        }
        if (bossRoom == null) bossRoom = rooms.get(rooms.size() - 1);
    }

    private void carveRoom(Room r, Random rng) {
        for (int y = r.ty; y < r.ty + r.th; y++) {
            for (int x = r.tx; x < r.tx + r.tw; x++) {
                tiles[y][x] = FLOOR;
            }
        }
        if (r.type == RoomType.COMBAT || r.type == RoomType.BOSS) {
            // Corner pillars for tactical cover
            if (r.tw >= 11 && r.th >= 11) {
                tiles[r.ty + 2][r.tx + 2] = PILLAR;
                tiles[r.ty + 2][r.tx + r.tw - 3] = PILLAR;
                tiles[r.ty + r.th - 3][r.tx + 2] = PILLAR;
                tiles[r.ty + r.th - 3][r.tx + r.tw - 3] = PILLAR;
            }
            // Floor hazards & ice sheets (Angels glide safely over spikes!)
            int decoCount = 4 + rng.nextInt(5);
            for (int i = 0; i < decoCount; i++) {
                int dx = r.tx + 3 + rng.nextInt(Math.max(1, r.tw - 6));
                int dy = r.ty + 3 + rng.nextInt(Math.max(1, r.th - 6));
                if (tiles[dy][dx] == FLOOR) {
                    tiles[dy][dx] = rng.nextFloat() < 0.45f ? HAZARD_SPIKE : ICE_PATCH;
                }
            }
        }
    }

    private void connectRooms(Room a, Room b) {
        int x1 = a.tx + a.tw / 2;
        int y1 = a.ty + a.th / 2;
        int x2 = b.tx + b.tw / 2;
        int y2 = b.ty + b.th / 2;

        int cx = x1;
        int cy = y1;
        while (cx != x2) {
            carveCorridorTile(cx, cy);
            cx += (x2 > cx) ? 1 : -1;
        }
        while (cy != y2) {
            carveCorridorTile(cx, cy);
            cy += (y2 > cy) ? 1 : -1;
        }
        carveCorridorTile(x2, y2);
    }

    private void carveCorridorTile(int cx, int cy) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = cx + dx;
                int ny = cy + dy;
                if (nx > 1 && ny > 1 && nx < width - 2 && ny < height - 2) {
                    if (tiles[ny][nx] == VOID) tiles[ny][nx] = FLOOR;
                }
            }
        }
    }

    private void buildWallsAroundFloor() {
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                if (tiles[y][x] == VOID) {
                    boolean adjFloor = false;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int t = tiles[y + dy][x + dx];
                            if (t == FLOOR || t == ICE_PATCH || t == HAZARD_SPIKE) {
                                adjFloor = true;
                            }
                        }
                    }
                    if (adjFloor) tiles[y][x] = WALL;
                }
            }
        }
    }

    public boolean isSolidWorld(float wx, float wy) {
        int tx = (int) Math.floor(wx / Protocol.TILE_SIZE);
        int ty = (int) Math.floor(wy / Protocol.TILE_SIZE);
        if (tx < 0 || ty < 0 || tx >= width || ty >= height) return true;
        int t = tiles[ty][tx];
        return t == VOID || t == WALL || t == PILLAR || t == DOOR_LOCKED;
    }

    public int tileAtWorld(float wx, float wy) {
        int tx = (int) Math.floor(wx / Protocol.TILE_SIZE);
        int ty = (int) Math.floor(wy / Protocol.TILE_SIZE);
        if (tx < 0 || ty < 0 || tx >= width || ty >= height) return VOID;
        return tiles[ty][tx];
    }

    public void revealAroundWorld(float wx, float wy, int radiusTiles) {
        int cx = (int) Math.floor(wx / Protocol.TILE_SIZE);
        int cy = (int) Math.floor(wy / Protocol.TILE_SIZE);
        for (int dy = -radiusTiles; dy <= radiusTiles; dy++) {
            for (int dx = -radiusTiles; dx <= radiusTiles; dx++) {
                int nx = cx + dx, ny = cy + dy;
                if (nx >= 0 && ny >= 0 && nx < width && ny < height) {
                    if (dx * dx + dy * dy <= radiusTiles * radiusTiles) {
                        explored[ny][nx] = true;
                    }
                }
            }
        }
    }
}
