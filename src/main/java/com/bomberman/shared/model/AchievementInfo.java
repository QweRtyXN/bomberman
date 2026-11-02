package com.bomberman.shared.model;

public record AchievementInfo(
        String code,
        String title,
        String description,
        boolean unlocked,
        long unlockedAtMs
) {}
