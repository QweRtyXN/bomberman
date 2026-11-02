package com.bomberman.shared.model;

public record ChatMessage(
        ChatChannel channel,
        int roomId,
        String senderName,
        RoomRole senderRole,
        long timestampMs,
        String text
) {}
