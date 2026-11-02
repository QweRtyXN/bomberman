package com.bomberman.shared.protocol;

public enum MsgType {
    // Session & transport (0x01 - 0x0A)
    HELLO(0x01),
    HELLO_ACK(0x02),
    PING(0x03),
    PONG(0x04),
    DISCONNECT(0x05),
    ERROR(0x06),
    UDP_BIND(0x07),
    UDP_BIND_ACK(0x08),
    DISCOVER_REQ(0x09),
    DISCOVER_RESP(0x0A),

    // Auth (0x10 - 0x13)
    REGISTER_REQ(0x10),
    LOGIN_REQ(0x11),
    AUTH_RESP(0x12),
    LOGOUT_REQ(0x13),

    // Lobby & Rooms (0x20 - 0x29)
    ROOM_LIST_REQ(0x20),
    ROOM_LIST_RESP(0x21),
    ROOM_CREATE_REQ(0x22),
    ROOM_JOIN_REQ(0x23),
    ROOM_LEAVE_REQ(0x24),
    ROOM_STATE_PUSH(0x25),
    PLAYER_READY_REQ(0x26),
    MATCH_START_PUSH(0x27),
    ROUND_END_PUSH(0x28),
    MATCH_END_PUSH(0x29),

    // Real-time gameplay (0x30 - 0x32)
    PLAYER_INPUT(0x30),
    WORLD_SNAPSHOT(0x31),
    SET_TRANSPORT_MODE(0x32),

    // Chat (0x40 - 0x41)
    CHAT_SEND(0x40),
    CHAT_BROADCAST(0x41),

    // Top-scores & achievements (0x50 - 0x54)
    TOP_SCORES_REQ(0x50),
    TOP_SCORES_RESP(0x51),
    ACHIEVEMENTS_REQ(0x52),
    ACHIEVEMENTS_RESP(0x53),
    ACHIEVEMENT_UNLOCKED_PUSH(0x54);

    private final int code;

    MsgType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static MsgType fromCode(int code) {
        for (MsgType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown MsgType opcode: 0x" + Integer.toHexString(code));
    }
}
