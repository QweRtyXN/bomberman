package com.bomberman;
 
import com.bomberman.server.service.AchievementService;
import com.bomberman.server.service.AuthService;
import com.bomberman.server.storage.DatabaseManager;
import java.nio.file.*;
import static com.bomberman.TestRunner.*;
 
public final class ServiceUnitTest {
    private ServiceUnitTest() {}
 
    public static void runAll() throws Exception {
        Path tmp = Files.createTempDirectory("bmb-svc-");
        Path dbPath = tmp.resolve("svc.db");
        Path keyPath = tmp.resolve("svc.key");
        try (DatabaseManager db = new DatabaseManager(dbPath, keyPath)) {
            AuthService auth = new AuthService(db);
            assertTrue(!auth.register("ab", "1234", "a@b.ru").success(), "Short username rejected");
            assertTrue(!auth.register("alice", "12", "a@b.ru").success(), "Short password rejected");
            assertTrue(!auth.register("alice", "1234", "x".repeat(121)).success(), "Long email rejected");
            var reg = auth.register("alice", "secret", "alice@test.ru");
            assertTrue(reg.success(), "Valid registration");
            assertTrue(!auth.register("alice", "secret", "alice@test.ru").success(), "Duplicate rejected");
            assertTrue(!auth.login("alice", "wrong").success(), "Wrong password rejected");
 
            AchievementService ach = new AchievementService(db);
            assertEquals(8, ach.getAllForUser(reg.userId()).size(), "Exactly 8 achievements");
            assertTrue(ach.tryUnlock(reg.userId(), "SPECTATOR_FAN").isPresent(), "Unlock SPECTATOR_FAN");
            assertTrue(ach.tryUnlock(reg.userId(), "SPECTATOR_FAN").isEmpty(), "Idempotent unlock");
        } finally {
            Files.deleteIfExists(dbPath);
            Files.deleteIfExists(Path.of(dbPath + "-wal"));
            Files.deleteIfExists(Path.of(dbPath + "-shm"));
            Files.deleteIfExists(keyPath);
            Files.deleteIfExists(tmp);
        }
    }
}
