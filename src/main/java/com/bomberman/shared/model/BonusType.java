package com.bomberman.shared.model;

public enum BonusType {
    EXTRA_BOMB(1),
    BLAST_RADIUS(2),
    SPEED_UP(3);

    private final byte code;

    BonusType(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static BonusType fromCode(int code) {
        return switch (code) {
            case 1 -> EXTRA_BOMB;
            case 2 -> BLAST_RADIUS;
            case 3 -> SPEED_UP;
            default -> EXTRA_BOMB;
        };
    }
}
