package com.bomberman.shared.model;

public record BombState(
        int gridX,
        int gridY,
        int ownerSlot,
        int radius,
        int fuseLeftMs
) {}
