package com.bomberman;

import com.bomberman.server.service.RoomManager;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static com.bomberman.TestRunner.*;

public final class ProtocolTest {

    public static void runAll() throws Exception {
        testHeaderBigEndianAndValidation();
        testInvalidHeadersAndTruncatedStreams();
        testTcpFramingFragmentationAndCoalescing();
        testWorldSnapshotRoundTripAndMtuSize();
        testAllProtocolMessagesRoundTrip();
        testRoomNameSanitization();
    }

    private static void testHeaderBigEndianAndValidation() {
        Packet p = Packet.create(MsgType.PLAYER_INPUT, PacketFlags.UDP | PacketFlags.SPECTATOR,
                0x12345678L, new byte[]{1, 2, 3});
        byte[] raw = p.toFrameBytes();
        assertEquals(Constants.HEADER_SIZE + 3, raw.length, "Frame length");
        assertEquals((byte) 0x42, raw[0], "Magic MSB");
        assertEquals((byte) 0x4D, raw[1], "Magic LSB");
        assertEquals((byte) 0x01, raw[2], "Protocol version");
        assertEquals((byte) MsgType.PLAYER_INPUT.getCode(), raw[3], "MsgType");
        assertEquals((byte) 0x00, raw[6], "PayloadLen MSB");
        assertEquals((byte) 0x03, raw[7], "PayloadLen LSB");
        assertEquals((byte) 0x12, raw[8], "SeqNum byte 0");
        assertEquals((byte) 0x78, raw[11], "SeqNum byte 3");

        Packet decoded = Packet.fromDatagramBytes(raw, raw.length);
        assertEquals(MsgType.PLAYER_INPUT, decoded.header().msgType(), "Decoded type");
        assertEquals(0x12345678L, decoded.header().seqNum(), "Decoded seq");
        assertEquals(3, decoded.payload().length, "Decoded payload len");

        // Invalid magic must fail
        byte[] bad = raw.clone();
        bad[0] = 0x00;
        boolean threw = false;
        try {
            Packet.fromDatagramBytes(bad, bad.length);
        } catch (IllegalArgumentException ex) {
            threw = true;
        }
        assertTrue(threw, "Invalid magic must throw IllegalArgumentException");
    }

    private static void testInvalidHeadersAndTruncatedStreams() throws IOException {
        Packet valid = Packet.create(MsgType.PING, PacketFlags.RELIABLE, 7L, ProtocolCodec.encodePing(123456L));
        byte[] raw = valid.toFrameBytes();

        // Unsupported version must throw
        byte[] badVer = raw.clone();
        badVer[2] = 0x09;
        boolean badVerThrew = false;
        try {
            Packet.fromDatagramBytes(badVer, badVer.length);
        } catch (IllegalArgumentException ex) {
            badVerThrew = true;
        }
        assertTrue(badVerThrew, "Unsupported version must throw");

        // Unknown MsgType opcode must throw
        byte[] badOp = raw.clone();
        badOp[3] = (byte) 0xFE;
        boolean badOpThrew = false;
        try {
            Packet.fromDatagramBytes(badOp, badOp.length);
        } catch (IllegalArgumentException ex) {
            badOpThrew = true;
        }
        assertTrue(badOpThrew, "Unknown MsgType opcode must throw");

        // Truncated datagram shorter than 12-byte header must throw
        boolean shortDgThrew = false;
        try {
            Packet.fromDatagramBytes(new byte[8], 8);
        } catch (IllegalArgumentException ex) {
            shortDgThrew = true;
        }
        assertTrue(shortDgThrew, "Truncated datagram <12 bytes must throw");

        // Datagram shorter than declared payloadLen must throw
        boolean shortPayloadThrew = false;
        try {
            Packet.fromDatagramBytes(raw, raw.length - 2);
        } catch (IllegalArgumentException ex) {
            shortPayloadThrew = true;
        }
        assertTrue(shortPayloadThrew, "Truncated datagram payload must throw");

        // TCP stream ending mid-header must throw EOFException
        boolean midHeaderEof = false;
        try {
            TcpSocketIO.readPacket(new ByteArrayInputStream(raw, 0, 5));
        } catch (EOFException ex) {
            midHeaderEof = true;
        }
        assertTrue(midHeaderEof, "Mid-header EOF must throw EOFException");

        // TCP stream ending mid-payload must throw EOFException
        boolean midPayloadEof = false;
        try {
            TcpSocketIO.readPacket(new ByteArrayInputStream(raw, 0, raw.length - 3));
        } catch (EOFException ex) {
            midPayloadEof = true;
        }
        assertTrue(midPayloadEof, "Mid-payload EOF must throw EOFException");

        // Clean empty stream returns null
        assertTrue(TcpSocketIO.readPacket(new ByteArrayInputStream(new byte[0])) == null,
                "Empty stream must return null cleanly");
    }

    private static void testControlCodecsRoundTrip() {
        assertEquals(123456L, ProtocolCodec.decodePing(ProtocolCodec.encodePing(123456L)), "PING");
        var pong = ProtocolCodec.decodePong(ProtocolCodec.encodePong(100L, 250L));
        assertEquals(100L, pong.clientTimestampMs(), "PONG clientTs");
        assertEquals(250L, pong.serverTimestampMs(), "PONG serverTs");
        assertEquals("bye", ProtocolCodec.decodeDisconnect(ProtocolCodec.encodeDisconnect("bye")), "DISCONNECT");
 
        var bind = ProtocolCodec.decodeUdpBind(ProtocolCodec.encodeUdpBind(7, 999999L));
        assertEquals(7, bind.sessionId(), "UDP_BIND sid");
        assertEquals(999999L, bind.udpToken(), "UDP_BIND token");
        var bindAck = ProtocolCodec.decodeUdpBindAck(ProtocolCodec.encodeUdpBindAck(7, true));
        assertTrue(bindAck.accepted(), "UDP_BIND_ACK");
 
        assertEquals(TransportMode.TCP_ONLY,
                ProtocolCodec.decodeSetTransportMode(ProtocolCodec.encodeSetTransportMode(TransportMode.TCP_ONLY)),
                "SET_TRANSPORT_MODE");
        var err = ProtocolCodec.decodeError(ProtocolCodec.encodeError(400, "Rate limit"));
        assertEquals(400, err.errorCode(), "ERROR code");
        assertEquals("Rate limit", err.message(), "ERROR msg");
        assertTrue(ProtocolCodec.decodePlayerReadyReq(ProtocolCodec.encodePlayerReadyReq(true)), "PLAYER_READY");
 
        var ms = new ProtocolCodec.MatchStartMsg(5, 13, 11, 2, 1, "Alice", "Bob");
        var msOut = ProtocolCodec.decodeMatchStartPush(ProtocolCodec.encodeMatchStartPush(ms));
        assertEquals(5, msOut.roomId(), "MATCH_START roomId");
        assertEquals("Alice", msOut.player1Name(), "MATCH_START p1");
        assertEquals("Bob", msOut.player2Name(), "MATCH_START p2");
    }

    private static void testRoomNameSanitization() {
        assertEquals("Комната #5", RoomManager.sanitizeRoomName("   \r\n\t  ", 5),
                "Blank/control room name falls back to default");
        assertEquals("Арена 1v1", RoomManager.sanitizeRoomName("  Арена\t\n  1v1  ", 1),
                "Control chars and repeated spaces collapsed");
        String longName = "A".repeat(50);
        assertEquals(32, RoomManager.sanitizeRoomName(longName, 2).length(),
                "Room name capped at 32 characters");
    }

    private static void testTcpFramingFragmentationAndCoalescing() throws IOException {
        // Coalesce 40 packets of varying lengths into a single byte stream
        ByteArrayOutputStream glued = new ByteArrayOutputStream();
        for (int i = 1; i <= 40; i++) {
            String msg = "Пакет #" + i + " — проверка UTF-8 и фрейминга!";
            Packet p = Packet.create(MsgType.CHAT_SEND, PacketFlags.RELIABLE, i,
                    ProtocolCodec.encodeChatSend(ChatChannel.GLOBAL, msg));
            TcpSocketIO.writePacket(glued, p);
        }
        byte[] allBytes = glued.toByteArray();

        // Simulate extreme TCP fragmentation: InputStream returns only 1 byte per read() call
        InputStream oneByteAtATime = new InputStream() {
            private int idx = 0;
            @Override
            public int read() {
                return idx < allBytes.length ? (allBytes[idx++] & 0xFF) : -1;
            }
            @Override
            public int read(byte[] b, int off, int len) {
                if (idx >= allBytes.length) return -1;
                b[off] = allBytes[idx++];
                return 1; // Force single-byte TCP chunking
            }
        };

        for (int i = 1; i <= 40; i++) {
            Packet read = TcpSocketIO.readPacket(oneByteAtATime);
            assertNotNull(read, "Expected packet #" + i);
            assertEquals((long) i, read.header().seqNum(), "SeqNum #" + i);
            ProtocolCodec.ChatSendMsg chat = ProtocolCodec.decodeChatSend(read.payload());
            assertEquals("Пакет #" + i + " — проверка UTF-8 и фрейминга!", chat.text(), "Chat text #" + i);
        }
        assertTrue(TcpSocketIO.readPacket(oneByteAtATime) == null, "Clean EOF after all packets");

        // Also verify normal bulk stream read
        ByteArrayInputStream bulk = new ByteArrayInputStream(allBytes);
        int count = 0;
        while (TcpSocketIO.readPacket(bulk) != null) count++;
        assertEquals(40, count, "Coalesced read count");
    }

    private static void testWorldSnapshotRoundTripAndMtuSize() {
        byte[] tiles = new byte[Constants.MAP_WIDTH * Constants.MAP_HEIGHT];
        tiles[0] = TileType.SOLID.getCode();
        tiles[15] = TileType.SOFT.getCode();

        WorldSnapshot snap = new WorldSnapshot(
                7, 1234L, 2, 3, 89500, true,
                Constants.MAP_WIDTH, Constants.MAP_HEIGHT, tiles,
                List.of(
                        new PlayerState(0, 1.5f, 2.25f, true, 1, 2, 1, 3, 1, 240, 3),
                        new PlayerState(1, 11.5f, 9.5f, false, 0, 1, 0, 2, 0, 80, 2)
                ),
                List.of(new BombState(3, 4, 0, 3, 1400)),
                List.of(new FlameState(5, 5, 320), new FlameState(6, 5, 320)),
                List.of(new BonusState(7, 7, BonusType.BLAST_RADIUS))
        );

        byte[] payload = ProtocolCodec.encodeWorldSnapshot(snap);
        Packet frame = Packet.create(MsgType.WORLD_SNAPSHOT, PacketFlags.UDP, 99L, payload);
        byte[] wire = frame.toFrameBytes();
        assertTrue(wire.length <= Constants.MAX_UDP_PACKET_SIZE,
                "Snapshot frame must fit safely inside UDP MTU limit: " + wire.length);

        WorldSnapshot dec = ProtocolCodec.decodeWorldSnapshot(
                Packet.fromDatagramBytes(wire, wire.length).payload());
        assertEquals(7, dec.roomId(), "roomId");
        assertEquals(1234L, dec.serverTick(), "serverTick");
        assertEquals(2, dec.roundNumber(), "roundNumber");
        assertTrue(dec.suddenDeathActive(), "suddenDeathActive");
        assertEquals(TileType.SOLID, dec.tileAt(0, 0), "tile(0,0)");
        assertEquals(TileType.SOFT, dec.tileAt(2, 1), "tile(2,1)");
        assertEquals(2, dec.players().size(), "players size");
        assertEquals(240, dec.players().get(0).score(), "p1 score");
        assertEquals(1, dec.bombs().size(), "bombs size");
        assertEquals(1400, dec.bombs().get(0).fuseLeftMs(), "bomb fuse");
        assertEquals(2, dec.flames().size(), "flames size");
        assertEquals(BonusType.BLAST_RADIUS, dec.bonuses().get(0).type(), "bonus type");
    }

    private static void testAllProtocolMessagesRoundTrip() {
        var hello = ProtocolCodec.decodeHello(ProtocolCodec.encodeHello(1, TransportMode.TCP_ONLY, "Mac"));
        assertEquals(TransportMode.TCP_ONLY, hello.transportMode(), "Hello transport");
        assertEquals("Mac", hello.clientLabel(), "Hello label");

        var ack = ProtocolCodec.decodeHelloAck(ProtocolCodec.encodeHelloAck(42, 999999999L, 9001, 30));
        assertEquals(42, ack.sessionId(), "HelloAck sid");
        assertEquals(999999999L, ack.udpToken(), "HelloAck token");

        var disc = ProtocolCodec.decodeDiscoverResp(
                ProtocolCodec.encodeDiscoverResp(77L, "TestSrv", 9000, 9001, 3, 5));
        assertEquals("TestSrv", disc.serverName(), "Discover name");
        assertEquals(3, disc.activeRooms(), "Discover rooms");

        var auth = ProtocolCodec.decodeAuthResp(ProtocolCodec.encodeAuthResp(
                new AuthResult(true, 5, "Alice", "a@b.c", 500, 3, 1, "OK")));
        assertTrue(auth.success(), "Auth success");
        assertEquals("a@b.c", auth.email(), "Auth email");

        var rooms = ProtocolCodec.decodeRoomListResp(ProtocolCodec.encodeRoomListResp(List.of(
                new RoomInfo(1, "Duel", RoomStatus.PLAYING, 2, 2, 4, 2, "A", "B")
        )));
        assertEquals(1, rooms.size(), "Rooms list size");
        assertEquals(4, rooms.get(0).spectatorCount(), "Spectator count");

        var createReq = ProtocolCodec.decodeRoomCreateReq(ProtocolCodec.encodeRoomCreateReq("Arena", 3, 55));
        assertEquals("Arena", createReq.roomName(), "Create room name");
        assertEquals(3, createReq.roundsToWin(), "Create rounds");

        var rs = ProtocolCodec.decodeRoomStatePush(ProtocolCodec.encodeRoomStatePush(
                new RoomStateData(1, "Duel", RoomStatus.WAITING, RoomRole.SPECTATOR,
                        -1, 2, "Alice", true, "Bob", true, List.of("Spec1", "Spec2"))));
        assertEquals(RoomRole.SPECTATOR, rs.yourRole(), "Role");
        assertEquals(-1, rs.yourSlot(), "Slot");
        assertEquals(2, rs.spectators().size(), "Spectators list");

        var scores = ProtocolCodec.decodeTopScoresResp(ProtocolCodec.encodeTopScoresResp(List.of(
                new ScoreEntry("Winner", 1200, 500, 4, 1, 0, 22)
        )));
        assertEquals("Winner", scores.get(0).username(), "Score username");
        assertEquals(1200, scores.get(0).totalScore(), "Score total");

        var achs = ProtocolCodec.decodeAchievementsResp(ProtocolCodec.encodeAchievementsResp(List.of(
                new AchievementInfo("FIRST_BLOOD", "Первая победа", "Описание", true, 1700000L)
        )));
        assertEquals("FIRST_BLOOD", achs.get(0).code(), "Ach code");
        assertTrue(achs.get(0).unlocked(), "Ach unlocked");
    }
}
