package com.bomberman.shared.model;

public record MatchSummary(
        int roomId,
        int roundNumber,
        int winnerSlot,
        String winnerName,
        int p1RoundsWon,
        int p2RoundsWon,
        int p1Score,
        int p2Score,
        String reason
) {}
