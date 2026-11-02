package com.bomberman.shared.model;

public enum TileType {
    EMPTY(0),
    SOLID(1),
    SOFT(2);

    private final byte code;

    TileType(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static TileType fromCode(int code) {
        return switch (code) {
            case 0 -> EMPTY;
            case 1 -> SOLID;
            case 2 -> SOFT;
            default -> EMPTY;
        };
    }
}
