package com.bomberman.server.network;

import com.bomberman.shared.Constants;
import com.bomberman.shared.protocol.*;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;

/**
     * Читает ровно {@code length} байт из потокового TCP-сокета, защищаясь от фрагментации и склейки.
     *
     * @param in     входной поток сокета
     * @param buffer целевой буфер
     * @param length точное количество байт для чтения
     * @return {@code false} при чистом EOF до начала кадра
     * @throws java.io.EOFException если соединение оборвалось в середине кадра
     */

public class UdpDiscoveryLoop {
    private final DatagramSocket socket;
    private final String serverName;
    private final IntSupplier tcpPortSupplier;
    private final IntSupplier udpPortSupplier;
    private final IntSupplier activeRoomsSupplier;
    private final IntSupplier onlinePlayersSupplier;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread thread;

    public UdpDiscoveryLoop(int discoveryPort, String serverName,
                            IntSupplier tcpPortSupplier, IntSupplier udpPortSupplier,
                            IntSupplier activeRoomsSupplier, IntSupplier onlinePlayersSupplier) throws SocketException {
        this.socket = new DatagramSocket(null);
        this.socket.setReuseAddress(true);
        this.socket.setBroadcast(true);
        this.socket.bind(new InetSocketAddress(discoveryPort));
        this.serverName = serverName;
        this.tcpPortSupplier = tcpPortSupplier;
        this.udpPortSupplier = udpPortSupplier;
        this.activeRoomsSupplier = activeRoomsSupplier;
        this.onlinePlayersSupplier = onlinePlayersSupplier;
    }

    public int getLocalPort() {
        return socket.getLocalPort();
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        thread = new Thread(this::loop, "udp-discovery-loop");
        thread.setDaemon(true);
        thread.start();
    }

    private void loop() {
        byte[] buffer = new byte[1024];
        while (running.get() && !socket.isClosed()) {
            try {
                UdpSocketIO.ReceivedDatagram dg = UdpSocketIO.receivePacket(socket, buffer);
                if (dg.packet().header().msgType() == MsgType.DISCOVER_REQ) {
                    long nonce = ProtocolCodec.decodeDiscoverReq(dg.packet().payload());
                    byte[] respPayload = ProtocolCodec.encodeDiscoverResp(
                            nonce,
                            serverName,
                            tcpPortSupplier.getAsInt(),
                            udpPortSupplier.getAsInt(),
                            activeRoomsSupplier.getAsInt(),
                            onlinePlayersSupplier.getAsInt()
                    );
                    Packet resp = Packet.create(MsgType.DISCOVER_RESP, PacketFlags.UDP,
                            dg.packet().header().seqNum(), respPayload);
                    UdpSocketIO.sendPacket(socket, resp, dg.sender());
                }
            } catch (SocketException se) {
                if (running.get()) {
                    System.err.println("[DISCOVERY] Socket error: " + se.getMessage());
                }
                break;
            } catch (IllegalArgumentException ignored) {
                // Ignore unrelated broadcast noise on the LAN
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("[DISCOVERY] I/O error: " + e.getMessage());
                }
            }
        }
    }

    public void stop() {
        running.set(false);
        if (!socket.isClosed()) {
            socket.close();
        }
    }
}
