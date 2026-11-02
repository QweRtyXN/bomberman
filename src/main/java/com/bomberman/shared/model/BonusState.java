package com.bomberman.shared.model;

public record BonusState(
        int gridX,
        int gridY,
        BonusType type
) {}
