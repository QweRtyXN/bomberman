package com.bomberman.server.network;

import com.bomberman.shared.model.RoomRole;
import com.bomberman.shared.model.TransportMode;
import com.bomberman.shared.protocol.MsgType;
import com.bomberman.shared.protocol.Packet;
import com.bomberman.shared.protocol.PacketFlags;
import com.bomberman.shared.protocol.TcpSocketIO;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents one connected client backed by a raw TCP java.net.Socket
 * and an optional bound UDP InetSocketAddress for parallel real-time traffic.
 */
public class ClientSession {
    private final int sessionId;
    private final long udpToken;
    private final Socket tcpSocket;
    private final InputStream in;
    private final OutputStream out;
    private final Object tcpWriteLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private final AtomicLong tcpOutSeq = new AtomicLong(0);
    private final AtomicLong udpOutSeq = new AtomicLong(0);
    private final AtomicLong lastUdpInSeq = new AtomicLong(0);
    private final AtomicLong lastActivityMs = new AtomicLong(System.currentTimeMillis());

    private volatile TransportMode transportMode = TransportMode.HYBRID_UDP;
    private volatile InetSocketAddress udpEndpoint;
    private volatile boolean authenticated;
    private volatile int userId;
    private volatile String username = "";
    private volatile String email = "";

    private volatile int currentRoomId = 0;
    private volatile RoomRole currentRole = RoomRole.PLAYER;
    private volatile long lastChatTimestampMs = 0;

    public ClientSession(int sessionId, long udpToken, Socket tcpSocket) throws IOException {
        this.sessionId = sessionId;
        this.udpToken = udpToken;
        this.tcpSocket = tcpSocket;
        this.tcpSocket.setTcpNoDelay(true);
        this.in = tcpSocket.getInputStream();
        this.out = tcpSocket.getOutputStream();
    }

    public int getSessionId() { return sessionId; }
    public long getUdpToken() { return udpToken; }
    public Socket getTcpSocket() { return tcpSocket; }
    public InputStream getInputStream() { return in; }
    public boolean isClosed() { return closed.get(); }
    public long getLastActivityMs() { return lastActivityMs.get(); }
    public void touchActivity() { lastActivityMs.set(System.currentTimeMillis()); }
    public String getRemoteAddressString() {
        return tcpSocket.getRemoteSocketAddress() != null
                ? tcpSocket.getRemoteSocketAddress().toString()
                : "unknown";
    }

    public TransportMode getTransportMode() { return transportMode; }
    public void setTransportMode(TransportMode mode) { this.transportMode = mode; }

    public InetSocketAddress getUdpEndpoint() { return udpEndpoint; }
    public void setUdpEndpoint(InetSocketAddress endpoint) { this.udpEndpoint = endpoint; }
    public boolean isUdpBound() { return udpEndpoint != null; }

    public boolean isAuthenticated() { return authenticated; }
    public int getUserId() { return userId; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }

    public void setAuthenticatedUser(int userId, String username, String email) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.authenticated = true;
    }

    public void clearAuthentication() {
        this.authenticated = false;
        this.userId = 0;
        this.username = "";
        this.email = "";
    }

    public int getCurrentRoomId() { return currentRoomId; }
    public void setCurrentRoomId(int roomId) { this.currentRoomId = roomId; }
    public RoomRole getCurrentRole() { return currentRole; }
    public void setCurrentRole(RoomRole role) { this.currentRole = role; }

    public boolean allowChatMessage(long nowMs, long minIntervalMs) {
        if (nowMs - lastChatTimestampMs < minIntervalMs) {
            return false;
        }
        lastChatTimestampMs = nowMs;
        return true;
    }

    /**
     * Enforces monotonic UDP sequence numbers to discard duplicate or out-of-order datagrams.
     */
    public boolean acceptUdpSeq(long seqNum) {
        while (true) {
            long prev = lastUdpInSeq.get();
            if (seqNum <= prev) {
                return false;
            }
            if (lastUdpInSeq.compareAndSet(prev, seqNum)) {
                return true;
            }
        }
    }

    public boolean sendTcp(MsgType type, byte[] payload) {
        return sendTcp(type, PacketFlags.RELIABLE, payload);
    }

    public boolean sendTcp(MsgType type, int flags, byte[] payload) {
        if (closed.get()) return false;
        long seq = tcpOutSeq.incrementAndGet();
        Packet packet = Packet.create(type, flags, seq, payload);
        synchronized (tcpWriteLock) {
            if (closed.get()) return false;
            try {
                TcpSocketIO.writePacket(out, packet);
                return true;
            } catch (IOException e) {
                close();
                return false;
            }
        }
    }

    /**
     * Sends high-frequency gameplay packets over UDP when the client is in HYBRID_UDP mode
     * and has bound its UDP endpoint; otherwise transparently sends over TCP.
     */
    public void sendRealtime(MsgType type, byte[] payload, UdpServerLoop udpLoop) {
        if (closed.get()) return;
        InetSocketAddress udpTarget = this.udpEndpoint;
        int roleFlag = (currentRole == RoomRole.SPECTATOR) ? PacketFlags.SPECTATOR : PacketFlags.NONE;
        if (transportMode == TransportMode.HYBRID_UDP && udpTarget != null && udpLoop != null) {
            long seq = udpOutSeq.incrementAndGet();
            Packet packet = Packet.create(type, PacketFlags.UDP | roleFlag, seq, payload);
            udpLoop.sendPacket(packet, udpTarget);
        } else {
            sendTcp(type, PacketFlags.RELIABLE | roleFlag, payload);
        }
    }

    public void close() {
        if (closed.compareAndSet(false, true)) {
            TcpSocketIO.gracefulClose(tcpSocket);
        }
    }
}
