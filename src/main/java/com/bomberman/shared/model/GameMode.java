package com.bomberman.shared.model;

public enum GameMode {
    PVP(0),
    PVE(1);

    private final byte code;

    GameMode(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static GameMode fromCode(int code) {
        return code == 1 ? PVE : PVP;
    }
}
