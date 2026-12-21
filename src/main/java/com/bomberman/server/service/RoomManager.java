package com.bomberman.server.service;

import com.bomberman.server.game.GameRoom;
import com.bomberman.server.network.ClientSession;
import com.bomberman.server.network.UdpServerLoop;
import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.RoomInfo;
import com.bomberman.shared.model.RoomRole;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

    /**
     * Выполняет один авторитарный шаг симуляции длительностью {@code dtMs} миллисекунд:
     * движение с Corner Assist, постановка бомб, сбор бонусов, взрывы с цепной реакцией и Sudden Death.
     *
     * @param p1InputMask битовая маска ввода игрока 1 ({@link InputMask})
     * @param p2InputMask битовая маска ввода игрока 2 ({@link InputMask})
     * @param dtMs        длительность тика в мс (по умолчанию 33 мс / 30 Гц)
     */

public class RoomManager {
    private final ConcurrentHashMap<Integer, GameRoom> rooms = new ConcurrentHashMap<>();
    private final AtomicInteger nextRoomId = new AtomicInteger(1);
    private final ScheduledExecutorService gameTickScheduler;
    private final DatabaseManager db;
    private final AchievementService achievementService;
    private final UdpServerLoop udpLoop;
    private final Runnable onRoomListChanged;

    public RoomManager(DatabaseManager db, AchievementService achievementService,
                       UdpServerLoop udpLoop, Runnable onRoomListChanged) {
        this.db = db;
        this.achievementService = achievementService;
        this.udpLoop = udpLoop;
        this.onRoomListChanged = onRoomListChanged;
        this.gameTickScheduler = Executors.newScheduledThreadPool(
                Math.max(2, Runtime.getRuntime().availableProcessors()),
                r -> {
                    Thread t = new Thread(r, "room-tick-worker");
                    t.setDaemon(true);
                    return t;
                }
        );
    }

    public GameRoom createRoom(ClientSession creator, String roomName,
                               int roundsToWin, int softBlockPercent) {
        leaveCurrentRoom(creator);
        if (rooms.size() >= Constants.MAX_ACTIVE_ROOMS) {
            return null;
        }
        int id = nextRoomId.getAndIncrement();
        String safeName = sanitizeRoomName(roomName, id);

        GameRoom room = new GameRoom(
                id, safeName, roundsToWin, softBlockPercent,
                db, achievementService, udpLoop, onRoomListChanged
        );
        rooms.put(id, room);
        room.join(creator, RoomRole.PLAYER);
        onRoomListChanged.run();
        return room;
    }

    public static String sanitizeRoomName(String rawName, int fallbackId) {
        if (rawName == null) {
            return "Комната #" + fallbackId;
        }
        String cleaned = rawName.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            return "Комната #" + fallbackId;
        }
        return cleaned.length() > 32 ? cleaned.substring(0, 32).trim() : cleaned;
    }

    public String joinRoom(ClientSession session, int roomId, RoomRole role) {
        GameRoom target = rooms.get(roomId);
        if (target == null) {
            return "Комната #" + roomId + " не найдена.";
        }
        leaveCurrentRoom(session);
        String err = target.join(session, role);
        if (err == null) {
            onRoomListChanged.run();
        }
        return err;
    }

    public void setPlayerReady(ClientSession session, boolean ready) {
        GameRoom room = rooms.get(session.getCurrentRoomId());
        if (room != null) {
            room.setReady(session, ready, gameTickScheduler);
        }
    }

    public void handleInput(ClientSession session, int roomId, int inputMask) {
        if (session.getCurrentRoomId() != roomId) return;
        GameRoom room = rooms.get(roomId);
        if (room != null) {
            room.applyPlayerInput(session, inputMask);
        }
    }

    public void leaveCurrentRoom(ClientSession session) {
        int rid = session.getCurrentRoomId();
        if (rid <= 0) return;
        GameRoom room = rooms.get(rid);
        if (room != null) {
            boolean empty = room.leave(session);
            if (empty) {
                rooms.remove(rid, room);
                onRoomListChanged.run();
            }
        } else {
            session.setCurrentRoomId(0);
        }
    }

    public GameRoom getRoom(int roomId) {
        return rooms.get(roomId);
    }

    public int getActiveRoomCount() {
        return rooms.size();
    }

    public List<RoomInfo> listRooms() {
        List<RoomInfo> list = new ArrayList<>();
        for (GameRoom room : rooms.values()) {
            list.add(room.toRoomInfo());
        }
        list.sort(Comparator.comparingInt(RoomInfo::roomId));
        return list;
    }

    public void shutdown() {
        for (GameRoom room : rooms.values()) {
            room.shutdown();
        }
        rooms.clear();
        gameTickScheduler.shutdownNow();
    }
}
