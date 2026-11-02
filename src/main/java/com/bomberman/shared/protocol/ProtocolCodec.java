package com.bomberman.shared.protocol;

import com.bomberman.shared.model.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Payload encoders and decoders for every BMBP v1.0 message type.
 * Byte layouts match docs/PROTOCOL.md 1-to-1.
 */
public final class ProtocolCodec {
    private ProtocolCodec() {}

    // --- 0x01 HELLO / 0x02 HELLO_ACK ---

    public record HelloMsg(int protoVersion, TransportMode transportMode, String clientLabel) {}

    public static byte[] encodeHello(int protoVersion, TransportMode mode, String clientLabel) {
        return new BinaryWriter(64)
                .writeUInt8(protoVersion)
                .writeUInt8(mode.getCode())
                .writeString(clientLabel)
                .toByteArray();
    }

    public static HelloMsg decodeHello(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new HelloMsg(r.readUInt8(), TransportMode.fromCode(r.readUInt8()), r.readString());
    }

    public record HelloAckMsg(int sessionId, long udpToken, int serverUdpPort, int tickRateHz) {}

    public static byte[] encodeHelloAck(int sessionId, long udpToken, int serverUdpPort, int tickRateHz) {
        return new BinaryWriter(16)
                .writeInt32(sessionId)
                .writeInt64(udpToken)
                .writeUInt16(serverUdpPort)
                .writeUInt8(tickRateHz)
                .toByteArray();
    }

    public static HelloAckMsg decodeHelloAck(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new HelloAckMsg(r.readInt32(), r.readInt64(), r.readUInt16(), r.readUInt8());
    }

    // --- 0x03 PING / 0x04 PONG ---

    public static byte[] encodePing(long clientTimestampMs) {
        return new BinaryWriter(8).writeInt64(clientTimestampMs).toByteArray();
    }

    public static long decodePing(byte[] payload) {
        return new BinaryReader(payload).readInt64();
    }

    public record PongMsg(long clientTimestampMs, long serverTimestampMs) {}

    public static byte[] encodePong(long clientTimestampMs, long serverTimestampMs) {
        return new BinaryWriter(16)
                .writeInt64(clientTimestampMs)
                .writeInt64(serverTimestampMs)
                .toByteArray();
    }

    public static PongMsg decodePong(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new PongMsg(r.readInt64(), r.readInt64());
    }

    // --- 0x05 DISCONNECT / 0x06 ERROR ---

    public static byte[] encodeDisconnect(String reason) {
        return new BinaryWriter(64).writeString(reason).toByteArray();
    }

    public static String decodeDisconnect(byte[] payload) {
        return new BinaryReader(payload).readString();
    }

    public record ErrorMsg(int errorCode, String message) {}

    public static byte[] encodeError(int errorCode, String message) {
        return new BinaryWriter(64)
                .writeUInt16(errorCode)
                .writeString(message)
                .toByteArray();
    }

    public static ErrorMsg decodeError(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new ErrorMsg(r.readUInt16(), r.readString());
    }

    // --- 0x07 UDP_BIND / 0x08 UDP_BIND_ACK ---

    public record UdpBindMsg(int sessionId, long udpToken) {}

    public static byte[] encodeUdpBind(int sessionId, long udpToken) {
        return new BinaryWriter(12)
                .writeInt32(sessionId)
                .writeInt64(udpToken)
                .toByteArray();
    }

    public static UdpBindMsg decodeUdpBind(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new UdpBindMsg(r.readInt32(), r.readInt64());
    }

    public record UdpBindAckMsg(int sessionId, boolean accepted) {}

    public static byte[] encodeUdpBindAck(int sessionId, boolean accepted) {
        return new BinaryWriter(5)
                .writeInt32(sessionId)
                .writeBool(accepted)
                .toByteArray();
    }

    public static UdpBindAckMsg decodeUdpBindAck(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new UdpBindAckMsg(r.readInt32(), r.readBool());
    }

    // --- 0x09 DISCOVER_REQ / 0x0A DISCOVER_RESP ---

    public static byte[] encodeDiscoverReq(long nonce) {
        return new BinaryWriter(8).writeInt64(nonce).toByteArray();
    }

    public static long decodeDiscoverReq(byte[] payload) {
        return new BinaryReader(payload).readInt64();
    }

    public record DiscoverRespMsg(long nonce, String serverName, int tcpPort, int udpPort,
                                  int activeRooms, int onlinePlayers) {}

    public static byte[] encodeDiscoverResp(long nonce, String serverName, int tcpPort, int udpPort,
                                            int activeRooms, int onlinePlayers) {
        return new BinaryWriter(64)
                .writeInt64(nonce)
                .writeString(serverName)
                .writeUInt16(tcpPort)
                .writeUInt16(udpPort)
                .writeUInt16(activeRooms)
                .writeUInt16(onlinePlayers)
                .toByteArray();
    }

    public static DiscoverRespMsg decodeDiscoverResp(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new DiscoverRespMsg(
                r.readInt64(),
                r.readString(),
                r.readUInt16(),
                r.readUInt16(),
                r.readUInt16(),
                r.readUInt16()
        );
    }

    // --- 0x10 REGISTER_REQ / 0x11 LOGIN_REQ / 0x12 AUTH_RESP ---

    public record RegisterReqMsg(String username, String password, String email) {}

    public static byte[] encodeRegisterReq(String username, String password, String email) {
        return new BinaryWriter(128)
                .writeString(username)
                .writeString(password)
                .writeString(email)
                .toByteArray();
    }

    public static RegisterReqMsg decodeRegisterReq(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new RegisterReqMsg(r.readString(), r.readString(), r.readString());
    }

    public record LoginReqMsg(String username, String password) {}

    public static byte[] encodeLoginReq(String username, String password) {
        return new BinaryWriter(96)
                .writeString(username)
                .writeString(password)
                .toByteArray();
    }

    public static LoginReqMsg decodeLoginReq(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new LoginReqMsg(r.readString(), r.readString());
    }

    public static byte[] encodeAuthResp(AuthResult res) {
        return new BinaryWriter(128)
                .writeBool(res.success())
                .writeInt32(res.userId())
                .writeString(res.username())
                .writeString(res.email())
                .writeInt32(res.totalScore())
                .writeInt32(res.wins())
                .writeInt32(res.losses())
                .writeString(res.message())
                .toByteArray();
    }

    public static AuthResult decodeAuthResp(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new AuthResult(
                r.readBool(),
                r.readInt32(),
                r.readString(),
                r.readString(),
                r.readInt32(),
                r.readInt32(),
                r.readInt32(),
                r.readString()
        );
    }

    // --- 0x21 ROOM_LIST_RESP / 0x22 ROOM_CREATE_REQ / 0x23 ROOM_JOIN_REQ ---

    public static byte[] encodeRoomListResp(List<RoomInfo> rooms) {
        BinaryWriter w = new BinaryWriter(64 + rooms.size() * 64);
        w.writeUInt16(rooms.size());
        for (RoomInfo room : rooms) {
            w.writeInt32(room.roomId())
                    .writeString(room.roomName())
                    .writeUInt8(room.mode().getCode())
                    .writeUInt8(room.status().getCode())
                    .writeUInt8(room.playerCount())
                    .writeUInt8(room.maxPlayers())
                    .writeUInt16(room.spectatorCount())
                    .writeUInt8(room.roundsToWin())
                    .writeString(room.player1Name())
                    .writeString(room.player2Name());
        }
        return w.toByteArray();
    }

    public static List<RoomInfo> decodeRoomListResp(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        int count = r.readUInt16();
        List<RoomInfo> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new RoomInfo(
                    r.readInt32(),
                    r.readString(),
                    GameMode.fromCode(r.readUInt8()),
                    RoomStatus.fromCode(r.readUInt8()),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt16(),
                    r.readUInt8(),
                    r.readString(),
                    r.readString()
            ));
        }
        return list;
    }

    public record RoomCreateReqMsg(String roomName, GameMode mode, int roundsToWin, int softBlockPercent) {}

    public static byte[] encodeRoomCreateReq(String roomName, GameMode mode, int roundsToWin, int softBlockPercent) {
        return new BinaryWriter(64)
                .writeString(roomName)
                .writeUInt8(mode.getCode())
                .writeUInt8(roundsToWin)
                .writeUInt8(softBlockPercent)
                .toByteArray();
    }

    public static RoomCreateReqMsg decodeRoomCreateReq(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new RoomCreateReqMsg(
                r.readString(),
                GameMode.fromCode(r.readUInt8()),
                r.readUInt8(),
                r.readUInt8()
        );
    }

    public record RoomJoinReqMsg(int roomId, RoomRole role) {}

    public static byte[] encodeRoomJoinReq(int roomId, RoomRole role) {
        return new BinaryWriter(8)
                .writeInt32(roomId)
                .writeUInt8(role.getCode())
                .toByteArray();
    }

    public static RoomJoinReqMsg decodeRoomJoinReq(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new RoomJoinReqMsg(r.readInt32(), RoomRole.fromCode(r.readUInt8()));
    }

    // --- 0x25 ROOM_STATE_PUSH / 0x26 PLAYER_READY_REQ ---

    public static byte[] encodeRoomStatePush(RoomStateData s) {
        BinaryWriter w = new BinaryWriter(128);
        w.writeInt32(s.roomId())
                .writeString(s.roomName())
                .writeUInt8(s.mode().getCode())
                .writeUInt8(s.status().getCode())
                .writeUInt8(s.yourRole().getCode())
                .writeInt8(s.yourSlot())
                .writeUInt8(s.roundsToWin())
                .writeString(s.player1Name())
                .writeBool(s.player1Ready())
                .writeString(s.player2Name())
                .writeBool(s.player2Ready())
                .writeUInt16(s.spectators().size());
        for (String spec : s.spectators()) {
            w.writeString(spec);
        }
        return w.toByteArray();
    }

    public static RoomStateData decodeRoomStatePush(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        int roomId = r.readInt32();
        String roomName = r.readString();
        GameMode mode = GameMode.fromCode(r.readUInt8());
        RoomStatus status = RoomStatus.fromCode(r.readUInt8());
        RoomRole yourRole = RoomRole.fromCode(r.readUInt8());
        int yourSlot = r.readInt8();
        int roundsToWin = r.readUInt8();
        String p1Name = r.readString();
        boolean p1Ready = r.readBool();
        String p2Name = r.readString();
        boolean p2Ready = r.readBool();
        int specCount = r.readUInt16();
        List<String> specs = new ArrayList<>(specCount);
        for (int i = 0; i < specCount; i++) {
            specs.add(r.readString());
        }
        return new RoomStateData(
                roomId, roomName, mode, status, yourRole, yourSlot, roundsToWin,
                p1Name, p1Ready, p2Name, p2Ready, specs
        );
    }

    public static byte[] encodePlayerReadyReq(boolean ready) {
        return new BinaryWriter(1).writeBool(ready).toByteArray();
    }

    public static boolean decodePlayerReadyReq(byte[] payload) {
        return new BinaryReader(payload).readBool();
    }

    // --- 0x27 MATCH_START_PUSH / 0x28 ROUND_END_PUSH / 0x29 MATCH_END_PUSH ---

    public record MatchStartMsg(int roomId, int mapWidth, int mapHeight, int roundsToWin,
                                int currentRound, String player1Name, String player2Name) {}

    public static byte[] encodeMatchStartPush(MatchStartMsg m) {
        return new BinaryWriter(64)
                .writeInt32(m.roomId())
                .writeUInt8(m.mapWidth())
                .writeUInt8(m.mapHeight())
                .writeUInt8(m.roundsToWin())
                .writeUInt8(m.currentRound())
                .writeString(m.player1Name())
                .writeString(m.player2Name())
                .toByteArray();
    }

    public static MatchStartMsg decodeMatchStartPush(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new MatchStartMsg(
                r.readInt32(),
                r.readUInt8(),
                r.readUInt8(),
                r.readUInt8(),
                r.readUInt8(),
                r.readString(),
                r.readString()
        );
    }

    public static byte[] encodeRoundEndPush(MatchSummary s) {
        return new BinaryWriter(96)
                .writeInt32(s.roomId())
                .writeUInt8(s.roundNumber())
                .writeInt8(s.winnerSlot())
                .writeString(s.winnerName())
                .writeUInt8(s.p1RoundsWon())
                .writeUInt8(s.p2RoundsWon())
                .writeInt32(s.p1Score())
                .writeInt32(s.p2Score())
                .writeString(s.reason())
                .toByteArray();
    }

    public static MatchSummary decodeRoundEndPush(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new MatchSummary(
                r.readInt32(),
                r.readUInt8(),
                r.readInt8(),
                r.readString(),
                r.readUInt8(),
                r.readUInt8(),
                r.readInt32(),
                r.readInt32(),
                r.readString()
        );
    }

    public static byte[] encodeMatchEndPush(MatchSummary s) {
        return new BinaryWriter(96)
                .writeInt32(s.roomId())
                .writeInt8(s.winnerSlot())
                .writeString(s.winnerName())
                .writeUInt8(s.p1RoundsWon())
                .writeUInt8(s.p2RoundsWon())
                .writeInt32(s.p1Score())
                .writeInt32(s.p2Score())
                .writeString(s.reason())
                .toByteArray();
    }

    public static MatchSummary decodeMatchEndPush(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new MatchSummary(
                r.readInt32(),
                0,
                r.readInt8(),
                r.readString(),
                r.readUInt8(),
                r.readUInt8(),
                r.readInt32(),
                r.readInt32(),
                r.readString()
        );
    }

    // --- 0x30 PLAYER_INPUT / 0x31 WORLD_SNAPSHOT / 0x32 SET_TRANSPORT_MODE ---

    public record PlayerInputMsg(int sessionId, int roomId, long inputTick, int inputMask) {}

    public static byte[] encodePlayerInput(int sessionId, int roomId, long inputTick, int inputMask) {
        return new BinaryWriter(13)
                .writeInt32(sessionId)
                .writeInt32(roomId)
                .writeUInt32(inputTick)
                .writeUInt8(inputMask)
                .toByteArray();
    }

    public static PlayerInputMsg decodePlayerInput(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new PlayerInputMsg(r.readInt32(), r.readInt32(), r.readUInt32(), r.readUInt8());
    }

    public static byte[] encodeWorldSnapshot(WorldSnapshot snap) {
        BinaryWriter w = new BinaryWriter(384);
        w.writeInt32(snap.roomId())
                .writeUInt32(snap.serverTick())
                .writeUInt8(snap.roundNumber())
                .writeUInt8(snap.roundsToWin())
                .writeInt32(snap.roundTimeLeftMs())
                .writeBool(snap.suddenDeathActive())
                .writeUInt8(snap.mapWidth())
                .writeUInt8(snap.mapHeight())
                .writeBytes(snap.tiles());

        w.writeUInt8(snap.players().size());
        for (PlayerState p : snap.players()) {
            w.writeUInt8(p.slot())
                    .writeFloat32(p.x())
                    .writeFloat32(p.y())
                    .writeBool(p.alive())
                    .writeUInt8(p.roundsWon())
                    .writeUInt8(p.maxBombs())
                    .writeUInt8(p.activeBombs())
                    .writeUInt8(p.blastRadius())
                    .writeUInt8(p.speedLevel())
                    .writeInt32(p.score())
                    .writeUInt8(p.facingDir());
        }

        w.writeUInt8(snap.bombs().size());
        for (BombState b : snap.bombs()) {
            w.writeUInt8(b.gridX())
                    .writeUInt8(b.gridY())
                    .writeUInt8(b.ownerSlot())
                    .writeUInt8(b.radius())
                    .writeUInt16(Math.max(0, Math.min(65535, b.fuseLeftMs())));
        }

        w.writeUInt8(snap.flames().size());
        for (FlameState f : snap.flames()) {
            w.writeUInt8(f.gridX())
                    .writeUInt8(f.gridY())
                    .writeUInt16(Math.max(0, Math.min(65535, f.ttlMs())));
        }

        w.writeUInt8(snap.bonuses().size());
        for (BonusState bn : snap.bonuses()) {
            w.writeUInt8(bn.gridX())
                    .writeUInt8(bn.gridY())
                    .writeUInt8(bn.type().getCode());
        }
        return w.toByteArray();
    }

    public static WorldSnapshot decodeWorldSnapshot(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        int roomId = r.readInt32();
        long serverTick = r.readUInt32();
        int roundNumber = r.readUInt8();
        int roundsToWin = r.readUInt8();
        int roundTimeLeftMs = r.readInt32();
        boolean suddenDeath = r.readBool();
        int mapWidth = r.readUInt8();
        int mapHeight = r.readUInt8();
        byte[] tiles = r.readBytes(mapWidth * mapHeight);

        int playerCount = r.readUInt8();
        List<PlayerState> players = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++) {
            players.add(new PlayerState(
                    r.readUInt8(),
                    r.readFloat32(),
                    r.readFloat32(),
                    r.readBool(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readInt32(),
                    r.readUInt8()
            ));
        }

        int bombCount = r.readUInt8();
        List<BombState> bombs = new ArrayList<>(bombCount);
        for (int i = 0; i < bombCount; i++) {
            bombs.add(new BombState(
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt16()
            ));
        }

        int flameCount = r.readUInt8();
        List<FlameState> flames = new ArrayList<>(flameCount);
        for (int i = 0; i < flameCount; i++) {
            flames.add(new FlameState(
                    r.readUInt8(),
                    r.readUInt8(),
                    r.readUInt16()
            ));
        }

        int bonusCount = r.readUInt8();
        List<BonusState> bonuses = new ArrayList<>(bonusCount);
        for (int i = 0; i < bonusCount; i++) {
            bonuses.add(new BonusState(
                    r.readUInt8(),
                    r.readUInt8(),
                    BonusType.fromCode(r.readUInt8())
            ));
        }

        return new WorldSnapshot(
                roomId, serverTick, roundNumber, roundsToWin, roundTimeLeftMs,
                suddenDeath, mapWidth, mapHeight, tiles, players, bombs, flames, bonuses
        );
    }

    public static byte[] encodeSetTransportMode(TransportMode mode) {
        return new BinaryWriter(1).writeUInt8(mode.getCode()).toByteArray();
    }

    public static TransportMode decodeSetTransportMode(byte[] payload) {
        return TransportMode.fromCode(new BinaryReader(payload).readUInt8());
    }

    // --- 0x40 CHAT_SEND / 0x41 CHAT_BROADCAST ---

    public record ChatSendMsg(ChatChannel channel, String text) {}

    public static byte[] encodeChatSend(ChatChannel channel, String text) {
        return new BinaryWriter(128)
                .writeUInt8(channel.getCode())
                .writeString(text)
                .toByteArray();
    }

    public static ChatSendMsg decodeChatSend(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new ChatSendMsg(ChatChannel.fromCode(r.readUInt8()), r.readString());
    }

    public static byte[] encodeChatBroadcast(ChatMessage m) {
        return new BinaryWriter(160)
                .writeUInt8(m.channel().getCode())
                .writeInt32(m.roomId())
                .writeString(m.senderName())
                .writeUInt8(m.senderRole().getCode())
                .writeInt64(m.timestampMs())
                .writeString(m.text())
                .toByteArray();
    }

    public static ChatMessage decodeChatBroadcast(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new ChatMessage(
                ChatChannel.fromCode(r.readUInt8()),
                r.readInt32(),
                r.readString(),
                RoomRole.fromCode(r.readUInt8()),
                r.readInt64(),
                r.readString()
        );
    }

    // --- 0x50 TOP_SCORES_REQ / 0x51 TOP_SCORES_RESP ---

    public static byte[] encodeTopScoresReq(int limit) {
        return new BinaryWriter(2).writeUInt16(limit).toByteArray();
    }

    public static int decodeTopScoresReq(byte[] payload) {
        return new BinaryReader(payload).readUInt16();
    }

    public static byte[] encodeTopScoresResp(List<ScoreEntry> entries) {
        BinaryWriter w = new BinaryWriter(32 + entries.size() * 48);
        w.writeUInt16(entries.size());
        for (ScoreEntry e : entries) {
            w.writeString(e.username())
                    .writeInt32(e.totalScore())
                    .writeInt32(e.bestMatchScore())
                    .writeInt32(e.wins())
                    .writeInt32(e.losses())
                    .writeInt32(e.draws())
                    .writeInt32(e.blocksDestroyed());
        }
        return w.toByteArray();
    }

    public static List<ScoreEntry> decodeTopScoresResp(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        int count = r.readUInt16();
        List<ScoreEntry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new ScoreEntry(
                    r.readString(),
                    r.readInt32(),
                    r.readInt32(),
                    r.readInt32(),
                    r.readInt32(),
                    r.readInt32(),
                    r.readInt32()
            ));
        }
        return list;
    }

    // --- 0x53 ACHIEVEMENTS_RESP / 0x54 ACHIEVEMENT_UNLOCKED_PUSH ---

    public static byte[] encodeAchievementsResp(List<AchievementInfo> items) {
        BinaryWriter w = new BinaryWriter(64 + items.size() * 80);
        w.writeUInt16(items.size());
        for (AchievementInfo a : items) {
            w.writeString(a.code())
                    .writeString(a.title())
                    .writeString(a.description())
                    .writeBool(a.unlocked())
                    .writeInt64(a.unlockedAtMs());
        }
        return w.toByteArray();
    }

    public static List<AchievementInfo> decodeAchievementsResp(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        int count = r.readUInt16();
        List<AchievementInfo> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new AchievementInfo(
                    r.readString(),
                    r.readString(),
                    r.readString(),
                    r.readBool(),
                    r.readInt64()
            ));
        }
        return list;
    }

    public static byte[] encodeAchievementUnlockedPush(AchievementInfo a) {
        return new BinaryWriter(96)
                .writeString(a.code())
                .writeString(a.title())
                .writeString(a.description())
                .writeInt64(a.unlockedAtMs())
                .toByteArray();
    }

    public static AchievementInfo decodeAchievementUnlockedPush(byte[] payload) {
        BinaryReader r = new BinaryReader(payload);
        return new AchievementInfo(
                r.readString(),
                r.readString(),
                r.readString(),
                true,
                r.readInt64()
        );
    }
}
