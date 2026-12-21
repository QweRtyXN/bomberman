package com.bomberman.shared;

public final class Constants {
    private Constants() {}

    // Network defaults
    public static final int DEFAULT_TCP_PORT = 9000;
    public static final int DEFAULT_UDP_PORT = 9001;
    public static final int DEFAULT_DISCOVERY_PORT = 9002;
    public static final String DEFAULT_HOST = "127.0.0.1";

    // Protocol framing
    public static final int PROTOCOL_MAGIC = 0x424D; // "BM"
    public static final int PROTOCOL_VERSION = 1;
    public static final int HEADER_SIZE = 12;
    public static final int MAX_TCP_PAYLOAD = 65535;
    public static final int MAX_UDP_PACKET_SIZE = 1200; // Safely below Ethernet MTU (1500)
    public static final int UDP_RECEIVE_BUFFER_SIZE = 4096;

    // Server safety limits
    public static final long SESSION_IDLE_TIMEOUT_MS = 60_000L;
    public static final int MAX_ACTIVE_ROOMS = 50;
    public static final int MAX_CLIENT_CONNECTIONS = 128;

    // Arena dimensions (classic odd Bomberman grid)
    public static final int MAP_WIDTH = 13;
    public static final int MAP_HEIGHT = 11;

    // Simulation timing
    public static final int TICK_RATE_HZ = 60;
    public static final int TICK_INTERVAL_MS = 1000 / TICK_RATE_HZ; // ~16 ms
    public static final float TICK_DT_SEC = 1.0f / TICK_RATE_HZ;

    // Gameplay tuning
    public static final float PLAYER_HITBOX_SIZE = 0.68f;
    public static final float PLAYER_HALF_SIZE = PLAYER_HITBOX_SIZE / 2.0f;
    public static final float PLAYER_BASE_SPEED = 3.6f; // tiles/sec
    public static final float PLAYER_SPEED_BONUS_STEP = 0.55f;
    public static final int MAX_SPEED_LEVEL = 3;
    public static final int DEFAULT_MAX_BOMBS = 1;
    public static final int LIMIT_MAX_BOMBS = 5;
    public static final int DEFAULT_BLAST_RADIUS = 2;
    public static final int LIMIT_BLAST_RADIUS = 6;
    public static final int BOMB_FUSE_MS = 2500;
    public static final int FLAME_DURATION_MS = 500;
    public static final int ROUND_DURATION_MS = 120_000;
    public static final int SUDDEN_DEATH_START_MS = 30_000;
    public static final int SUDDEN_DEATH_STEP_MS = 1200;
    public static final int ROUND_INTERMISSION_MS = 2500;

    // Scoring
    public static final int SCORE_BLOCK_DESTROYED = 10;
    public static final int SCORE_BONUS_PICKUP = 25;
    public static final int SCORE_CHAIN_REACTION = 50;
    public static final int SCORE_ROUND_WIN = 100;
    public static final int SCORE_MATCH_WIN = 300;

    // Error codes
    public static final int ERR_BAD_PACKET = 100;
    public static final int ERR_AUTH = 200;
    public static final int ERR_ROOM = 300;
    public static final int ERR_RATE_LIMIT = 400;
    public static final int ERR_INTERNAL = 500;
}
