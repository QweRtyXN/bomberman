package com.bomberman.shared.model;

public enum TransportMode {
    HYBRID_UDP(0),
    TCP_ONLY(1);

    private final byte code;

    TransportMode(int code) {
        this.code = (byte) code;
    }

    public byte getCode() {
        return code;
    }

    public static TransportMode fromCode(int code) {
        return code == 1 ? TCP_ONLY : HYBRID_UDP;
    }
}
