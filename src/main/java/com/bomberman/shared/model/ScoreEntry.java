package com.bomberman.shared.model;

public record ScoreEntry(
        String username,
        int totalScore,
        int bestMatchScore,
        int wins,
        int losses,
        int draws,
        int blocksDestroyed
) {}
