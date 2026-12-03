package com.bomberman.shared.protocol;

import com.bomberman.shared.Constants;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * Low-level TCP stream framing over raw java.net.Socket.
 * Handles partial reads, coalesced TCP segments, and graceful shutdown/close.
 */
public final class TcpSocketIO {
    private TcpSocketIO() {}

    /**
     * Читает ровно {@code length} байт из потокового TCP-сокета, защищаясь от фрагментации и склейки.
     *
     * @param in     входной поток сокета
     * @param buffer целевой буфер
     * @param length точное количество байт для чтения
     * @return {@code false} при чистом EOF до начала кадра
     * @throws java.io.EOFException если соединение оборвалось в середине кадра
     */

    public static boolean readExact(InputStream in, byte[] buffer, int length) throws IOException {
        int totalRead = 0;
        while (totalRead < length) {
            int n = in.read(buffer, totalRead, length - totalRead);
            if (n == -1) {
                if (totalRead == 0) {
                    return false;
                }
                throw new EOFException("TCP stream closed mid-frame (" + totalRead + "/" + length + " bytes)");
            }
            totalRead += n;
        }
        return true;
    }

    /**
     * Reads one complete BMBP v1.0 packet from a raw TCP stream.
     * Returns null when the remote peer cleanly closed the socket.
     */
    public static Packet readPacket(InputStream in) throws IOException {
        byte[] headerBuf = new byte[Constants.HEADER_SIZE];
        if (!readExact(in, headerBuf, Constants.HEADER_SIZE)) {
            return null;
        }
        PacketHeader header = PacketHeader.fromBytes(headerBuf, 0);
        byte[] payload = new byte[header.payloadLen()];
        if (header.payloadLen() > 0) {
            if (!readExact(in, payload, header.payloadLen())) {
                throw new EOFException("TCP stream closed before payload of length " + header.payloadLen());
            }
        }
        return new Packet(header, payload);
    }

    /**
     * Writes one complete BMBP v1.0 frame to a raw TCP stream.
     * Caller is responsible for synchronizing concurrent writes per socket.
     */
    public static void writePacket(OutputStream out, Packet packet) throws IOException {
        byte[] frame = packet.toFrameBytes();
        out.write(frame, 0, frame.length);
        out.flush();
    }

    /**
     * Gracefully shuts down both directions before closing the OS socket descriptor
     * to avoid losing data buffered in the kernel send queue.
     */
    public static void gracefulClose(Socket socket) {
        if (socket == null || socket.isClosed()) {
            return;
        }
        try {
            if (!socket.isOutputShutdown()) {
                socket.shutdownOutput();
            }
        } catch (IOException ignored) {
        }
        try {
            if (!socket.isInputShutdown()) {
                socket.shutdownInput();
            }
        } catch (IOException ignored) {
        }
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}
