package com.bomberman.shared.model;

public record PlayerState(
        int slot,
        float x,
        float y,
        boolean alive,
        int roundsWon,
        int maxBombs,
        int activeBombs,
        int blastRadius,
        int speedLevel,
        int score,
        int facingDir
) {}
