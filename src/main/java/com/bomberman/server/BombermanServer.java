package com.bomberman.server;

import com.bomberman.server.network.ClientSession;
import com.bomberman.server.network.UdpDiscoveryLoop;
import com.bomberman.server.network.UdpServerLoop;
import com.bomberman.server.service.AchievementService;
import com.bomberman.server.service.AuthService;
import com.bomberman.server.service.ChatService;
import com.bomberman.server.service.RoomManager;
import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Authoritative multi-room Bomberman server built strictly on raw Java sockets:
 * - java.net.ServerSocket & java.net.Socket (TCP control channel + TCP-only fallback)
 * - java.net.DatagramSocket (UDP real-time gameplay channel)
 * - java.net.DatagramSocket with SO_BROADCAST (UDP LAN server discovery)
 */
public class BombermanServer {
    private final String serverName;
    private final int tcpPort;
    private final int udpPort;
    private final int discoveryPort;
    private final DatabaseManager db;
    private final AuthService authService;
    private final AchievementService achievementService;

    private final ConcurrentHashMap<Integer, ClientSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, ClientSession> activeUsersById = new ConcurrentHashMap<>();
    private final AtomicInteger nextSessionId = new AtomicInteger(1);
    private final SecureRandom tokenRandom = new SecureRandom();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ServerSocket tcpServerSocket;
    private UdpServerLoop udpServerLoop;
    private UdpDiscoveryLoop discoveryLoop;
    private RoomManager roomManager;
    private ChatService chatService;
    private ExecutorService clientReaderPool;
    private ScheduledExecutorService sessionWatchdog;
    private Thread acceptThread;
    private final long sessionIdleTimeoutMs;

    public BombermanServer(String serverName, int tcpPort, int udpPort, int discoveryPort,
                           Path dbPath, Path keyPath) {
        this(serverName, tcpPort, udpPort, discoveryPort, dbPath, keyPath, Constants.SESSION_IDLE_TIMEOUT_MS);
    }

    public BombermanServer(String serverName, int tcpPort, int udpPort, int discoveryPort,
                           Path dbPath, Path keyPath, long sessionIdleTimeoutMs) {
        this.serverName = serverName;
        this.tcpPort = tcpPort;
        this.udpPort = udpPort;
        this.discoveryPort = discoveryPort;
        this.sessionIdleTimeoutMs = Math.max(5_000L, sessionIdleTimeoutMs);
        this.db = new DatabaseManager(dbPath, keyPath);
        this.authService = new AuthService(db);
        this.achievementService = new AchievementService(db);
    }

    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) return;

        tcpServerSocket = new ServerSocket();
        tcpServerSocket.setReuseAddress(true);
        tcpServerSocket.bind(new InetSocketAddress(tcpPort));

        udpServerLoop = new UdpServerLoop(udpPort, this::handleUdpPacket);
        udpServerLoop.start();

        roomManager = new RoomManager(db, achievementService, udpServerLoop, this::broadcastRoomListToLobby);
        chatService = new ChatService(roomManager, achievementService);

        if (discoveryPort >= 0) {
            try {
                discoveryLoop = new UdpDiscoveryLoop(
                        discoveryPort,
                        serverName,
                        this::getActualTcpPort,
                        this::getActualUdpPort,
                        () -> roomManager.getActiveRoomCount(),
                        () -> activeUsersById.size()
                );
                discoveryLoop.start();
            } catch (SocketException se) {
                System.err.println("[SERVER] Warning: LAN Broadcast discovery port " + discoveryPort
                        + " busy (" + se.getMessage() + "), continuing without discovery.");
            }
        }

        clientReaderPool = Executors.newFixedThreadPool(Constants.MAX_CLIENT_CONNECTIONS, r -> {
            Thread t = new Thread(r, "tcp-client-reader");
            t.setDaemon(true);
            return t;
        });

        sessionWatchdog = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "session-idle-watchdog");
            t.setDaemon(true);
            return t;
        });
        sessionWatchdog.scheduleAtFixedRate(this::evictIdleSessions, 5, 5, TimeUnit.SECONDS);

        acceptThread = new Thread(this::acceptLoop, "tcp-accept-loop");
        acceptThread.setDaemon(false);
        acceptThread.start();

        System.out.printf("[SERVER] '%s' started - TCP:%d, UDP:%d, Broadcast:%d%n",
                serverName, getActualTcpPort(), getActualUdpPort(),
                discoveryLoop != null ? discoveryLoop.getLocalPort() : -1);
    }

    public int getActualTcpPort() {
        return tcpServerSocket != null ? tcpServerSocket.getLocalPort() : tcpPort;
    }

    public int getActualUdpPort() {
        return udpServerLoop != null ? udpServerLoop.getLocalPort() : udpPort;
    }

    public int getActualDiscoveryPort() {
        return discoveryLoop != null ? discoveryLoop.getLocalPort() : -1;
    }

    public int getSessionCount() {
        return sessions.size();
    }

    private void evictIdleSessions() {
        if (!running.get()) return;
        long now = System.currentTimeMillis();
        for (ClientSession s : sessions.values()) {
            if (!s.isClosed() && (now - s.getLastActivityMs()) > sessionIdleTimeoutMs) {
                System.out.println("[WATCHDOG] Evicting idle session #" + s.getSessionId()
                        + " (" + s.getRemoteAddressString() + ")");
                disconnectSession(s);
            }
        }
    }

    private void acceptLoop() {
        while (running.get() && !tcpServerSocket.isClosed()) {
            try {
                Socket clientSocket = tcpServerSocket.accept();
                if (sessions.size() >= Constants.MAX_CLIENT_CONNECTIONS) {
                    TcpSocketIO.gracefulClose(clientSocket);
                    continue;
                }
                int sid = nextSessionId.getAndIncrement();
                long udpToken = tokenRandom.nextLong();
                ClientSession session = new ClientSession(sid, udpToken, clientSocket);
                sessions.put(sid, session);
                System.out.println("[TCP] Connected session #" + sid + " from " + clientSocket.getRemoteSocketAddress());
                clientReaderPool.submit(() -> clientReadLoop(session));
            } catch (SocketException se) {
                if (running.get()) {
                    System.err.println("[TCP] Accept socket error: " + se.getMessage());
                }
                break;
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("[TCP] Accept error: " + e.getMessage());
                }
            }
        }
    }

    private void clientReadLoop(ClientSession session) {
        try {
            while (running.get() && !session.isClosed()) {
                Packet packet = TcpSocketIO.readPacket(session.getInputStream());
                if (packet == null) {
                    break; // Clean EOF
                }
                handleTcpPacket(session, packet);
            }
        } catch (IllegalArgumentException badFrame) {
            session.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(
                    Constants.ERR_BAD_PACKET, "Некорректный пакет: " + badFrame.getMessage()));
        } catch (IOException ignored) {
            // Remote socket closed or reset
        } finally {
            disconnectSession(session);
        }
    }

    private void handleTcpPacket(ClientSession session, Packet packet) {
        session.touchActivity();
        MsgType type = packet.header().msgType();
        byte[] payload = packet.payload();

        switch (type) {
            case HELLO -> {
                ProtocolCodec.HelloMsg hello = ProtocolCodec.decodeHello(payload);
                session.setTransportMode(hello.transportMode());
                session.sendTcp(MsgType.HELLO_ACK, ProtocolCodec.encodeHelloAck(
                        session.getSessionId(),
                        session.getUdpToken(),
                        getActualUdpPort(),
                        Constants.TICK_RATE_HZ
                ));
            }
            case PING -> {
                long ts = ProtocolCodec.decodePing(payload);
                session.sendTcp(MsgType.PONG, ProtocolCodec.encodePong(ts, System.currentTimeMillis()));
            }
            case DISCONNECT -> disconnectSession(session);
            case SET_TRANSPORT_MODE -> {
                TransportMode mode = ProtocolCodec.decodeSetTransportMode(payload);
                session.setTransportMode(mode);
            }
            case REGISTER_REQ -> {
                ProtocolCodec.RegisterReqMsg req = ProtocolCodec.decodeRegisterReq(payload);
                AuthResult res = authService.register(req.username(), req.password(), req.email());
                if (res.success()) {
                    bindAuthenticatedUser(session, res);
                }
                session.sendTcp(MsgType.AUTH_RESP, ProtocolCodec.encodeAuthResp(res));
            }
            case LOGIN_REQ -> {
                ProtocolCodec.LoginReqMsg req = ProtocolCodec.decodeLoginReq(payload);
                AuthResult res = authService.login(req.username(), req.password());
                if (res.success()) {
                    ClientSession existing = activeUsersById.putIfAbsent(res.userId(), session);
                    if (existing != null && existing != session) {
                        AuthResult dup = new AuthResult(false, 0, "", "", 0, 0, 0,
                                "Пользователь уже вошёл с другого клиента.");
                        session.sendTcp(MsgType.AUTH_RESP, ProtocolCodec.encodeAuthResp(dup));
                        return;
                    }
                    bindAuthenticatedUser(session, res);
                }
                session.sendTcp(MsgType.AUTH_RESP, ProtocolCodec.encodeAuthResp(res));
            }
            case LOGOUT_REQ -> {
                roomManager.leaveCurrentRoom(session);
                if (session.isAuthenticated()) {
                    activeUsersById.remove(session.getUserId(), session);
                    session.clearAuthentication();
                }
            }
            case ROOM_LIST_REQ -> {
                if (!requireAuth(session)) return;
                session.sendTcp(MsgType.ROOM_LIST_RESP, ProtocolCodec.encodeRoomListResp(roomManager.listRooms()));
            }
            case ROOM_CREATE_REQ -> {
                if (!requireAuth(session)) return;
                ProtocolCodec.RoomCreateReqMsg req = ProtocolCodec.decodeRoomCreateReq(payload);
                if (roomManager.createRoom(session, req.roomName(), req.roundsToWin(), req.softBlockPercent()) == null) {
                    session.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(
                            Constants.ERR_ROOM, "Достигнут лимит активных комнат на сервере."));
                }
            }
            case ROOM_JOIN_REQ -> {
                if (!requireAuth(session)) return;
                ProtocolCodec.RoomJoinReqMsg req = ProtocolCodec.decodeRoomJoinReq(payload);
                String err = roomManager.joinRoom(session, req.roomId(), req.role());
                if (err != null) {
                    session.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(Constants.ERR_ROOM, err));
                }
            }
            case ROOM_LEAVE_REQ -> {
                if (!requireAuth(session)) return;
                roomManager.leaveCurrentRoom(session);
                session.sendTcp(MsgType.ROOM_LIST_RESP, ProtocolCodec.encodeRoomListResp(roomManager.listRooms()));
            }
            case PLAYER_READY_REQ -> {
                if (!requireAuth(session)) return;
                boolean ready = ProtocolCodec.decodePlayerReadyReq(payload);
                roomManager.setPlayerReady(session, ready);
            }
            case PLAYER_INPUT -> {
                if (!requireAuth(session)) return;
                ProtocolCodec.PlayerInputMsg input = ProtocolCodec.decodePlayerInput(payload);
                roomManager.handleInput(session, input.roomId(), input.inputMask());
            }
            case CHAT_SEND -> {
                ProtocolCodec.ChatSendMsg chat = ProtocolCodec.decodeChatSend(payload);
                chatService.handleChat(session, chat.channel(), chat.text(), sessions.values());
            }
            case TOP_SCORES_REQ -> {
                int rawLimit = ProtocolCodec.decodeTopScoresReq(payload);
                int limit = Math.max(1, Math.min(100, rawLimit));
                List<ScoreEntry> scores = db.getTopScores(limit);
                session.sendTcp(MsgType.TOP_SCORES_RESP, ProtocolCodec.encodeTopScoresResp(scores));
            }
            case ACHIEVEMENTS_REQ -> {
                if (!requireAuth(session)) return;
                List<AchievementInfo> items = achievementService.getAllForUser(session.getUserId());
                session.sendTcp(MsgType.ACHIEVEMENTS_RESP, ProtocolCodec.encodeAchievementsResp(items));
            }
            default -> session.sendTcp(MsgType.ERROR,
                    ProtocolCodec.encodeError(Constants.ERR_BAD_PACKET, "Неподдерживаемый тип пакета: " + type));
        }
    }

    private void handleUdpPacket(Packet packet, InetSocketAddress sender) {
        MsgType type = packet.header().msgType();
        byte[] payload = packet.payload();

        switch (type) {
            case UDP_BIND -> {
                ProtocolCodec.UdpBindMsg bind = ProtocolCodec.decodeUdpBind(payload);
                ClientSession session = sessions.get(bind.sessionId());
                boolean accepted = session != null && !session.isClosed() && session.getUdpToken() == bind.udpToken();
                if (accepted) {
                    session.setUdpEndpoint(sender);
                    session.touchActivity();
                    System.out.println("[UDP] Bound session #" + session.getSessionId() + " to " + sender);
                }
                Packet ack = Packet.create(MsgType.UDP_BIND_ACK, PacketFlags.UDP,
                        packet.header().seqNum(), ProtocolCodec.encodeUdpBindAck(bind.sessionId(), accepted));
                udpServerLoop.sendPacket(ack, sender);
            }
            case PING -> {
                long ts = ProtocolCodec.decodePing(payload);
                Packet pong = Packet.create(MsgType.PONG, PacketFlags.UDP,
                        packet.header().seqNum(), ProtocolCodec.encodePong(ts, System.currentTimeMillis()));
                udpServerLoop.sendPacket(pong, sender);
            }
            case PLAYER_INPUT -> {
                ProtocolCodec.PlayerInputMsg input = ProtocolCodec.decodePlayerInput(payload);
                ClientSession session = sessions.get(input.sessionId());
                if (session == null || !session.isAuthenticated() || !session.isUdpBound()) {
                    return;
                }
                if (!sender.equals(session.getUdpEndpoint())) {
                    return; // Reject spoofed UDP packets from unbound address
                }
                if (!session.acceptUdpSeq(packet.header().seqNum())) {
                    return; // Drop out-of-order or duplicate datagram
                }
                session.touchActivity();
                roomManager.handleInput(session, input.roomId(), input.inputMask());
            }
            default -> {
                // Ignore unsupported UDP opcodes
            }
        }
    }

    private void bindAuthenticatedUser(ClientSession session, AuthResult res) {
        if (session.isAuthenticated()) {
            activeUsersById.remove(session.getUserId(), session);
        }
        session.setAuthenticatedUser(res.userId(), res.username(), res.email());
        activeUsersById.put(res.userId(), session);
    }

    private boolean requireAuth(ClientSession session) {
        if (!session.isAuthenticated()) {
            session.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(Constants.ERR_AUTH, "Сначала выполните вход."));
            return false;
        }
        return true;
    }

    private void broadcastRoomListToLobby() {
        byte[] payload = ProtocolCodec.encodeRoomListResp(roomManager.listRooms());
        for (ClientSession s : sessions.values()) {
            if (s.isAuthenticated() && s.getCurrentRoomId() == 0 && !s.isClosed()) {
                s.sendTcp(MsgType.ROOM_LIST_RESP, payload);
            }
        }
    }

    private void disconnectSession(ClientSession session) {
        if (sessions.remove(session.getSessionId(), session)) {
            roomManager.leaveCurrentRoom(session);
            if (session.isAuthenticated()) {
                activeUsersById.remove(session.getUserId(), session);
            }
            session.close();
            System.out.println("[TCP] Disconnected session #" + session.getSessionId());
        }
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) return;
        for (ClientSession s : sessions.values()) {
            s.close();
        }
        sessions.clear();
        activeUsersById.clear();
        if (sessionWatchdog != null) sessionWatchdog.shutdownNow();
        if (roomManager != null) roomManager.shutdown();
        if (discoveryLoop != null) discoveryLoop.stop();
        if (udpServerLoop != null) udpServerLoop.stop();
        if (tcpServerSocket != null && !tcpServerSocket.isClosed()) {
            try {
                tcpServerSocket.close();
            } catch (IOException ignored) {
            }
        }
        if (clientReaderPool != null) clientReaderPool.shutdownNow();
        db.close();
        System.out.println("[SERVER] Stopped cleanly.");
    }
}
