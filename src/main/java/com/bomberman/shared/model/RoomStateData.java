package com.bomberman.shared.model;

import java.util.List;

public record RoomStateData(
        int roomId,
        String roomName,
        GameMode mode,
        RoomStatus status,
        RoomRole yourRole,
        int yourSlot,
        int roundsToWin,
        String player1Name,
        boolean player1Ready,
        String player2Name,
        boolean player2Ready,
        List<String> spectators
) {}
