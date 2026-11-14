package com.bomberman.client.network;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Client-side network engine using strictly raw java.net.Socket (TCP)
 * and java.net.DatagramSocket (UDP + UDP Broadcast discovery).
 */
public class GameNetworkClient {
    private final NetworkListener listener;
    private final NetworkStats stats = new NetworkStats();
    private final Object tcpWriteLock = new Object();
    private final Object udpWriteLock = new Object();
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private final AtomicLong tcpSeq = new AtomicLong(0);
    private final AtomicLong udpSeq = new AtomicLong(0);
    private final AtomicLong inputTick = new AtomicLong(0);
    private final AtomicLong lastUdpSnapshotSeq = new AtomicLong(0);

    private Socket tcpSocket;
    private InputStream tcpIn;
    private OutputStream tcpOut;
    private DatagramSocket udpSocket;
    private InetAddress serverAddress;
    private volatile int serverUdpPort;

    private volatile int sessionId;
    private volatile long udpToken;
    private volatile TransportMode transportMode = TransportMode.HYBRID_UDP;

    private Thread tcpReaderThread;
    private Thread udpReaderThread;
    private ScheduledExecutorService pingScheduler;

    public GameNetworkClient(NetworkListener listener) {
        this.listener = listener;
    }

    public NetworkStats getStats() { return stats; }
    public boolean isConnected() { return connected.get(); }
    public int getSessionId() { return sessionId; }
    public TransportMode getTransportMode() { return transportMode; }

    public void connect(String host, int tcpPort, TransportMode initialMode) throws IOException {
        closeQuietly();
        stats.reset();
        lastUdpSnapshotSeq.set(0);
        this.transportMode = initialMode;
        stats.transportMode = initialMode;

        serverAddress = InetAddress.getByName(host);
        tcpSocket = new Socket();
        tcpSocket.connect(new InetSocketAddress(serverAddress, tcpPort), 5000);
        tcpSocket.setTcpNoDelay(true);
        tcpIn = tcpSocket.getInputStream();
        tcpOut = tcpSocket.getOutputStream();
        connected.set(true);

        tcpReaderThread = new Thread(this::tcpReadLoop, "client-tcp-reader");
        tcpReaderThread.setDaemon(true);
        tcpReaderThread.start();

        String osName = System.getProperty("os.name", "Unknown");
        sendTcp(MsgType.HELLO, ProtocolCodec.encodeHello(
                Constants.PROTOCOL_VERSION,
                initialMode,
                "BombermanJavaClient (" + osName + ")"
        ));

        pingScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "client-ping");
            t.setDaemon(true);
            return t;
        });
        pingScheduler.scheduleAtFixedRate(this::sendPingSafe, 1500, 2000, TimeUnit.MILLISECONDS);
    }

    private void initAndBindUdp(int udpPort) {
        this.serverUdpPort = udpPort;
        try {
            if (udpSocket == null || udpSocket.isClosed()) {
                udpSocket = new DatagramSocket();
                udpReaderThread = new Thread(this::udpReadLoop, "client-udp-reader");
                udpReaderThread.setDaemon(true);
                udpReaderThread.start();
            }
            sendUdpBindPacket();
        } catch (IOException e) {
            System.err.println("[CLIENT-UDP] Init failed: " + e.getMessage());
        }
    }

    private void sendUdpBindPacket() {
        if (udpSocket == null || udpSocket.isClosed() || sessionId <= 0) return;
        sendUdp(MsgType.UDP_BIND, ProtocolCodec.encodeUdpBind(sessionId, udpToken));
    }

    public void setTransportMode(TransportMode mode) {
        this.transportMode = mode;
        stats.transportMode = mode;
        if (!connected.get()) return;
        sendTcp(MsgType.SET_TRANSPORT_MODE, ProtocolCodec.encodeSetTransportMode(mode));
        if (mode == TransportMode.HYBRID_UDP && !stats.udpBound && serverUdpPort > 0) {
            initAndBindUdp(serverUdpPort);
        }
    }

    public void register(String username, String password, String email) {
        sendTcp(MsgType.REGISTER_REQ, ProtocolCodec.encodeRegisterReq(username, password, email));
    }

    public void login(String username, String password) {
        sendTcp(MsgType.LOGIN_REQ, ProtocolCodec.encodeLoginReq(username, password));
    }

    public void logout() {
        sendTcp(MsgType.LOGOUT_REQ, new byte[0]);
    }

    public void requestRoomList() {
        sendTcp(MsgType.ROOM_LIST_REQ, new byte[0]);
    }

    public void createRoom(String roomName, GameMode mode, int roundsToWin, int softBlockPercent) {
        sendTcp(MsgType.ROOM_CREATE_REQ,
                ProtocolCodec.encodeRoomCreateReq(roomName, mode, roundsToWin, softBlockPercent));
    }

    public void joinRoom(int roomId, RoomRole role) {
        lastUdpSnapshotSeq.set(0);
        sendTcp(MsgType.ROOM_JOIN_REQ, ProtocolCodec.encodeRoomJoinReq(roomId, role));
    }

    public void leaveRoom() {
        lastUdpSnapshotSeq.set(0);
        sendTcp(MsgType.ROOM_LEAVE_REQ, new byte[0]);
    }

    public void setReady(boolean ready) {
        sendTcp(MsgType.PLAYER_READY_REQ, ProtocolCodec.encodePlayerReadyReq(ready));
    }

    public void sendPlayerInput(int roomId, int inputMask) {
        if (!connected.get() || roomId <= 0) return;
        long tick = inputTick.incrementAndGet();
        byte[] payload = ProtocolCodec.encodePlayerInput(sessionId, roomId, tick, inputMask);
        if (transportMode == TransportMode.HYBRID_UDP && stats.udpBound && udpSocket != null && !udpSocket.isClosed()) {
            sendUdp(MsgType.PLAYER_INPUT, payload);
        } else {
            sendTcp(MsgType.PLAYER_INPUT, payload);
        }
    }

    public void sendChat(ChatChannel channel, String text) {
        sendTcp(MsgType.CHAT_SEND, ProtocolCodec.encodeChatSend(channel, text));
    }

    public void requestTopScores(int limit) {
        sendTcp(MsgType.TOP_SCORES_REQ, ProtocolCodec.encodeTopScoresReq(limit));
    }

    public void requestAchievements() {
        sendTcp(MsgType.ACHIEVEMENTS_REQ, new byte[0]);
    }

    private void sendPingSafe() {
        if (!connected.get()) return;
        long now = System.currentTimeMillis();
        if (transportMode == TransportMode.HYBRID_UDP && stats.udpBound) {
            sendUdp(MsgType.PING, ProtocolCodec.encodePing(now));
        } else {
            sendTcp(MsgType.PING, ProtocolCodec.encodePing(now));
        }
    }

    public void sendTcp(MsgType type, byte[] payload) {
        if (!connected.get()) return;
        long seq = tcpSeq.incrementAndGet();
        Packet packet = Packet.create(type, PacketFlags.RELIABLE, seq, payload);
        synchronized (tcpWriteLock) {
            if (!connected.get()) return;
            try {
                TcpSocketIO.writePacket(tcpOut, packet);
                stats.tcpSent.incrementAndGet();
            } catch (IOException e) {
                handleDisconnect("Потеряно TCP-соединение: " + e.getMessage());
            }
        }
    }

    public void sendUdp(MsgType type, byte[] payload) {
        if (!connected.get() || udpSocket == null || udpSocket.isClosed() || serverUdpPort <= 0) return;
        long seq = udpSeq.incrementAndGet();
        Packet packet = Packet.create(type, PacketFlags.UDP, seq, payload);
        synchronized (udpWriteLock) {
            try {
                UdpSocketIO.sendPacket(udpSocket, packet, serverAddress, serverUdpPort);
                stats.udpSent.incrementAndGet();
            } catch (IOException e) {
                // UDP is best-effort
            }
        }
    }

    private void tcpReadLoop() {
        try {
            while (connected.get()) {
                Packet packet = TcpSocketIO.readPacket(tcpIn);
                if (packet == null) {
                    handleDisconnect("Сервер закрыл соединение.");
                    return;
                }
                stats.tcpReceived.incrementAndGet();
                dispatchPacket(packet, false);
            }
        } catch (IOException e) {
            if (connected.get()) {
                handleDisconnect("Разрыв соединения: " + e.getMessage());
            }
        }
    }

    private void udpReadLoop() {
        byte[] buffer = new byte[Constants.UDP_RECEIVE_BUFFER_SIZE];
        while (connected.get() && udpSocket != null && !udpSocket.isClosed()) {
            try {
                UdpSocketIO.ReceivedDatagram dg = UdpSocketIO.receivePacket(udpSocket, buffer);
                stats.udpReceived.incrementAndGet();
                dispatchPacket(dg.packet(), true);
            } catch (SocketException se) {
                break;
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed datagram
            } catch (IOException ignored) {
            }
        }
    }

    private void dispatchPacket(Packet packet, boolean viaUdp) {
        MsgType type = packet.header().msgType();
        byte[] payload = packet.payload();

        switch (type) {
            case HELLO_ACK -> {
                ProtocolCodec.HelloAckMsg ack = ProtocolCodec.decodeHelloAck(payload);
                this.sessionId = ack.sessionId();
                this.udpToken = ack.udpToken();
                this.serverUdpPort = ack.serverUdpPort();
                if (transportMode == TransportMode.HYBRID_UDP) {
                    initAndBindUdp(ack.serverUdpPort());
                }
                listener.onConnected(ack.sessionId(), ack.serverUdpPort());
            }
            case UDP_BIND_ACK -> {
                ProtocolCodec.UdpBindAckMsg ack = ProtocolCodec.decodeUdpBindAck(payload);
                stats.udpBound = ack.accepted();
                listener.onUdpBound(ack.accepted());
            }
            case PONG -> {
                ProtocolCodec.PongMsg pong = ProtocolCodec.decodePong(payload);
                int rtt = (int) Math.max(0, System.currentTimeMillis() - pong.clientTimestampMs());
                stats.pingMs.set(rtt);
            }
            case ERROR -> {
                ProtocolCodec.ErrorMsg err = ProtocolCodec.decodeError(payload);
                listener.onError(err.errorCode(), err.message());
            }
            case AUTH_RESP -> listener.onAuthResult(ProtocolCodec.decodeAuthResp(payload));
            case ROOM_LIST_RESP -> listener.onRoomList(ProtocolCodec.decodeRoomListResp(payload));
            case ROOM_STATE_PUSH -> listener.onRoomState(ProtocolCodec.decodeRoomStatePush(payload));
            case MATCH_START_PUSH -> {
                lastUdpSnapshotSeq.set(0);
                listener.onMatchStart(ProtocolCodec.decodeMatchStartPush(payload));
            }
            case WORLD_SNAPSHOT -> {
                if (viaUdp) {
                    long seq = packet.header().seqNum();
                    long prev = lastUdpSnapshotSeq.get();
                    if (seq <= prev) {
                        stats.udpDroppedOutOfOrder.incrementAndGet();
                        return;
                    }
                    lastUdpSnapshotSeq.set(seq);
                }
                listener.onWorldSnapshot(ProtocolCodec.decodeWorldSnapshot(payload));
            }
            case ROUND_END_PUSH -> listener.onRoundEnd(ProtocolCodec.decodeRoundEndPush(payload));
            case MATCH_END_PUSH -> listener.onMatchEnd(ProtocolCodec.decodeMatchEndPush(payload));
            case CHAT_BROADCAST -> listener.onChatMessage(ProtocolCodec.decodeChatBroadcast(payload));
            case TOP_SCORES_RESP -> listener.onTopScores(ProtocolCodec.decodeTopScoresResp(payload));
            case ACHIEVEMENTS_RESP -> listener.onAchievements(ProtocolCodec.decodeAchievementsResp(payload));
            case ACHIEVEMENT_UNLOCKED_PUSH ->
                    listener.onAchievementUnlocked(ProtocolCodec.decodeAchievementUnlockedPush(payload));
            default -> {
                // Ignore unknown
            }
        }
    }

    public void disconnect(String reason) {
        if (connected.get()) {
            try {
                sendTcp(MsgType.DISCONNECT, ProtocolCodec.encodeDisconnect(reason));
            } catch (Exception ignored) {
            }
        }
        handleDisconnect(reason);
    }

    private void closeQuietly() {
        if (!connected.compareAndSet(true, false)) {
            return;
        }
        stats.udpBound = false;
        if (pingScheduler != null) {
            pingScheduler.shutdownNow();
            pingScheduler = null;
        }
        if (udpSocket != null && !udpSocket.isClosed()) {
            udpSocket.close();
        }
        TcpSocketIO.gracefulClose(tcpSocket);
    }

    private void handleDisconnect(String reason) {
        if (!connected.compareAndSet(true, false)) {
            return;
        }
        stats.udpBound = false;
        if (pingScheduler != null) {
            pingScheduler.shutdownNow();
            pingScheduler = null;
        }
        if (udpSocket != null && !udpSocket.isClosed()) {
            udpSocket.close();
        }
        TcpSocketIO.gracefulClose(tcpSocket);
        listener.onDisconnected(reason);
    }

    /**
     * Broadcasts DISCOVER_REQ over raw UDP DatagramSocket (SO_BROADCAST = true)
     * to discover Bomberman servers on the local subnet and loopback.
     */
    public static List<DiscoveredServer> discoverLanServers(int discoveryPort, int timeoutMs) {
        List<DiscoveredServer> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        long nonce = new SecureRandom().nextLong();

        try (DatagramSocket sock = new DatagramSocket()) {
            sock.setBroadcast(true);
            sock.setSoTimeout(Math.max(200, timeoutMs));

            Packet req = Packet.create(MsgType.DISCOVER_REQ, PacketFlags.UDP, 1,
                    ProtocolCodec.encodeDiscoverReq(nonce));

            // Send to limited broadcast (255.255.255.255) and loopback (127.0.0.1)
            List<InetAddress> targets = new ArrayList<>();
            targets.add(InetAddress.getByName("255.255.255.255"));
            targets.add(InetAddress.getLoopbackAddress());

            // Also add subnet-directed broadcast addresses of active IPv4 interfaces
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) {
                        targets.add(ia.getBroadcast());
                    }
                }
            }

            for (InetAddress target : targets) {
                try {
                    UdpSocketIO.sendPacket(sock, req, target, discoveryPort);
                } catch (IOException ignored) {
                }
            }

            byte[] buf = new byte[1024];
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                int remaining = (int) Math.max(50, deadline - System.currentTimeMillis());
                sock.setSoTimeout(remaining);
                try {
                    UdpSocketIO.ReceivedDatagram dg = UdpSocketIO.receivePacket(sock, buf);
                    if (dg.packet().header().msgType() == MsgType.DISCOVER_RESP) {
                        ProtocolCodec.DiscoverRespMsg resp = ProtocolCodec.decodeDiscoverResp(dg.packet().payload());
                        if (resp.nonce() == nonce) {
                            String host = dg.sender().getAddress().getHostAddress();
                            String key = host + ":" + resp.tcpPort();
                            if (seen.add(key)) {
                                found.add(new DiscoveredServer(
                                        host, resp.serverName(), resp.tcpPort(),
                                        resp.udpPort(), resp.activeRooms(), resp.onlinePlayers()
                                ));
                            }
                        }
                    }
                } catch (SocketTimeoutException timeout) {
                    break;
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (IOException e) {
            System.err.println("[DISCOVERY] Scan error: " + e.getMessage());
        }
        return found;
    }
}
