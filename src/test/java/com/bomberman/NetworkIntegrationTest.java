package com.bomberman;

import com.bomberman.client.network.GameNetworkClient;
import com.bomberman.client.network.NetworkListener;
import com.bomberman.server.BombermanServer;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static com.bomberman.TestRunner.*;

/**
 * End-to-end live raw-socket integration test exercising:
 * - UDP Broadcast LAN Discovery
 * - Parallel TCP + UDP (Alice Hybrid UDP, Bob TCP-Only in the same 1v1 room)
 * - Spectator Mode (Charlie watching Room #1)
 * - Multiple simultaneous 1v1 matches (Room #1: Alice vs Bob + Room #2: Dave vs Eve)
 * - Global & Room Chat
 * - Achievements & Top-Scores persistence
 */
public final class NetworkIntegrationTest {

    private static final class TestClientBox implements NetworkListener {
        final GameNetworkClient client;
        final CountDownLatch connected = new CountDownLatch(1);
        final CountDownLatch udpBound = new CountDownLatch(1);
        final CountDownLatch authDone = new CountDownLatch(1);
        final CountDownLatch joinedRoom = new CountDownLatch(1);
        final CountDownLatch snapshotReceived = new CountDownLatch(3);
        final CountDownLatch spectatorChatReceived = new CountDownLatch(1);
        final CountDownLatch globalChatReceived = new CountDownLatch(1);
        final CountDownLatch topScoresReceived = new CountDownLatch(1);
        final CountDownLatch matchEnded = new CountDownLatch(1);
        final CountDownLatch achReceived = new CountDownLatch(1);
        final CountDownLatch errorReceived = new CountDownLatch(1);

        final AtomicReference<AuthResult> auth = new AtomicReference<>();
        final AtomicReference<Integer> lastErrorCode = new AtomicReference<>(0);
        final AtomicReference<RoomStateData> roomState = new AtomicReference<>();
        final AtomicReference<WorldSnapshot> lastSnapshot = new AtomicReference<>();
        final List<ChatMessage> chats = new CopyOnWriteArrayList<>();
        final List<AchievementInfo> unlockedAchs = new CopyOnWriteArrayList<>();
        final AtomicReference<List<ScoreEntry>> topScores = new AtomicReference<>();

        TestClientBox() {
            this.client = new GameNetworkClient(this);
        }

        @Override public void onConnected(int sid, int udpPort) { connected.countDown(); }
        @Override public void onUdpBound(boolean ok) { if (ok) udpBound.countDown(); }
        @Override public void onAuthResult(AuthResult r) { auth.set(r); authDone.countDown(); }
        @Override public void onRoomState(RoomStateData s) { roomState.set(s); joinedRoom.countDown(); }
        @Override public void onWorldSnapshot(WorldSnapshot snap) { lastSnapshot.set(snap); snapshotReceived.countDown(); }
        @Override public void onChatMessage(ChatMessage m) {
            chats.add(m);
            if (m.channel() == ChatChannel.ROOM && m.text().contains("Болею за обоих!")) {
                spectatorChatReceived.countDown();
            }
            if (m.channel() == ChatChannel.GLOBAL && m.text().contains("Всем привет в лобби!")) {
                globalChatReceived.countDown();
            }
        }
        @Override public void onTopScores(List<ScoreEntry> s) { topScores.set(s); topScoresReceived.countDown(); }
        @Override public void onAchievementUnlocked(AchievementInfo a) { unlockedAchs.add(a); achReceived.countDown(); }
        @Override public void onMatchEnd(MatchSummary s) { matchEnded.countDown(); }
        @Override public void onError(int code, String message) { lastErrorCode.set(code); errorReceived.countDown(); }
    }

    public static void runAll() throws Exception {
        Path tmpDir = Files.createTempDirectory("bomberman-int-test");
        Path dbPath = tmpDir.resolve("int.db");
        Path keyPath = tmpDir.resolve("int.key");

        BombermanServer server = new BombermanServer("TestArena", 0, 0, 0, dbPath, keyPath);
        server.start();

        TestClientBox alice = new TestClientBox();
        TestClientBox bob = new TestClientBox();
        TestClientBox spectator = new TestClientBox();
        TestClientBox dave = new TestClientBox();
        TestClientBox eve = new TestClientBox();
        TestClientBox dupAlice = new TestClientBox();

        try {
            int tcpPort = server.getActualTcpPort();
            int discPort = server.getActualDiscoveryPort();

            // 1. Test UDP Broadcast LAN discovery
            List<DiscoveredServer> discovered = GameNetworkClient.discoverLanServers(discPort, 700);
            assertTrue(!discovered.isEmpty(), "UDP Broadcast must discover local server");
            assertEquals("TestArena", discovered.get(0).serverName(), "Discovered server name");
            assertEquals(tcpPort, discovered.get(0).tcpPort(), "Discovered TCP port");

            // 2. Connect 5 clients across Hybrid UDP and TCP-Only modes
            alice.client.connect("127.0.0.1", tcpPort, TransportMode.HYBRID_UDP);
            bob.client.connect("127.0.0.1", tcpPort, TransportMode.TCP_ONLY);
            spectator.client.connect("127.0.0.1", tcpPort, TransportMode.HYBRID_UDP);
            dave.client.connect("127.0.0.1", tcpPort, TransportMode.HYBRID_UDP);
            eve.client.connect("127.0.0.1", tcpPort, TransportMode.HYBRID_UDP);

            assertTrue(alice.connected.await(3, TimeUnit.SECONDS), "Alice TCP connected");
            assertTrue(alice.udpBound.await(3, TimeUnit.SECONDS), "Alice UDP bound");
            assertTrue(bob.connected.await(3, TimeUnit.SECONDS), "Bob TCP connected");
            assertTrue(spectator.connected.await(3, TimeUnit.SECONDS), "Spectator connected");
            assertTrue(spectator.udpBound.await(3, TimeUnit.SECONDS), "Spectator UDP bound");
            assertTrue(dave.connected.await(3, TimeUnit.SECONDS), "Dave connected");
            assertTrue(dave.udpBound.await(3, TimeUnit.SECONDS), "Dave UDP bound");
            assertTrue(eve.connected.await(3, TimeUnit.SECONDS), "Eve connected");
            assertTrue(eve.udpBound.await(3, TimeUnit.SECONDS), "Eve UDP bound");

            // 3. Register all 5 accounts
            alice.client.register("Alice", "pass123", "alice@test.local");
            bob.client.register("Bob", "pass123", "bob@test.local");
            spectator.client.register("Charlie", "pass123", "charlie@test.local");
            dave.client.register("Dave", "pass123", "dave@test.local");
            eve.client.register("Eve", "pass123", "eve@test.local");

            assertTrue(alice.authDone.await(3, TimeUnit.SECONDS) && alice.auth.get().success(), "Alice auth");
            assertTrue(bob.authDone.await(3, TimeUnit.SECONDS) && bob.auth.get().success(), "Bob auth");
            assertTrue(spectator.authDone.await(3, TimeUnit.SECONDS) && spectator.auth.get().success(), "Charlie auth");
            assertTrue(dave.authDone.await(3, TimeUnit.SECONDS) && dave.auth.get().success(), "Dave auth");
            assertTrue(eve.authDone.await(3, TimeUnit.SECONDS) && eve.auth.get().success(), "Eve auth");

            // 3b. Verify duplicate concurrent login for Alice is rejected
            dupAlice.client.connect("127.0.0.1", tcpPort, TransportMode.TCP_ONLY);
            assertTrue(dupAlice.connected.await(3, TimeUnit.SECONDS), "DupAlice connected");
            dupAlice.client.login("Alice", "pass123");
            assertTrue(dupAlice.authDone.await(3, TimeUnit.SECONDS), "DupAlice auth response");
            assertTrue(!dupAlice.auth.get().success(), "Duplicate active login must be rejected");

            // 4. Create Room #1 (Alice vs Bob + Charlie spectator) and Room #2 (Dave vs Eve) simultaneously!
            alice.client.createRoom("Arena 1", 1, 50);
            assertTrue(alice.joinedRoom.await(3, TimeUnit.SECONDS), "Alice created Room #1");
            int room1Id = alice.roomState.get().roomId();

            bob.client.joinRoom(room1Id, RoomRole.PLAYER);
            assertTrue(bob.joinedRoom.await(3, TimeUnit.SECONDS), "Bob joined Room #1");

            // Full 1v1 room rejects 3rd PLAYER with ERR_ROOM
            dave.client.joinRoom(room1Id, RoomRole.PLAYER);
            assertTrue(dave.errorReceived.await(3, TimeUnit.SECONDS), "Joining full room as PLAYER returns ERROR");
            assertEquals(Constants.ERR_ROOM, dave.lastErrorCode.get().intValue(), "Full room error code is ERR_ROOM");

            spectator.client.joinRoom(room1Id, RoomRole.SPECTATOR);
            assertTrue(spectator.joinedRoom.await(3, TimeUnit.SECONDS), "Charlie joined Room #1 as Spectator");
            assertEquals(RoomRole.SPECTATOR, spectator.roomState.get().yourRole(), "Charlie role is SPECTATOR");

            dave.client.createRoom("Arena 2", 1, 50);
            assertTrue(dave.joinedRoom.await(3, TimeUnit.SECONDS), "Dave created Room #2");
            int room2Id = dave.roomState.get().roomId();
            assertTrue(room1Id != room2Id, "Two distinct 1v1 rooms active simultaneously");

            eve.client.joinRoom(room2Id, RoomRole.PLAYER);
            assertTrue(eve.joinedRoom.await(3, TimeUnit.SECONDS), "Eve joined Room #2");

            // 5. Start BOTH 1v1 matches concurrently
            alice.client.setReady(true);
            bob.client.setReady(true);
            dave.client.setReady(true);
            eve.client.setReady(true);

            for (int i = 0; i < 6; i++) {
                alice.client.sendPlayerInput(room1Id, InputMask.RIGHT);
                bob.client.sendPlayerInput(room1Id, InputMask.LEFT);
                spectator.client.sendPlayerInput(room1Id, InputMask.BOMB);
                dave.client.sendPlayerInput(room2Id, InputMask.DOWN);
                eve.client.sendPlayerInput(room2Id, InputMask.UP);
                Thread.sleep(35);
            }

            assertTrue(alice.snapshotReceived.await(3, TimeUnit.SECONDS), "Alice received snapshots");
            assertTrue(bob.snapshotReceived.await(3, TimeUnit.SECONDS), "Bob received snapshots");
            assertTrue(spectator.snapshotReceived.await(3, TimeUnit.SECONDS), "Spectator received live snapshots");
            assertTrue(dave.snapshotReceived.await(3, TimeUnit.SECONDS), "Room #2 Dave received live snapshots");
            assertTrue(eve.snapshotReceived.await(3, TimeUnit.SECONDS), "Room #2 Eve received live snapshots");

            // Verify parallel TCP & UDP transport actually routed differently!
            assertTrue(alice.client.getStats().udpReceived.get() > 0, "Alice received game frames via UDP");
            assertTrue(alice.client.getStats().udpSent.get() > 0, "Alice sent inputs via UDP");
            assertEquals(0L, bob.client.getStats().udpReceived.get(), "Bob in TCP_ONLY used zero UDP");
            assertTrue(bob.client.getStats().tcpReceived.get() > 3, "Bob received game frames via TCP");
            assertTrue(spectator.client.getStats().udpReceived.get() > 0, "Spectator received live UDP stream");
            assertTrue(alice.lastSnapshot.get().players().get(0).x() > 1.5f, "Alice moved right via UDP input");
            assertTrue(bob.lastSnapshot.get().players().get(1).x() < 11.5f, "Bob moved left via TCP input");
            assertEquals(0, alice.lastSnapshot.get().bombs().size(),
                    "Spectator BOMB input must be ignored by authoritative server");

            // 5b. Live mid-match protocol switch: Bob switches from TCP_ONLY to HYBRID_UDP mid-game
            bob.client.setTransportMode(TransportMode.HYBRID_UDP);
            assertTrue(bob.udpBound.await(3, TimeUnit.SECONDS), "Bob bound UDP mid-match");
            Thread.sleep(150);
            assertTrue(bob.client.getStats().udpReceived.get() > 0,
                    "Bob started receiving live game snapshots via UDP after mid-match switch");

            // 6. Test Room Chat from spectator & Global Chat
            spectator.client.sendChat(ChatChannel.ROOM, "Болею за обоих!");
            assertTrue(alice.spectatorChatReceived.await(3, TimeUnit.SECONDS), "Alice received spectator room chat");
            assertTrue(alice.chats.stream().anyMatch(m -> m.text().contains("Болею за обоих!")
                    && m.senderRole() == RoomRole.SPECTATOR), "Spectator role tag preserved in room chat");
            assertTrue(spectator.achReceived.await(3, TimeUnit.SECONDS), "Spectator received live achievement push");
            assertTrue(spectator.unlockedAchs.stream().anyMatch(a -> a.code().equals("SPECTATOR_FAN")),
                    "SPECTATOR_FAN achievement unlocked");

            dave.client.sendChat(ChatChannel.GLOBAL, "Всем привет в лобби!");
            assertTrue(alice.globalChatReceived.await(3, TimeUnit.SECONDS), "Global chat broadcast delivered");

            // 7. End Room #1 via Bob leaving -> Alice wins & Top-Scores updated!
            bob.client.leaveRoom();
            assertTrue(alice.matchEnded.await(3, TimeUnit.SECONDS), "Alice received MATCH_END on forfeit");

            alice.client.requestTopScores(10);
            assertTrue(alice.topScoresReceived.await(3, TimeUnit.SECONDS), "Top-Scores received");
            assertTrue(alice.topScores.get().stream().anyMatch(s -> s.username().equals("Alice") && s.wins() >= 1),
                    "Alice win persisted in SQLite Top-Scores");
        } finally {
            alice.client.disconnect("test end");
            bob.client.disconnect("test end");
            spectator.client.disconnect("test end");
            dave.client.disconnect("test end");
            eve.client.disconnect("test end");
            dupAlice.client.disconnect("test end");
            server.stop();
            Files.deleteIfExists(dbPath);
            Files.deleteIfExists(Path.of(dbPath + "-wal"));
            Files.deleteIfExists(Path.of(dbPath + "-shm"));
            Files.deleteIfExists(keyPath);
            Files.deleteIfExists(tmpDir);
        }
    }
}
