package com.bomberman.server.storage;

import com.bomberman.shared.model.AuthResult;
import com.bomberman.shared.model.ScoreEntry;

import javax.crypto.SecretKey;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/**
     * Вычисляет 256-битный хэш пароля по алгоритму PBKDF2-HMAC-SHA256 (100 000 итераций)
     * с уникальной случайной солью; временный массив символов очищается через {@code clearPassword()}.
     */

public class DatabaseManager implements AutoCloseable {
    private final String jdbcUrl;
    private final SecretKey aesKey;
    private final Object dbLock = new Object();

    public record UserStats(
            int userId,
            String username,
            int totalScore,
            int bestMatchScore,
            int wins,
            int losses,
            int draws,
            int blocksDestroyed,
            int bombsPlaced
    ) {}

    public DatabaseManager(Path dbPath, Path keyPath) {
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
        this.aesKey = CryptoUtil.loadOrCreateAesKey(keyPath);
        initSchema();
    }

    private Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
            st.execute("PRAGMA journal_mode = WAL;");
        }
        return conn;
    }

    private void initSchema() {
        synchronized (dbLock) {
            try (Connection conn = openConnection(); Statement st = conn.createStatement()) {
                st.execute("""
                        CREATE TABLE IF NOT EXISTS users (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                            password_hash BLOB NOT NULL,
                            password_salt BLOB NOT NULL,
                            encrypted_email BLOB NOT NULL,
                            email_iv BLOB NOT NULL,
                            created_at INTEGER NOT NULL
                        );
                        """);

                st.execute("""
                        CREATE TABLE IF NOT EXISTS player_stats (
                            user_id INTEGER PRIMARY KEY,
                            total_score INTEGER NOT NULL DEFAULT 0,
                            best_match_score INTEGER NOT NULL DEFAULT 0,
                            wins INTEGER NOT NULL DEFAULT 0,
                            losses INTEGER NOT NULL DEFAULT 0,
                            draws INTEGER NOT NULL DEFAULT 0,
                            blocks_destroyed INTEGER NOT NULL DEFAULT 0,
                            bombs_placed INTEGER NOT NULL DEFAULT 0,
                            updated_at INTEGER NOT NULL,
                            FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
                        );
                        """);

                st.execute("""
                        CREATE TABLE IF NOT EXISTS match_history (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            room_name TEXT NOT NULL,
                            mode TEXT NOT NULL,
                            player1_id INTEGER,
                            player2_id INTEGER,
                            winner_id INTEGER,
                            score1 INTEGER NOT NULL,
                            score2 INTEGER NOT NULL,
                            finished_at INTEGER NOT NULL
                        );
                        """);

                st.execute("""
                        CREATE TABLE IF NOT EXISTS user_achievements (
                            user_id INTEGER NOT NULL,
                            achievement_code TEXT NOT NULL,
                            unlocked_at INTEGER NOT NULL,
                            PRIMARY KEY (user_id, achievement_code),
                            FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
                        );
                        """);
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to initialize SQLite schema", e);
            }
        }
    }

    public AuthResult registerUser(String username, String password, String email) {
        synchronized (dbLock) {
            long now = System.currentTimeMillis();
            byte[] salt = CryptoUtil.generateSalt();
            byte[] hash = CryptoUtil.hashPassword(password, salt);
            CryptoUtil.EncryptedData encEmail = CryptoUtil.encryptAesGcm(email == null ? "" : email.trim(), aesKey);

            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try {
                    int userId;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO users(username, password_hash, password_salt, encrypted_email, email_iv, created_at) " +
                                    "VALUES (?, ?, ?, ?, ?, ?)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, username);
                        ps.setBytes(2, hash);
                        ps.setBytes(3, salt);
                        ps.setBytes(4, encEmail.ciphertext());
                        ps.setBytes(5, encEmail.iv());
                        ps.setLong(6, now);
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("No generated user ID returned");
                            }
                            userId = keys.getInt(1);
                        }
                    }

                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO player_stats(user_id, updated_at) VALUES (?, ?)")) {
                        ps.setInt(1, userId);
                        ps.setLong(2, now);
                        ps.executeUpdate();
                    }

                    conn.commit();
                    return new AuthResult(true, userId, username, email == null ? "" : email.trim(),
                            0, 0, 0, "Регистрация успешна!");
                } catch (SQLException ex) {
                    conn.rollback();
                    boolean isUniqueConstraint = ex.getErrorCode() == 19
                            && ex.getMessage() != null
                            && ex.getMessage().toUpperCase().contains("UNIQUE");
                    if (isUniqueConstraint) {

                        return new AuthResult(false, 0, "", "", 0, 0, 0,
                                "Имя пользователя уже занято.");
                    }
                    throw ex;
                }
            } catch (SQLException e) {
                return new AuthResult(false, 0, "", "", 0, 0, 0, "Ошибка БД: " + e.getMessage());
            }
        }
    }

    public AuthResult authenticateUser(String username, String password) {
        synchronized (dbLock) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT u.id, u.username, u.password_hash, u.password_salt, u.encrypted_email, u.email_iv, " +
                                 "s.total_score, s.wins, s.losses " +
                                 "FROM users u JOIN player_stats s ON s.user_id = u.id WHERE u.username = ?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return new AuthResult(false, 0, "", "", 0, 0, 0, "Неверный логин или пароль.");
                    }
                    byte[] expectedHash = rs.getBytes("password_hash");
                    byte[] salt = rs.getBytes("password_salt");
                    if (!CryptoUtil.verifyPassword(password, salt, expectedHash)) {
                        return new AuthResult(false, 0, "", "", 0, 0, 0, "Неверный логин или пароль.");
                    }
                    int userId = rs.getInt("id");
                    String canonicalName = rs.getString("username");
                    String email = CryptoUtil.decryptAesGcm(
                            rs.getBytes("encrypted_email"),
                            rs.getBytes("email_iv"),
                            aesKey
                    );
                    return new AuthResult(
                            true,
                            userId,
                            canonicalName,
                            email,
                            rs.getInt("total_score"),
                            rs.getInt("wins"),
                            rs.getInt("losses"),
                            "Вход выполнен успешно."
                    );
                }
            } catch (SQLException e) {
                return new AuthResult(false, 0, "", "", 0, 0, 0, "Ошибка БД: " + e.getMessage());
            }
        }
    }

    public void recordMatch(String roomName,
                            Integer p1UserId, Integer p2UserId, Integer winnerUserId,
                            int p1Score, int p2Score,
                            int p1Blocks, int p2Blocks,
                            int p1Bombs, int p2Bombs,
                            boolean isDraw) {
        synchronized (dbLock) {
            long now = System.currentTimeMillis();
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO match_history(room_name, mode, player1_id, player2_id, winner_id, score1, score2, finished_at) " +
                                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                        ps.setString(1, roomName);
                        ps.setString(2, "PVP");
                        if (p1UserId != null) ps.setInt(3, p1UserId); else ps.setNull(3, Types.INTEGER);
                        if (p2UserId != null) ps.setInt(4, p2UserId); else ps.setNull(4, Types.INTEGER);
                        if (winnerUserId != null) ps.setInt(5, winnerUserId); else ps.setNull(5, Types.INTEGER);
                        ps.setInt(6, p1Score);
                        ps.setInt(7, p2Score);
                        ps.setLong(8, now);
                        ps.executeUpdate();
                    }

                    if (p1UserId != null) {
                        boolean won = !isDraw && winnerUserId != null && winnerUserId.equals(p1UserId);
                        boolean lost = !isDraw && !won;
                        updatePlayerStats(conn, p1UserId, p1Score, won, lost, isDraw, p1Blocks, p1Bombs, now);
                    }
                    if (p2UserId != null) {
                        boolean won = !isDraw && winnerUserId != null && winnerUserId.equals(p2UserId);
                        boolean lost = !isDraw && !won;
                        updatePlayerStats(conn, p2UserId, p2Score, won, lost, isDraw, p2Blocks, p2Bombs, now);
                    }
                    conn.commit();
                } catch (SQLException ex) {
                    conn.rollback();
                    throw ex;
                }
            } catch (SQLException e) {
                System.err.println("[DB] Failed to record match: " + e.getMessage());
            }
        }
    }

    private void updatePlayerStats(Connection conn, int userId, int matchScore,
                                   boolean won, boolean lost, boolean draw,
                                   int blocks, int bombs, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE player_stats SET " +
                        "total_score = total_score + ?, " +
                        "best_match_score = MAX(best_match_score, ?), " +
                        "wins = wins + ?, " +
                        "losses = losses + ?, " +
                        "draws = draws + ?, " +
                        "blocks_destroyed = blocks_destroyed + ?, " +
                        "bombs_placed = bombs_placed + ?, " +
                        "updated_at = ? " +
                        "WHERE user_id = ?")) {
            ps.setInt(1, matchScore);
            ps.setInt(2, matchScore);
            ps.setInt(3, won ? 1 : 0);
            ps.setInt(4, lost ? 1 : 0);
            ps.setInt(5, draw ? 1 : 0);
            ps.setInt(6, blocks);
            ps.setInt(7, bombs);
            ps.setLong(8, now);
            ps.setInt(9, userId);
            ps.executeUpdate();
        }
    }

    public UserStats getUserStats(int userId) {
        synchronized (dbLock) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT u.username, s.total_score, s.best_match_score, s.wins, s.losses, s.draws, " +
                                 "s.blocks_destroyed, s.bombs_placed " +
                                 "FROM users u JOIN player_stats s ON s.user_id = u.id WHERE u.id = ?")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new UserStats(
                                userId,
                                rs.getString("username"),
                                rs.getInt("total_score"),
                                rs.getInt("best_match_score"),
                                rs.getInt("wins"),
                                rs.getInt("losses"),
                                rs.getInt("draws"),
                                rs.getInt("blocks_destroyed"),
                                rs.getInt("bombs_placed")
                        );
                    }
                }
            } catch (SQLException e) {
                System.err.println("[DB] Failed to load user stats: " + e.getMessage());
            }
            return null;
        }
    }

    public List<ScoreEntry> getTopScores(int limit) {
        int safeLimit = Math.max(1, Math.min(100, limit));
        synchronized (dbLock) {
            List<ScoreEntry> list = new ArrayList<>();
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT u.username, s.total_score, s.best_match_score, s.wins, s.losses, s.draws, s.blocks_destroyed " +
                                 "FROM users u JOIN player_stats s ON s.user_id = u.id " +
                                 "ORDER BY s.total_score DESC, s.wins DESC, u.username ASC LIMIT ?")) {
                ps.setInt(1, safeLimit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new ScoreEntry(
                                rs.getString("username"),
                                rs.getInt("total_score"),
                                rs.getInt("best_match_score"),
                                rs.getInt("wins"),
                                rs.getInt("losses"),
                                rs.getInt("draws"),
                                rs.getInt("blocks_destroyed")
                        ));
                    }
                }
            } catch (SQLException e) {
                System.err.println("[DB] Failed to fetch top scores: " + e.getMessage());
            }
            return list;
        }
    }

    /**
     * Inserts achievement if not already unlocked. Returns unlocked timestamp if newly unlocked, or 0 if already existed.
     */
    public long unlockAchievement(int userId, String code) {
        synchronized (dbLock) {
            long now = System.currentTimeMillis();
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "INSERT OR IGNORE INTO user_achievements(user_id, achievement_code, unlocked_at) VALUES (?, ?, ?)")) {
                ps.setInt(1, userId);
                ps.setString(2, code);
                ps.setLong(3, now);
                int inserted = ps.executeUpdate();
                return inserted > 0 ? now : 0L;
            } catch (SQLException e) {
                System.err.println("[DB] Failed to unlock achievement: " + e.getMessage());
                return 0L;
            }
        }
    }

    public Map<String, Long> getUnlockedAchievements(int userId) {
        synchronized (dbLock) {
            Map<String, Long> map = new HashMap<>();
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT achievement_code, unlocked_at FROM user_achievements WHERE user_id = ?")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getString("achievement_code"), rs.getLong("unlocked_at"));
                    }
                }
            } catch (SQLException e) {
                System.err.println("[DB] Failed to load achievements: " + e.getMessage());
            }
            return map;
        }
    }

    @Override
    public void close() {
        // Connections are short-lived and closed via try-with-resources.
    }
}
