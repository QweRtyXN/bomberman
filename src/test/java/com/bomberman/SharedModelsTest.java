package com.bomberman;

import com.bomberman.shared.protocol.BinaryReader;
import com.bomberman.shared.protocol.BinaryWriter;
import static com.bomberman.TestRunner.*;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.MsgType;
import java.util.HashSet;
import java.util.Set;

public final class SharedModelsTest {
    private SharedModelsTest() {}

    public static void runAll() {
        testBinaryBoundaries();
        testEnumsAndMasks();
    }

    private static void testBinaryBoundaries() {
        byte[] raw = new BinaryWriter()
                .writeUInt8(0).writeUInt8(255)
                .writeUInt16(0).writeUInt16(65535)
                .writeInt32(Integer.MIN_VALUE).writeInt32(Integer.MAX_VALUE)
                .writeInt64(Long.MIN_VALUE).writeInt64(Long.MAX_VALUE)
                .writeFloat32(3.5f)
                .writeString("")
                .writeString("Бомбермен 1v1")
                .toByteArray();

        BinaryReader r = new BinaryReader(raw);
        assertEquals(0, r.readUInt8(), "uint8 min");
        assertEquals(255, r.readUInt8(), "uint8 max");
        assertEquals(0, r.readUInt16(), "uint16 min");
        assertEquals(65535, r.readUInt16(), "uint16 max");
        assertEquals(Integer.MIN_VALUE, r.readInt32(), "int32 min");
        assertEquals(Integer.MAX_VALUE, r.readInt32(), "int32 max");
        assertEquals(Long.MIN_VALUE, r.readInt64(), "int64 min");
        assertEquals(Long.MAX_VALUE, r.readInt64(), "int64 max");
        assertEquals(3.5f, r.readFloat32(), "float32");
        assertEquals("", r.readString(), "empty string");
        assertEquals("Бомбермен 1v1", r.readString(), "utf8 cyrillic");
        assertEquals(0, r.remaining(), "no trailing bytes");
    }

    private static void testEnumsAndMasks() {
        Set<Integer> codes = new HashSet<>();
        for (MsgType t : MsgType.values()) {
            assertTrue(codes.add(t.getCode()), "Unique MsgType code: " + t);
            assertEquals(t, MsgType.fromCode(t.getCode()), "MsgType round-trip: " + t);
        }
        boolean threw = false;
        try { MsgType.fromCode(0xFF); } catch (IllegalArgumentException ex) { threw = true; }
        assertTrue(threw, "Unknown MsgType 0xFF must throw");

        int mask = InputMask.UP | InputMask.LEFT | InputMask.BOMB;
        assertTrue(InputMask.has(mask, InputMask.UP), "UP flag");
        assertTrue(InputMask.has(mask, InputMask.LEFT), "LEFT flag");
        assertTrue(InputMask.has(mask, InputMask.BOMB), "BOMB flag");
        assertTrue(!InputMask.has(mask, InputMask.RIGHT), "RIGHT not set");

        assertEquals(TileType.SOLID, TileType.fromCode(1), "TileType SOLID");
        assertEquals(BonusType.SPEED_UP, BonusType.fromCode(3), "BonusType SPEED_UP");
        assertEquals(RoomRole.SPECTATOR, RoomRole.fromCode(1), "RoomRole SPECTATOR");
        assertEquals(RoomStatus.PLAYING, RoomStatus.fromCode(1), "RoomStatus PLAYING");
        assertEquals(ChatChannel.ROOM, ChatChannel.fromCode(1), "ChatChannel ROOM");
        assertEquals(TransportMode.TCP_ONLY, TransportMode.fromCode(1), "TransportMode TCP_ONLY");
    }
}
