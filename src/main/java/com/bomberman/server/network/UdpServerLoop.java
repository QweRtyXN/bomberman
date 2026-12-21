package com.bomberman.server.network;

import com.bomberman.shared.Constants;
import com.bomberman.shared.protocol.Packet;
import com.bomberman.shared.protocol.UdpSocketIO;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
     * Читает ровно {@code length} байт из потокового TCP-сокета, защищаясь от фрагментации и склейки.
     *
     * @param in     входной поток сокета
     * @param buffer целевой буфер
     * @param length точное количество байт для чтения
     * @return {@code false} при чистом EOF до начала кадра
     * @throws java.io.EOFException если соединение оборвалось в середине кадра
     */

public class UdpServerLoop {
    private final DatagramSocket socket;
    private final BiConsumer<Packet, InetSocketAddress> packetHandler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object sendLock = new Object();
    private Thread readerThread;

    public UdpServerLoop(int port, BiConsumer<Packet, InetSocketAddress> packetHandler) throws SocketException {
        this.socket = new DatagramSocket(port);
        this.packetHandler = packetHandler;
    }

    public int getLocalPort() {
        return socket.getLocalPort();
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;
        readerThread = new Thread(this::receiveLoop, "udp-server-loop");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    private void receiveLoop() {
        byte[] buffer = new byte[Constants.UDP_RECEIVE_BUFFER_SIZE];
        while (running.get() && !socket.isClosed()) {
            try {
                UdpSocketIO.ReceivedDatagram dg = UdpSocketIO.receivePacket(socket, buffer);
                packetHandler.accept(dg.packet(), dg.sender());
            } catch (SocketException se) {
                if (running.get()) {
                    System.err.println("[UDP] Socket error: " + se.getMessage());
                }
                break;
            } catch (IllegalArgumentException badPacket) {
                // Ignore malformed UDP datagrams safely
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("[UDP] Receive error: " + e.getMessage());
                }
            }
        }
    }

    public void sendPacket(Packet packet, InetSocketAddress target) {
        if (!running.get() || socket.isClosed() || target == null) return;
        synchronized (sendLock) {
            try {
                UdpSocketIO.sendPacket(socket, packet, target);
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("[UDP] Send failed to " + target + ": " + e.getMessage());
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
