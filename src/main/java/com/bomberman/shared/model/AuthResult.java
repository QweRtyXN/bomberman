package com.bomberman.shared.model;

public record AuthResult(
        boolean success,
        int userId,
        String username,
        String email,
        int totalScore,
        int wins,
        int losses,
        String message
) {}
