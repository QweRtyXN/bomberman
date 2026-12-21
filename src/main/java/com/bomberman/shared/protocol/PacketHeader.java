package com.bomberman.shared.protocol;

import com.bomberman.shared.Constants;

/**
 * 12-байтовый заголовок кадра протокола BMBP v1.0 (сетевой порядок байт Big-Endian):
 * Magic (2 Б = 0x424D), Version (1 Б), MsgType (1 Б), Flags (2 Б),
 * PayloadLen (2 Б, 0..65535), SeqNum (4 Б, монотонный номер для UDP).
 */

public record PacketHeader(
        int magic,
        int version,
        MsgType msgType,
        int flags,
        int payloadLen,
        long seqNum
) {
    public byte[] toBytes() {
        byte[] buf = new byte[Constants.HEADER_SIZE];
        buf[0] = (byte) ((magic >>> 8) & 0xFF);
        buf[1] = (byte) (magic & 0xFF);
        buf[2] = (byte) (version & 0xFF);
        buf[3] = (byte) (msgType.getCode() & 0xFF);
        buf[4] = (byte) ((flags >>> 8) & 0xFF);
        buf[5] = (byte) (flags & 0xFF);
        buf[6] = (byte) ((payloadLen >>> 8) & 0xFF);
        buf[7] = (byte) (payloadLen & 0xFF);
        buf[8] = (byte) ((seqNum >>> 24) & 0xFF);
        buf[9] = (byte) ((seqNum >>> 16) & 0xFF);
        buf[10] = (byte) ((seqNum >>> 8) & 0xFF);
        buf[11] = (byte) (seqNum & 0xFF);
        return buf;
    }

    public static PacketHeader fromBytes(byte[] buf, int offset) {
        if (buf.length - offset < Constants.HEADER_SIZE) {
            throw new IllegalArgumentException("Buffer too short for BMBP header");
        }
        int magic = ((buf[offset] & 0xFF) << 8) | (buf[offset + 1] & 0xFF);
        if (magic != Constants.PROTOCOL_MAGIC) {
            throw new IllegalArgumentException(
                    "Invalid BMBP magic: 0x" + Integer.toHexString(magic));
        }
        int version = buf[offset + 2] & 0xFF;
        if (version != Constants.PROTOCOL_VERSION) {
            throw new IllegalArgumentException("Unsupported BMBP version: " + version);
        }
        MsgType type = MsgType.fromCode(buf[offset + 3] & 0xFF);
        int flags = ((buf[offset + 4] & 0xFF) << 8) | (buf[offset + 5] & 0xFF);
        int payloadLen = ((buf[offset + 6] & 0xFF) << 8) | (buf[offset + 7] & 0xFF);
        long seqNum = ((long) (buf[offset + 8] & 0xFF) << 24)
                | ((long) (buf[offset + 9] & 0xFF) << 16)
                | ((long) (buf[offset + 10] & 0xFF) << 8)
                | ((long) (buf[offset + 11] & 0xFF));
        return new PacketHeader(magic, version, type, flags, payloadLen, seqNum);
    }
}
