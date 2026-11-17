package com.bomberman;

import com.bomberman.server.service.AchievementService;
import com.bomberman.server.storage.CryptoUtil;
import com.bomberman.server.storage.DatabaseManager;
import com.bomberman.shared.model.AchievementInfo;
import com.bomberman.shared.model.AuthResult;
import com.bomberman.shared.model.GameMode;
import com.bomberman.shared.model.ScoreEntry;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import static com.bomberman.TestRunner.*;

public final class StorageCryptoTest {

    public static void runAll() throws Exception {
        testPasswordHashingAndAesGcm();
        testSqliteEncryptedFieldsTopScoresAndAchievements();
    }

    private static void testPasswordHashingAndAesGcm() {
        byte[] salt1 = CryptoUtil.generateSalt();
        byte[] salt2 = CryptoUtil.generateSalt();
        assertTrue(!Arrays.equals(salt1, salt2), "Salts must be random");

        byte[] hash1 = CryptoUtil.hashPassword("Secret123!", salt1);
        assertTrue(CryptoUtil.verifyPassword("Secret123!", salt1, hash1), "Valid password verifies");
        assertTrue(!CryptoUtil.verifyPassword("WrongPass!", salt1, hash1), "Wrong password rejected");
    }

    private static void testSqliteEncryptedFieldsTopScoresAndAchievements() throws Exception {
        Path tmpDir = Files.createTempDirectory("bomberman-test-db");
        Path dbPath = tmpDir.resolve("test.db");
        Path keyPath = tmpDir.resolve("test.key");

        try (DatabaseManager db = new DatabaseManager(dbPath, keyPath)) {
            AuthResult reg = db.registerUser("Alice", "pass1234", "alice.secret@example.com");
            assertTrue(reg.success(), "Register Alice");
            assertTrue(reg.userId() > 0, "Alice userId assigned");

            // Duplicate username rejected
            AuthResult dup = db.registerUser("alice", "otherpass", "x@y.z");
            assertTrue(!dup.success(), "Duplicate username (case-insensitive) must fail");

            // Verify raw SQLite table does NOT contain plaintext email or password!
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
                 Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT password_hash, encrypted_email FROM users WHERE username = 'Alice'")) {
                assertTrue(rs.next(), "User row exists");
                String rawHashStr = new String(rs.getBytes("password_hash"), StandardCharsets.UTF_8);
                String rawEmailStr = new String(rs.getBytes("encrypted_email"), StandardCharsets.UTF_8);
                assertTrue(!rawHashStr.contains("pass1234"), "Password must not be stored in plaintext");
                assertTrue(!rawEmailStr.contains("alice.secret@example.com"), "Email must be AES-256-GCM encrypted in DB");
            }

            // Login decrypts email properly
            AuthResult loginOk = db.authenticateUser("Alice", "pass1234");
            assertTrue(loginOk.success(), "Login succeeds");
            assertEquals("alice.secret@example.com", loginOk.email(), "Decrypted email matches");

            AuthResult loginBad = db.authenticateUser("Alice", "badpass");
            assertTrue(!loginBad.success(), "Bad password rejected");

            // Register Bob & record matches -> verify Top-Scores ordering
            AuthResult bob = db.registerUser("Bob", "pass1234", "bob@example.com");
            db.recordMatch("Arena 1", GameMode.PVP, reg.userId(), bob.userId(), bob.userId(),
                    150, 420, 5, 12, 4, 8, false);

            List<ScoreEntry> top = db.getTopScores(10);
            assertEquals(2, top.size(), "Top scores count");
            assertEquals("Bob", top.get(0).username(), "Bob ranked #1");
            assertEquals(420, top.get(0).totalScore(), "Bob total score");
            assertEquals(1, top.get(0).wins(), "Bob wins");

            // Achievements persistence & idempotency
            AchievementService achSvc = new AchievementService(db);
            List<AchievementInfo> unlocked = achSvc.evaluateAfterMatch(bob.userId(), true, 0, 2, GameMode.PVP);
            assertTrue(unlocked.stream().anyMatch(a -> a.code().equals("FIRST_BLOOD")), "FIRST_BLOOD unlocked");
            assertTrue(unlocked.stream().anyMatch(a -> a.code().equals("FLAWLESS")), "FLAWLESS unlocked");

            // Re-evaluating does not double-emit already unlocked achievements
            List<AchievementInfo> second = achSvc.evaluateAfterMatch(bob.userId(), true, 0, 2, GameMode.PVP);
            assertEquals(0, second.size(), "Already unlocked achievements not emitted twice");
        } finally {
            Files.deleteIfExists(dbPath);
            Files.deleteIfExists(Path.of(dbPath + "-wal"));
            Files.deleteIfExists(Path.of(dbPath + "-shm"));
            Files.deleteIfExists(keyPath);
            Files.deleteIfExists(tmpDir);
        }
    }
}
