package com.bomberman.shared.model;

public enum RoomRole {
    PLAYER(0),
    SPECTATOR(1),
    SYSTEM(2);

    private final byte code;

    RoomRole(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static RoomRole fromCode(int code) {
        return switch (code) {
            case 1 -> SPECTATOR;
            case 2 -> SYSTEM;
            default -> PLAYER;
        };
    }
}
