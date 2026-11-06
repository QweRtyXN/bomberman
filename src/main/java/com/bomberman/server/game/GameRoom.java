package com.bomberman.server.game;

import com.bomberman.server.network.ClientSession;
import com.bomberman.server.network.UdpServerLoop;
import com.bomberman.server.service.AchievementService;
import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.MsgType;
import com.bomberman.shared.protocol.ProtocolCodec;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Isolated authoritative game room supporting 1v1 PvP or PvE (vs ServerBot)
 * plus unlimited simultaneous spectators and a dedicated room chat.
 */
public class GameRoom {
    public static final String BOT_NAME = "ServerBot (AI)";

    private final int roomId;
    private final String roomName;
    private final GameMode mode;
    private final int roundsToWin;
    private final int softBlockPercent;
    private final DatabaseManager db;
    private final AchievementService achievementService;
    private final UdpServerLoop udpLoop;
    private final Runnable onRoomChangedCallback;

    private final Object lock = new Object();
    private RoomStatus status = RoomStatus.WAITING;
    private ClientSession player1;
    private ClientSession player2;
    private boolean player1Ready;
    private boolean player2Ready;
    private final List<ClientSession> spectators = new CopyOnWriteArrayList<>();

    private GameEngine engine;
    private BotAI botAI;
    private volatile int p1InputMask;
    private volatile int p2InputMask;
    private int intermissionLeftMs;
    private ScheduledFuture<?> tickTask;

    public GameRoom(int roomId, String roomName, GameMode mode, int roundsToWin, int softBlockPercent,
                    DatabaseManager db, AchievementService achievementService,
                    UdpServerLoop udpLoop, Runnable onRoomChangedCallback) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.mode = mode;
        this.roundsToWin = Math.max(1, Math.min(5, roundsToWin));
        this.softBlockPercent = Math.max(25, Math.min(80, softBlockPercent));
        this.db = db;
        this.achievementService = achievementService;
        this.udpLoop = udpLoop;
        this.onRoomChangedCallback = onRoomChangedCallback;
        if (mode == GameMode.PVE) {
            this.player2Ready = true;
            this.botAI = new BotAI(1);
        }
    }

    public int getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public GameMode getMode() { return mode; }

    public RoomInfo toRoomInfo() {
        synchronized (lock) {
            int pCount = (player1 != null ? 1 : 0) + (mode == GameMode.PVE ? 1 : (player2 != null ? 1 : 0));
            String p1Name = player1 != null ? player1.getUsername() : "";
            String p2Name = mode == GameMode.PVE ? BOT_NAME : (player2 != null ? player2.getUsername() : "");
            return new RoomInfo(roomId, roomName, mode, status, pCount, 2,
                    spectators.size(), roundsToWin, p1Name, p2Name);
        }
    }

    public String join(ClientSession session, RoomRole role) {
        synchronized (lock) {
            if (role == RoomRole.SPECTATOR) {
                if (!spectators.contains(session)) {
                    spectators.add(session);
                }
                session.setCurrentRoomId(roomId);
                session.setCurrentRole(RoomRole.SPECTATOR);
                broadcastRoomStateLocked();
                // Immediately send latest arena snapshot if a game is currently running
                if (status == RoomStatus.PLAYING && engine != null) {
                    session.sendTcp(MsgType.MATCH_START_PUSH, ProtocolCodec.encodeMatchStartPush(buildMatchStartMsgLocked()));
                    session.sendRealtime(MsgType.WORLD_SNAPSHOT,
                            ProtocolCodec.encodeWorldSnapshot(engine.buildSnapshot(roomId)), udpLoop);
                }
                // Unlock Spectator achievement
                achievementService.tryUnlock(session.getUserId(), "SPECTATOR_FAN")
                        .ifPresent(a -> session.sendTcp(MsgType.ACHIEVEMENT_UNLOCKED_PUSH,
                                ProtocolCodec.encodeAchievementUnlockedPush(a)));
                broadcastSystemChatLocked(session.getUsername() + " подключился как зритель.");
                return null;
            }

            // Joining as PLAYER
            if (status == RoomStatus.PLAYING) {
                return "Матч уже идёт. Вы можете подключиться как зритель (Spectator).";
            }
            if (player1 == null) {
                player1 = session;
                player1Ready = false;
            } else if (mode == GameMode.PVP && player2 == null) {
                player2 = session;
                player2Ready = false;
            } else {
                return "В комнате нет свободных мест для игроков. Подключитесь как зритель.";
            }

            if (status == RoomStatus.FINISHED) {
                status = RoomStatus.WAITING;
            }
            session.setCurrentRoomId(roomId);
            session.setCurrentRole(RoomRole.PLAYER);
            broadcastRoomStateLocked();
            broadcastSystemChatLocked(session.getUsername() + " вошёл в комнату.");
            return null;
        }
    }

    public void setReady(ClientSession session, boolean ready, ScheduledExecutorService scheduler) {
        synchronized (lock) {
            if (status == RoomStatus.PLAYING) return;
            if (session == player1) {
                player1Ready = ready;
            } else if (session == player2) {
                player2Ready = ready;
            } else {
                return;
            }
            if (status == RoomStatus.FINISHED) {
                status = RoomStatus.WAITING;
            }
            broadcastRoomStateLocked();

            boolean bothReady = player1 != null && player1Ready
                    && (mode == GameMode.PVE || (player2 != null && player2Ready));
            if (bothReady) {
                startMatchLocked(scheduler);
            }
        }
        onRoomChangedCallback.run();
    }

    private void startMatchLocked(ScheduledExecutorService scheduler) {
        status = RoomStatus.PLAYING;
        p1InputMask = 0;
        p2InputMask = 0;
        intermissionLeftMs = 0;
        engine = new GameEngine(roundsToWin, softBlockPercent, new Random());
        if (mode == GameMode.PVE) {
            botAI = new BotAI(1);
        }

        broadcastRoomStateLocked();
        byte[] startPayload = ProtocolCodec.encodeMatchStartPush(buildMatchStartMsgLocked());
        broadcastTcpToAllLocked(MsgType.MATCH_START_PUSH, startPayload);
        broadcastSystemChatLocked("Матч начался! Игра до " + roundsToWin + " побед(ы).");

        // Push initial frame immediately so clients see the arena on frame 0
        byte[] snapBytes = ProtocolCodec.encodeWorldSnapshot(engine.buildSnapshot(roomId));
        broadcastRealtimeToAllLocked(MsgType.WORLD_SNAPSHOT, snapBytes);

        if (tickTask != null) {
            tickTask.cancel(false);
        }
        tickTask = scheduler.scheduleAtFixedRate(
                this::onTickSafe,
                Constants.TICK_INTERVAL_MS,
                Constants.TICK_INTERVAL_MS,
                TimeUnit.MILLISECONDS
        );
    }

    private void onTickSafe() {
        try {
            onTick();
        } catch (Throwable t) {
            System.err.println("[ROOM " + roomId + "] Tick error: " + t.getMessage());
            t.printStackTrace();
        }
    }

    private void onTick() {
        boolean notifyLobby = false;
        synchronized (lock) {
            if (status != RoomStatus.PLAYING || engine == null) {
                stopTickTaskLocked();
                return;
            }

            if (intermissionLeftMs > 0) {
                intermissionLeftMs -= Constants.TICK_INTERVAL_MS;
                if (intermissionLeftMs <= 0) {
                    engine.startNextRound();
                    p1InputMask = 0;
                    p2InputMask = 0;
                    broadcastTcpToAllLocked(MsgType.MATCH_START_PUSH,
                            ProtocolCodec.encodeMatchStartPush(buildMatchStartMsgLocked()));
                }
                byte[] snap = ProtocolCodec.encodeWorldSnapshot(engine.buildSnapshot(roomId));
                broadcastRealtimeToAllLocked(MsgType.WORLD_SNAPSHOT, snap);
                return;
            }

            int m1 = p1InputMask;
            int m2 = (mode == GameMode.PVE && botAI != null) ? botAI.decideInput(engine) : p2InputMask;
            GameEngine.TickOutcome outcome = engine.step(m1, m2, Constants.TICK_INTERVAL_MS);

            // Live chain-reaction achievements
            for (int slot : outcome.chainReactionSlots()) {
                ClientSession s = slot == 0 ? player1 : player2;
                if (s != null) {
                    achievementService.tryUnlock(s.getUserId(), "CHAIN_REACTION")
                            .ifPresent(a -> s.sendTcp(MsgType.ACHIEVEMENT_UNLOCKED_PUSH,
                                    ProtocolCodec.encodeAchievementUnlockedPush(a)));
                }
            }

            byte[] snap = ProtocolCodec.encodeWorldSnapshot(engine.buildSnapshot(roomId));
            broadcastRealtimeToAllLocked(MsgType.WORLD_SNAPSHOT, snap);

            if (outcome.roundEnded()) {
                String roundWinnerName = slotNameLocked(outcome.roundWinnerSlot());
                MatchSummary roundSummary = new MatchSummary(
                        roomId,
                        engine.getCurrentRound(),
                        outcome.roundWinnerSlot(),
                        roundWinnerName,
                        engine.getPlayer(0).roundsWon,
                        engine.getPlayer(1).roundsWon,
                        engine.getPlayer(0).score,
                        engine.getPlayer(1).score,
                        outcome.roundEndReason()
                );
                broadcastTcpToAllLocked(MsgType.ROUND_END_PUSH, ProtocolCodec.encodeRoundEndPush(roundSummary));

                if (outcome.matchEnded()) {
                    finishMatchLocked(outcome.matchWinnerSlot(), outcome.matchEndReason());
                    notifyLobby = true;
                } else {
                    intermissionLeftMs = Constants.ROUND_INTERMISSION_MS;
                }
            }
        }
        if (notifyLobby) {
            onRoomChangedCallback.run();
        }
    }

    private void finishMatchLocked(int winnerSlot, String reason) {
        stopTickTaskLocked();
        status = RoomStatus.FINISHED;
        player1Ready = false;
        player2Ready = (mode == GameMode.PVE);

        GameEngine.EnginePlayer ep1 = engine.getPlayer(0);
        GameEngine.EnginePlayer ep2 = engine.getPlayer(1);
        Integer p1Uid = player1 != null ? player1.getUserId() : null;
        Integer p2Uid = (mode == GameMode.PVP && player2 != null) ? player2.getUserId() : null;
        Integer winUid = winnerSlot == 0 ? p1Uid : (winnerSlot == 1 ? p2Uid : null);
        boolean isDraw = winnerSlot < 0;

        db.recordMatch(roomName, mode, p1Uid, p2Uid, winUid,
                ep1.score, ep2.score,
                ep1.blocksDestroyed, ep2.blocksDestroyed,
                ep1.bombsPlaced, ep2.bombsPlaced,
                isDraw);

        String winnerName = slotNameLocked(winnerSlot);
        MatchSummary matchSummary = new MatchSummary(
                roomId,
                engine.getCurrentRound(),
                winnerSlot,
                winnerName,
                ep1.roundsWon,
                ep2.roundsWon,
                ep1.score,
                ep2.score,
                reason
        );
        broadcastTcpToAllLocked(MsgType.MATCH_END_PUSH, ProtocolCodec.encodeMatchEndPush(matchSummary));
        broadcastSystemChatLocked("Матч завершён! Победитель: " + (isDraw ? "Ничья" : winnerName) + ".");

        // Evaluate achievements for human participants
        if (player1 != null) {
            List<AchievementInfo> unlocked = achievementService.evaluateAfterMatch(
                    player1.getUserId(), winnerSlot == 0, ep2.roundsWon, roundsToWin, mode);
            for (AchievementInfo a : unlocked) {
                player1.sendTcp(MsgType.ACHIEVEMENT_UNLOCKED_PUSH, ProtocolCodec.encodeAchievementUnlockedPush(a));
            }
        }
        if (player2 != null) {
            List<AchievementInfo> unlocked = achievementService.evaluateAfterMatch(
                    player2.getUserId(), winnerSlot == 1, ep1.roundsWon, roundsToWin, mode);
            for (AchievementInfo a : unlocked) {
                player2.sendTcp(MsgType.ACHIEVEMENT_UNLOCKED_PUSH, ProtocolCodec.encodeAchievementUnlockedPush(a));
            }
        }

        broadcastRoomStateLocked();
    }

    public void applyPlayerInput(ClientSession session, int inputMask) {
        // Strictly ignore inputs from spectators or non-playing sessions
        if (session.getCurrentRole() != RoomRole.PLAYER) return;
        if (status != RoomStatus.PLAYING) return;
        if (session == player1) {
            p1InputMask = inputMask & 0x1F;
        } else if (session == player2) {
            p2InputMask = inputMask & 0x1F;
        }
    }

    /**
     * Removes a client from the room. Returns true if the room is now completely empty
     * of human players and spectators and can be cleaned up.
     */
    public boolean leave(ClientSession session) {
        boolean isEmpty;
        synchronized (lock) {
            boolean wasP1 = (session == player1);
            boolean wasP2 = (session == player2);
            boolean wasSpec = spectators.remove(session);

            if (!wasP1 && !wasP2 && !wasSpec) {
                return isEmptyLocked();
            }

            session.setCurrentRoomId(0);
            session.setCurrentRole(RoomRole.PLAYER);

            if (wasP1 || wasP2) {
                String leaverName = session.getUsername();
                if (status == RoomStatus.PLAYING && engine != null) {
                    // Award technical victory to the remaining player while still recording both user IDs in DB
                    int winnerSlot = wasP1 ? 1 : 0;
                    finishMatchLocked(winnerSlot, "Соперник (" + leaverName + ") покинул матч.");
                    if (wasP1) {
                        player1 = null;
                        player1Ready = false;
                    }
                    if (wasP2) {
                        player2 = null;
                        player2Ready = false;
                    }
                    broadcastRoomStateLocked();
                } else {
                    if (wasP1) {
                        player1 = null;
                        player1Ready = false;
                    }
                    if (wasP2) {
                        player2 = null;
                        player2Ready = false;
                    }
                    broadcastSystemChatLocked(leaverName + " покинул комнату.");
                    broadcastRoomStateLocked();
                }
            } else {
                broadcastSystemChatLocked("Зритель " + session.getUsername() + " покинул комнату.");
                broadcastRoomStateLocked();
            }

            isEmpty = isEmptyLocked();
            if (isEmpty) {
                stopTickTaskLocked();
            }
        }
        onRoomChangedCallback.run();
        return isEmpty;
    }

    public void broadcastChat(ClientSession sender, String text) {
        synchronized (lock) {
            ChatMessage msg = new ChatMessage(
                    ChatChannel.ROOM,
                    roomId,
                    sender.getUsername(),
                    sender.getCurrentRole(),
                    System.currentTimeMillis(),
                    text
            );
            broadcastTcpToAllLocked(MsgType.CHAT_BROADCAST, ProtocolCodec.encodeChatBroadcast(msg));
        }
    }

    private void broadcastSystemChatLocked(String text) {
        ChatMessage msg = new ChatMessage(
                ChatChannel.ROOM,
                roomId,
                "Сервер",
                RoomRole.SYSTEM,
                System.currentTimeMillis(),
                text
        );
        broadcastTcpToAllLocked(MsgType.CHAT_BROADCAST, ProtocolCodec.encodeChatBroadcast(msg));
    }

    private void broadcastRoomStateLocked() {
        List<String> specNames = new ArrayList<>();
        for (ClientSession s : spectators) {
            specNames.add(s.getUsername());
        }
        String p1Name = player1 != null ? player1.getUsername() : "";
        String p2Name = mode == GameMode.PVE ? BOT_NAME : (player2 != null ? player2.getUsername() : "");

        if (player1 != null) {
            RoomStateData state = new RoomStateData(roomId, roomName, mode, status,
                    RoomRole.PLAYER, 0, roundsToWin, p1Name, player1Ready, p2Name, player2Ready, specNames);
            player1.sendTcp(MsgType.ROOM_STATE_PUSH, ProtocolCodec.encodeRoomStatePush(state));
        }
        if (player2 != null) {
            RoomStateData state = new RoomStateData(roomId, roomName, mode, status,
                    RoomRole.PLAYER, 1, roundsToWin, p1Name, player1Ready, p2Name, player2Ready, specNames);
            player2.sendTcp(MsgType.ROOM_STATE_PUSH, ProtocolCodec.encodeRoomStatePush(state));
        }
        for (ClientSession spec : spectators) {
            RoomStateData state = new RoomStateData(roomId, roomName, mode, status,
                    RoomRole.SPECTATOR, -1, roundsToWin, p1Name, player1Ready, p2Name, player2Ready, specNames);
            spec.sendTcp(MsgType.ROOM_STATE_PUSH, ProtocolCodec.encodeRoomStatePush(state));
        }
    }

    private ProtocolCodec.MatchStartMsg buildMatchStartMsgLocked() {
        String p1Name = player1 != null ? player1.getUsername() : "Игрок 1";
        String p2Name = mode == GameMode.PVE ? BOT_NAME : (player2 != null ? player2.getUsername() : "Игрок 2");
        return new ProtocolCodec.MatchStartMsg(
                roomId, Constants.MAP_WIDTH, Constants.MAP_HEIGHT,
                roundsToWin, engine != null ? engine.getCurrentRound() : 1,
                p1Name, p2Name
        );
    }

    private String slotNameLocked(int slot) {
        if (slot == 0) return player1 != null ? player1.getUsername() : "Игрок 1";
        if (slot == 1) return mode == GameMode.PVE ? BOT_NAME : (player2 != null ? player2.getUsername() : "Игрок 2");
        return "Ничья";
    }

    private void broadcastTcpToAllLocked(MsgType type, byte[] payload) {
        if (player1 != null) player1.sendTcp(type, payload);
        if (player2 != null) player2.sendTcp(type, payload);
        for (ClientSession s : spectators) {
            s.sendTcp(type, payload);
        }
    }

    private void broadcastRealtimeToAllLocked(MsgType type, byte[] payload) {
        if (player1 != null) player1.sendRealtime(type, payload, udpLoop);
        if (player2 != null) player2.sendRealtime(type, payload, udpLoop);
        for (ClientSession s : spectators) {
            s.sendRealtime(type, payload, udpLoop);
        }
    }

    private boolean isEmptyLocked() {
        return player1 == null && player2 == null && spectators.isEmpty();
    }

    private void stopTickTaskLocked() {
        if (tickTask != null) {
            tickTask.cancel(false);
            tickTask = null;
        }
    }

    public void shutdown() {
        synchronized (lock) {
            stopTickTaskLocked();
        }
    }
}
