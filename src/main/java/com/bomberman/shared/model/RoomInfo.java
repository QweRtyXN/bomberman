package com.bomberman.shared.model;

public record RoomInfo(
        int roomId,
        String roomName,
        GameMode mode,
        RoomStatus status,
        int playerCount,
        int maxPlayers,
        int spectatorCount,
        int roundsToWin,
        String player1Name,
        String player2Name
) {}
