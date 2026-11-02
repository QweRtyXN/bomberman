package com.bomberman.shared.model;

public enum RoomStatus {
    WAITING(0),
    PLAYING(1),
    FINISHED(2);

    private final byte code;

    RoomStatus(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static RoomStatus fromCode(int code) {
        return switch (code) {
            case 1 -> PLAYING;
            case 2 -> FINISHED;
            default -> WAITING;
        };
    }
}
