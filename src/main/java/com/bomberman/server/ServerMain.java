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
                case "-h", "--help" -> {
                    printUsage();
                    return;
                }
                case "--tcp" -> tcpPort = parsePort("--tcp", nextArg(args, ++i, "--tcp"));
                case "--udp" -> udpPort = parsePort("--udp", nextArg(args, ++i, "--udp"));
                case "--discovery" -> discoveryPort = parsePort("--discovery", nextArg(args, ++i, "--discovery"));
                case "--name" -> serverName = nextArg(args, ++i, "--name");
                case "--db" -> dbPath = Path.of(nextArg(args, ++i, "--db"));
                case "--key" -> keyPath = Path.of(nextArg(args, ++i, "--key"));
                default -> System.err.println("[SERVER] Warning: unknown CLI argument ignored: " + args[i]);
            }
        }

        BombermanServer server = new BombermanServer(serverName, tcpPort, udpPort, discoveryPort, dbPath, keyPath);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "server-shutdown-hook"));
        server.start();
    }

    private static String nextArg(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for option " + flag);
        }
        return args[index];
    }

    private static int parsePort(String flag, String raw) {
        int port = Integer.parseInt(raw);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port for " + flag + " must be in range 1..65535, got: " + port);
        }
        return port;
    }

    private static void printUsage() {
        System.out.println("Bomberman Authoritative 1v1 Server");
        System.out.println("Usage: ServerMain [--tcp 9000] [--udp 9001] [--discovery 9002] [--name \"Arena\"] [--db bomberman.db] [--key server.key]");
    }
}
