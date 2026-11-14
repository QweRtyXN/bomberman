package com.bomberman.client.ui;

import com.bomberman.client.network.GameNetworkClient;
import com.bomberman.client.network.NetworkListener;
import com.bomberman.shared.model.*;
import com.bomberman.shared.protocol.ProtocolCodec;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/**
 * Main Swing application window switching between Login, Lobby, and Game Room views.
 * Bridges GameNetworkClient background socket threads safely onto the Swing EDT.
 */
public class MainFrame extends JFrame implements NetworkListener {
    private static final String CARD_LOGIN = "LOGIN";
    private static final String CARD_LOBBY = "LOBBY";
    private static final String CARD_GAME = "GAME";

    private final GameNetworkClient networkClient;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);

    private final LoginPanel loginPanel;
    private final LobbyPanel lobbyPanel;
    private final GamePanel gamePanel;

    private final JLabel toastBanner = Theme.createLabel("", Theme.FONT_BOLD, Color.WHITE);
    private final Timer toastClearTimer;

    private volatile AuthResult currentUser;
    private volatile Runnable pendingAuthAction;
    private volatile boolean inRoom = false;

    public MainFrame() {
        super("Bomberman Network (1v1 / PvE) — TCP & UDP Raw Sockets");
        this.networkClient = new GameNetworkClient(this);

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1080, 740);
        setMinimumSize(new Dimension(900, 620));
        setLocationRelativeTo(null);

        this.loginPanel = new LoginPanel(new LoginPanel.LoginActions() {
            @Override
            public void onConnectAndLogin(String host, int tcpPort, TransportMode mode, String user, String pass) {
                connectAndRun(host, tcpPort, mode, () -> networkClient.login(user, pass));
            }

            @Override
            public void onConnectAndRegister(String host, int tcpPort, TransportMode mode,
                                             String user, String pass, String email) {
                connectAndRun(host, tcpPort, mode, () -> networkClient.register(user, pass, email));
            }
        });

        this.lobbyPanel = new LobbyPanel(new LobbyPanel.LobbyActions() {
            @Override
            public void onRefreshRooms() {
                networkClient.requestRoomList();
            }

            @Override
            public void onCreateRoom(String name, GameMode mode, int roundsToWin, int softPercent) {
                gamePanel.resetForNewRoom();
                networkClient.createRoom(name, mode, roundsToWin, softPercent);
            }

            @Override
            public void onJoinRoom(int roomId, RoomRole role) {
                gamePanel.resetForNewRoom();
                networkClient.joinRoom(roomId, role);
            }

            @Override
            public void onSendGlobalChat(String text) {
                networkClient.sendChat(ChatChannel.GLOBAL, text);
            }

            @Override
            public void onRequestTopScores() {
                networkClient.requestTopScores(25);
            }

            @Override
            public void onRequestAchievements() {
                networkClient.requestAchievements();
            }

            @Override
            public void onLogout() {
                inRoom = false;
                currentUser = null;
                networkClient.logout();
                networkClient.disconnect("Выход пользователя");
                cardLayout.show(cards, CARD_LOGIN);
                loginPanel.setStatus("Вы вышли из аккаунта.", Theme.TEXT_MUTED);
            }
        });

        this.gamePanel = new GamePanel(new GamePanel.GameActions() {
            @Override
            public void onToggleReady(boolean ready) {
                networkClient.setReady(ready);
            }

            @Override
            public void onLeaveRoom() {
                inRoom = false;
                networkClient.leaveRoom();
                cardLayout.show(cards, CARD_LOBBY);
                networkClient.requestRoomList();
            }

            @Override
            public void onSendInput(int roomId, int inputMask) {
                networkClient.sendPlayerInput(roomId, inputMask);
            }

            @Override
            public void onSendRoomChat(String text) {
                networkClient.sendChat(ChatChannel.ROOM, text);
            }

            @Override
            public void onSwitchTransport(TransportMode mode) {
                networkClient.setTransportMode(mode);
                showToast("Режим транспорта переключён: " + mode, Theme.ACCENT_BLUE);
            }
        }, networkClient.getStats());

        cards.add(loginPanel, CARD_LOGIN);
        cards.add(lobbyPanel, CARD_LOBBY);
        cards.add(gamePanel, CARD_GAME);

        toastBanner.setOpaque(true);
        toastBanner.setBackground(Theme.ACCENT_PURPLE);
        toastBanner.setHorizontalAlignment(SwingConstants.CENTER);
        toastBanner.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        toastBanner.setVisible(false);

        toastClearTimer = new Timer(4500, e -> toastBanner.setVisible(false));
        toastClearTimer.setRepeats(false);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG_DARK);
        root.add(cards, BorderLayout.CENTER);
        root.add(toastBanner, BorderLayout.SOUTH);
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                toastClearTimer.stop();
                gamePanel.disposeResources();
                networkClient.disconnect("Закрытие окна");
            }
        });
    }

    private void connectAndRun(String host, int tcpPort, TransportMode mode, Runnable afterHello) {
        pendingAuthAction = afterHello;
        new Thread(() -> {
            try {
                networkClient.connect(host, tcpPort, mode);
            } catch (Exception ex) {
                pendingAuthAction = null;
                SwingUtilities.invokeLater(() ->
                        loginPanel.setStatus("Не удалось подключиться: " + ex.getMessage(), Theme.ACCENT_RED));
            }
        }, "client-connect-worker").start();
    }

    private void showToast(String text, Color bg) {
        toastBanner.setText(text);
        toastBanner.setBackground(bg);
        toastBanner.setVisible(true);
        toastClearTimer.restart();
    }

    // --- NetworkListener callbacks (dispatched safely to EDT) ---

    @Override
    public void onConnected(int sessionId, int serverUdpPort) {
        Runnable action = pendingAuthAction;
        pendingAuthAction = null;
        if (action != null) {
            action.run();
        }
        SwingUtilities.invokeLater(() -> {
            String desc = networkClient.getTransportMode() == TransportMode.HYBRID_UDP
                    ? "TCP + UDP (порт " + serverUdpPort + ")"
                    : "Только TCP";
            lobbyPanel.setTransportText("Транспорт: " + desc);
        });
    }

    @Override
    public void onUdpBound(boolean accepted) {
        SwingUtilities.invokeLater(() -> {
            if (accepted) {
                lobbyPanel.setTransportText("Транспорт: TCP + UDP (UDP активен)");
                showToast("UDP-канал привязан к сессии (гибридный режим TCP+UDP активен)", Theme.ACCENT_GREEN.darker());
            }
        });
    }

    @Override
    public void onDisconnected(String reason) {
        SwingUtilities.invokeLater(() -> {
            inRoom = false;
            currentUser = null;
            cardLayout.show(cards, CARD_LOGIN);
            loginPanel.setStatus("Отключено: " + reason, Theme.ACCENT_ORANGE);
        });
    }

    @Override
    public void onError(int code, String message) {
        SwingUtilities.invokeLater(() -> showToast("Ошибка [" + code + "]: " + message, Theme.ACCENT_RED));
    }

    @Override
    public void onAuthResult(AuthResult result) {
        SwingUtilities.invokeLater(() -> {
            if (!result.success()) {
                loginPanel.setStatus(result.message(), Theme.ACCENT_RED);
                return;
            }
            currentUser = result;
            String desc = networkClient.getTransportMode() == TransportMode.HYBRID_UDP
                    ? (networkClient.getStats().udpBound ? "Транспорт: TCP + UDP (активен)" : "Транспорт: TCP + UDP")
                    : "Транспорт: Только TCP";
            lobbyPanel.setUserInfo(result, desc);
            cardLayout.show(cards, CARD_LOBBY);
            networkClient.requestRoomList();
        });
    }

    @Override
    public void onRoomList(List<RoomInfo> rooms) {
        SwingUtilities.invokeLater(() -> lobbyPanel.updateRoomList(rooms));
    }

    @Override
    public void onRoomState(RoomStateData state) {
        SwingUtilities.invokeLater(() -> {
            if (!inRoom) {
                inRoom = true;
                cardLayout.show(cards, CARD_GAME);
            }
            gamePanel.onRoomState(state);
        });
    }

    @Override
    public void onMatchStart(ProtocolCodec.MatchStartMsg msg) {
        SwingUtilities.invokeLater(() ->
                gamePanel.onMatchStart(msg.currentRound(), msg.roundsToWin(), msg.player1Name(), msg.player2Name()));
    }

    @Override
    public void onWorldSnapshot(WorldSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> gamePanel.onWorldSnapshot(snapshot));
    }

    @Override
    public void onRoundEnd(MatchSummary summary) {
        SwingUtilities.invokeLater(() -> gamePanel.onRoundEnd(summary));
    }

    @Override
    public void onMatchEnd(MatchSummary summary) {
        SwingUtilities.invokeLater(() -> {
            gamePanel.onMatchEnd(summary);
            showToast("Матч завершён: " + summary.reason(), Theme.ACCENT_ORANGE.darker());
        });
    }

    @Override
    public void onChatMessage(ChatMessage message) {
        SwingUtilities.invokeLater(() -> {
            if (message.channel() == ChatChannel.ROOM) {
                gamePanel.appendRoomChat(message);
            } else {
                lobbyPanel.appendChat(message);
            }
        });
    }

    @Override
    public void onTopScores(List<ScoreEntry> scores) {
        SwingUtilities.invokeLater(() -> new TopScoresDialog(this, scores).setVisible(true));
    }

    @Override
    public void onAchievements(List<AchievementInfo> achievements) {
        SwingUtilities.invokeLater(() -> new AchievementsDialog(this, achievements).setVisible(true));
    }

    @Override
    public void onAchievementUnlocked(AchievementInfo achievement) {
        SwingUtilities.invokeLater(() -> showToast(
                "★ ДОСТИЖЕНИЕ ОТКРЫТО: «" + achievement.title() + "» — " + achievement.description(),
                Theme.ACCENT_PURPLE
        ));
    }
}
