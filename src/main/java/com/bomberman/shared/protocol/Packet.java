package com.bomberman.shared.protocol;

import com.bomberman.shared.Constants;
/**
 * 12-байтовый заголовок кадра протокола BMBP v1.0 (сетевой порядок байт Big-Endian):
 * Magic (2 Б = 0x424D), Version (1 Б), MsgType (1 Б), Flags (2 Б),
 * PayloadLen (2 Б, 0..65535), SeqNum (4 Б, монотонный номер для UDP).
 */
public record Packet(PacketHeader header, byte[] payload) {

    public static Packet create(MsgType type, int flags, long seqNum, byte[] payload) {
        byte[] safePayload = payload == null ? new byte[0] : payload;
        if (safePayload.length > Constants.MAX_TCP_PAYLOAD) {
            throw new IllegalArgumentException("Payload exceeds max length: " + safePayload.length);
        }
        PacketHeader h = new PacketHeader(
                Constants.PROTOCOL_MAGIC,
                Constants.PROTOCOL_VERSION,
                type,
                flags,
                safePayload.length,
                seqNum
        );
        return new Packet(h, safePayload);
    }

    public byte[] toFrameBytes() {
        byte[] headerBytes = header.toBytes();
        byte[] frame = new byte[Constants.HEADER_SIZE + payload.length];
        System.arraycopy(headerBytes, 0, frame, 0, Constants.HEADER_SIZE);
        System.arraycopy(payload, 0, frame, Constants.HEADER_SIZE, payload.length);
        return frame;
    }

    public static Packet fromDatagramBytes(byte[] data, int length) {
        if (length < Constants.HEADER_SIZE) {
            throw new IllegalArgumentException("Datagram shorter than header: " + length);
        }
        PacketHeader h = PacketHeader.fromBytes(data, 0);
        if (Constants.HEADER_SIZE + h.payloadLen() > length) {
            throw new IllegalArgumentException(
                    "Truncated datagram: expected " + (Constants.HEADER_SIZE + h.payloadLen()) + ", got " + length);
        }
        byte[] payload = new byte[h.payloadLen()];
        System.arraycopy(data, Constants.HEADER_SIZE, payload, 0, h.payloadLen());
        return new Packet(h, payload);
    }
}
