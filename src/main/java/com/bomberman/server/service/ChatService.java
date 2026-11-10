package com.bomberman.server.service;

import com.bomberman.server.game.GameRoom;
import com.bomberman.server.network.ClientSession;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.ChatChannel;
import com.bomberman.shared.model.ChatMessage;
import com.bomberman.shared.model.RoomRole;
import com.bomberman.shared.protocol.MsgType;
import com.bomberman.shared.protocol.ProtocolCodec;

import java.util.Collection;

/**
 * Handles both global lobby chat and per-room chat (shared between players and spectators)
 * with validation and per-client rate limiting.
 */
public class ChatService {
    private static final int MAX_CHAT_LEN = 300;
    private static final long MIN_INTERVAL_MS = 250;

    private final RoomManager roomManager;
    private final AchievementService achievementService;

    public ChatService(RoomManager roomManager, AchievementService achievementService) {
        this.roomManager = roomManager;
        this.achievementService = achievementService;
    }

    public void handleChat(ClientSession sender, ChatChannel channel, String rawText,
                           Collection<ClientSession> allSessions) {
        if (!sender.isAuthenticated()) {
            sender.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(Constants.ERR_AUTH, "Требуется авторизация."));
            return;
        }
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) return;
        if (text.length() > MAX_CHAT_LEN) {
            text = text.substring(0, MAX_CHAT_LEN);
        }

        long now = System.currentTimeMillis();
        if (!sender.allowChatMessage(now, MIN_INTERVAL_MS)) {
            sender.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(
                    Constants.ERR_RATE_LIMIT, "Слишком частая отправка сообщений."));
            return;
        }

        // Unlock social achievement
        achievementService.tryUnlock(sender.getUserId(), "CHAT_ACTIVE")
                .ifPresent(a -> sender.sendTcp(MsgType.ACHIEVEMENT_UNLOCKED_PUSH,
                        ProtocolCodec.encodeAchievementUnlockedPush(a)));

        if (channel == ChatChannel.ROOM) {
            int roomId = sender.getCurrentRoomId();
            GameRoom room = roomManager.getRoom(roomId);
            if (room != null) {
                room.broadcastChat(sender, text);
            } else {
                sender.sendTcp(MsgType.ERROR, ProtocolCodec.encodeError(
                        Constants.ERR_ROOM, "Вы не находитесь в игровой комнате."));
            }
            return;
        }

        // GLOBAL lobby chat
        ChatMessage msg = new ChatMessage(
                ChatChannel.GLOBAL,
                0,
                sender.getUsername(),
                RoomRole.PLAYER,
                now,
                text
        );
        byte[] payload = ProtocolCodec.encodeChatBroadcast(msg);
        for (ClientSession peer : allSessions) {
            if (peer.isAuthenticated() && !peer.isClosed()) {
                peer.sendTcp(MsgType.CHAT_BROADCAST, payload);
            }
        }
    }
}
