package com.bomberman.client.network;

import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.ProtocolCodec;

import java.util.List;

/**
 * Callback interface delivered from GameNetworkClient to GUI / tests.
 */
public interface NetworkListener {
    default void onConnected(int sessionId, int serverUdpPort) {}
    default void onDisconnected(String reason) {}
    default void onUdpBound(boolean accepted) {}
    default void onError(int code, String message) {}
    default void onAuthResult(AuthResult result) {}
    default void onRoomList(List<RoomInfo> rooms) {}
    default void onRoomState(RoomStateData state) {}
    default void onMatchStart(ProtocolCodec.MatchStartMsg msg) {}
    default void onWorldSnapshot(WorldSnapshot snapshot) {}
    default void onRoundEnd(MatchSummary summary) {}
    default void onMatchEnd(MatchSummary summary) {}
    default void onChatMessage(ChatMessage message) {}
    default void onTopScores(List<ScoreEntry> scores) {}
    default void onAchievements(List<AchievementInfo> achievements) {}
    default void onAchievementUnlocked(AchievementInfo achievement) {}
}
