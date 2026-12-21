package com.bomberman.server.service;

import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.model.AchievementInfo;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
     * Вычисляет 256-битный хэш пароля по алгоритму PBKDF2-HMAC-SHA256 (100 000 итераций)
     * с уникальной случайной солью; временный массив символов очищается через {@code clearPassword()}.
     */

public class AchievementService {
    public record Definition(String code, String title, String description) {}

    public static final List<Definition> ALL_DEFINITIONS = List.of(
            new Definition("FIRST_BLOOD", "Первая победа", "Выиграйте свой первый матч в Bomberman."),
            new Definition("CHAIN_REACTION", "Цепная реакция", "Вызовите цепную детонацию двух или более бомб."),
            new Definition("DEMOLITIONIST", "Подрывник", "Разрушьте суммарно 30 кирпичных блоков."),
            new Definition("FLAWLESS", "Сухая победа", "Выиграйте матч 1v1, не проиграв ни одного раунда."),
            new Definition("VETERAN", "Ветеран арены", "Одержите суммарно 3 победы в матчах 1v1."),
            new Definition("BOMB_MASTER", "Мастер бомб", "Установите суммарно 20 бомб."),
            new Definition("CHAT_ACTIVE", "Голос арены", "Отправьте сообщение в игровой чат."),
            new Definition("SPECTATOR_FAN", "Зритель", "Подключитесь к матчу в режиме наблюдателя (Spectator Mode).")
    );

    private static final Map<String, Definition> BY_CODE = new LinkedHashMap<>();
    static {
        for (Definition d : ALL_DEFINITIONS) {
            BY_CODE.put(d.code(), d);
        }
    }

    private final DatabaseManager db;
    // Tracks unlocked codes per user in memory to avoid redundant DB writes on frequent events
    private final Set<String> unlockedCache = ConcurrentHashMap.newKeySet();

    public AchievementService(DatabaseManager db) {
        this.db = db;
    }

    public List<AchievementInfo> getAllForUser(int userId) {
        Map<String, Long> unlocked = db.getUnlockedAchievements(userId);
        List<AchievementInfo> result = new ArrayList<>(ALL_DEFINITIONS.size());
        for (Definition def : ALL_DEFINITIONS) {
            Long ts = unlocked.get(def.code());
            result.add(new AchievementInfo(
                    def.code(),
                    def.title(),
                    def.description(),
                    ts != null,
                    ts != null ? ts : 0L
            ));
        }
        return result;
    }

    public Optional<AchievementInfo> tryUnlock(int userId, String code) {
        if (userId <= 0) return Optional.empty();
        Definition def = BY_CODE.get(code);
        if (def == null) return Optional.empty();
        String cacheKey = userId + ":" + code;
        if (unlockedCache.contains(cacheKey)) {
            return Optional.empty();
        }
        long ts = db.unlockAchievement(userId, code);
        unlockedCache.add(cacheKey);
        if (ts > 0) {
            return Optional.of(new AchievementInfo(def.code(), def.title(), def.description(), true, ts));
        }
        return Optional.empty();
    }

    public List<AchievementInfo> evaluateAfterMatch(int userId, boolean won, int opponentRoundsWon,
                                                    int roundsToWin) {
        List<AchievementInfo> newlyUnlocked = new ArrayList<>();
        if (userId <= 0) return newlyUnlocked;

        if (won) {
            tryUnlock(userId, "FIRST_BLOOD").ifPresent(newlyUnlocked::add);
            if (opponentRoundsWon == 0 && roundsToWin >= 1) {
                tryUnlock(userId, "FLAWLESS").ifPresent(newlyUnlocked::add);
            }
        }

        DatabaseManager.UserStats stats = db.getUserStats(userId);
        if (stats != null) {
            if (stats.wins() >= 3) {
                tryUnlock(userId, "VETERAN").ifPresent(newlyUnlocked::add);
            }
            if (stats.blocksDestroyed() >= 30) {
                tryUnlock(userId, "DEMOLITIONIST").ifPresent(newlyUnlocked::add);
            }
            if (stats.bombsPlaced() >= 20) {
                tryUnlock(userId, "BOMB_MASTER").ifPresent(newlyUnlocked::add);
            }
        }
        return newlyUnlocked;
    }
}
