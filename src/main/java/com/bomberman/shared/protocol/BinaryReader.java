package com.bomberman.shared.protocol;

import java.nio.charset.StandardCharsets;

/**
 * 12-байтовый заголовок кадра протокола BMBP v1.0 (сетевой порядок байт Big-Endian):
 * Magic (2 Б = 0x424D), Version (1 Б), MsgType (1 Б), Flags (2 Б),
 * PayloadLen (2 Б, 0..65535), SeqNum (4 Б, монотонный номер для UDP).
 */
public final class BinaryReader {
    private final byte[] data;
    private int pos;

    public BinaryReader(byte[] data) {
        this.data = data;
        this.pos = 0;
    }

    private void ensureRemaining(int needed) {
        if (pos + needed > data.length) {
            throw new IllegalArgumentException(
                    "Unexpected end of payload: needed " + needed + ", remaining " + (data.length - pos));
        }
    }

    public int readUInt8() {
        ensureRemaining(1);
        return data[pos++] & 0xFF;
    }

    public byte readInt8() {
        ensureRemaining(1);
        return data[pos++];
    }

    public boolean readBool() {
        return readUInt8() != 0;
    }

    public int readUInt16() {
        ensureRemaining(2);
        int v = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
        pos += 2;
        return v;
    }

    public int readInt32() {
        ensureRemaining(4);
        int v = ((data[pos] & 0xFF) << 24)
                | ((data[pos + 1] & 0xFF) << 16)
                | ((data[pos + 2] & 0xFF) << 8)
                | (data[pos + 3] & 0xFF);
        pos += 4;
        return v;
    }

    public long readUInt32() {
        return readInt32() & 0xFFFFFFFFL;
    }

    public long readInt64() {
        ensureRemaining(8);
        long v = 0;
        for (int i = 0; i < 8; i++) {
            v = (v << 8) | (data[pos++] & 0xFFL);
        }
        return v;
    }

    public float readFloat32() {
        return Float.intBitsToFloat(readInt32());
    }

    public byte[] readBytes(int length) {
        ensureRemaining(length);
        byte[] out = new byte[length];
        System.arraycopy(data, pos, out, 0, length);
        pos += length;
        return out;
    }

    public String readString() {
        int len = readUInt16();
        byte[] utf8 = readBytes(len);
        return new String(utf8, StandardCharsets.UTF_8);
    }

    public int remaining() {
        return data.length - pos;
    }
}
