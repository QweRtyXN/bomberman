package com.bomberman.shared.protocol;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Бинарный кодер полезной нагрузки BMBP v1.0 в сетевом порядке байт (Big-Endian):
 * запись uint8/int8/bool, uint16, int32/uint32, int64, float32, массивов байт и строк UTF-8.
 */
public final class BinaryWriter {
    private final ByteArrayOutputStream out;

    public BinaryWriter() {
        this(256);
    }

    public BinaryWriter(int initialCapacity) {
        this.out = new ByteArrayOutputStream(initialCapacity);
    }

    public BinaryWriter writeUInt8(int value) {
        out.write(value & 0xFF);
        return this;
    }

    public BinaryWriter writeInt8(int value) {
        out.write((byte) value);
        return this;
    }

    public BinaryWriter writeBool(boolean value) {
        out.write(value ? 1 : 0);
        return this;
    }

    public BinaryWriter writeUInt16(int value) {
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
        return this;
    }

    public BinaryWriter writeInt32(int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
        return this;
    }

    public BinaryWriter writeUInt32(long value) {
        out.write((int) ((value >>> 24) & 0xFF));
        out.write((int) ((value >>> 16) & 0xFF));
        out.write((int) ((value >>> 8) & 0xFF));
        out.write((int) (value & 0xFF));
        return this;
    }

    public BinaryWriter writeInt64(long value) {
        for (int shift = 56; shift >= 0; shift -= 8) {
            out.write((int) ((value >>> shift) & 0xFF));
        }
        return this;
    }

    public BinaryWriter writeFloat32(float value) {
        return writeInt32(Float.floatToIntBits(value));
    }

    public BinaryWriter writeBytes(byte[] bytes) {
        out.writeBytes(bytes);
        return this;
    }

    public BinaryWriter writeString(String value) {
        String safe = value == null ? "" : value;
        byte[] utf8 = safe.getBytes(StandardCharsets.UTF_8);
        if (utf8.length > 65535) {
            throw new IllegalArgumentException("UTF-8 string exceeds uint16 max length: " + utf8.length);
        }
        writeUInt16(utf8.length);
        out.writeBytes(utf8);
        return this;
    }

    public byte[] toByteArray() {
        return out.toByteArray();
    }
}
