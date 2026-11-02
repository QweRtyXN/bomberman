package com.bomberman.shared.model;

public record DiscoveredServer(
        String host,
        String serverName,
        int tcpPort,
        int udpPort,
        int activeRooms,
        int onlinePlayers
) {}
