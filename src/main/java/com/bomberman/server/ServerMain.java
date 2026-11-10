package com.bomberman.server;

import com.bomberman.shared.Constants;

import java.nio.file.Path;

/**
 * CLI entry point for the standalone authoritative Bomberman server.
 * Usage: java ... com.bomberman.server.ServerMain [--tcp 9000] [--udp 9001] [--discovery 9002] [--name "Bomberman"] [--db bomberman.db]
 */
public final class ServerMain {
    public static void main(String[] args) throws Exception {
        int tcpPort = Constants.DEFAULT_TCP_PORT;
        int udpPort = Constants.DEFAULT_UDP_PORT;
        int discoveryPort = Constants.DEFAULT_DISCOVERY_PORT;
        String serverName = "Bomberman Arena Server";
        Path dbPath = Path.of("bomberman.db");
        Path keyPath = Path.of("server.key");

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--tcp" -> tcpPort = Integer.parseInt(args[++i]);
                case "--udp" -> udpPort = Integer.parseInt(args[++i]);
                case "--discovery" -> discoveryPort = Integer.parseInt(args[++i]);
                case "--name" -> serverName = args[++i];
                case "--db" -> dbPath = Path.of(args[++i]);
                case "--key" -> keyPath = Path.of(args[++i]);
                default -> {
                    // ignore unknown args
                }
            }
        }

        BombermanServer server = new BombermanServer(serverName, tcpPort, udpPort, discoveryPort, dbPath, keyPath);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "server-shutdown-hook"));
        server.start();
    }
}
