package com.bomberman.shared.protocol;

public final class PacketFlags {
    private PacketFlags() {}

    public static final int NONE = 0x0000;
    public static final int UDP = 0x0001;
    public static final int SPECTATOR = 0x0002;
    public static final int RELIABLE = 0x0004;
}
