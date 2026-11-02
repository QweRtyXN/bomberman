package com.bomberman.shared.model;

public enum ChatChannel {
    GLOBAL(0),
    ROOM(1);

    private final byte code;

    ChatChannel(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static ChatChannel fromCode(int code) {
        return code == 1 ? ROOM : GLOBAL;
    }
}
