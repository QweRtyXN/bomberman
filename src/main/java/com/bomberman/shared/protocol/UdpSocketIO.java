package com.bomberman.shared.protocol;

import com.bomberman.shared.Constants;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;

/**
 * Низкоуровневый ввод-вывод датаграмм поверх сырого {@link java.net.DatagramSocket}.
 * Контролирует безопасный размер пакета (MTU ≤ 1200 Б) во избежание IP-фрагментации.
 */
public final class UdpSocketIO {
    private UdpSocketIO() {}

    public static void sendPacket(DatagramSocket socket, Packet packet, InetSocketAddress target)
            throws IOException {
        sendPacket(socket, packet, target.getAddress(), target.getPort());
    }

    public static void sendPacket(DatagramSocket socket, Packet packet, InetAddress address, int port)
            throws IOException {
        byte[] frame = packet.toFrameBytes();
        if (frame.length > Constants.MAX_UDP_PACKET_SIZE) {
            throw new IllegalArgumentException(
                    "UDP datagram exceeds MTU-safe limit (" + frame.length + " > " + Constants.MAX_UDP_PACKET_SIZE + ")");
        }
        DatagramPacket dg = new DatagramPacket(frame, frame.length, address, port);
        socket.send(dg);
    }

    public record ReceivedDatagram(Packet packet, InetSocketAddress sender) {}

    public static ReceivedDatagram receivePacket(DatagramSocket socket, byte[] receiveBuffer)
            throws IOException {
        DatagramPacket dg = new DatagramPacket(receiveBuffer, receiveBuffer.length);
        socket.receive(dg);
        Packet packet = Packet.fromDatagramBytes(dg.getData(), dg.getLength());
        InetSocketAddress sender = new InetSocketAddress(dg.getAddress(), dg.getPort());
        return new ReceivedDatagram(packet, sender);
    }
}
