package com.bomberman.shared.model;

public final class InputMask {
    private InputMask() {}

    public static final int UP = 1;
    public static final int DOWN = 1 << 1;
    public static final int LEFT = 1 << 2;
    public static final int RIGHT = 1 << 3;
    public static final int BOMB = 1 << 4;

    public static boolean has(int mask, int flag) {
        return (mask & flag) != 0;
    }
}
