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
 * Main retro pixel-art Swing window switching between Login, Lobby, and Game Room screens,
 * with a non-blocking bottom pixel toast bar for achievements and server alerts.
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

    private final PixelPanel toastPanel = new PixelPanel(new Color(0x2A1F12),
            Theme.ACCENT_GOLD, Theme.BEVEL_OUTER, false);
    private final JLabel toastLabel = Theme.createLabel("", Theme.FONT_BOLD, Theme.ACCENT_GOLD_HI);
    private final Timer toastClearTimer;

    private volatile AuthResult currentUser;
    private volatile Runnable pendingAuthAction;
    private volatile boolean inRoom = false;

    public MainFrame() {
        super("BOMBERMAN NETWORK — PIXEL EDITION (TCP + UDP)");
        this.networkClient = new GameNetworkClient(this);

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1080, 740);
        setMinimumSize(new Dimension(920, 640));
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
            public void onCreateRoom(String name, int roundsToWin, int softPercent) {
                gamePanel.resetForNewRoom();
                networkClient.createRoom(name, roundsToWin, softPercent);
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
                showToast("Режим транспорта переключён: " + mode,
                        Theme.ACCENT_BLUE_LO, Theme.ACCENT_BLUE_HI, Color.WHITE);
            }
        }, networkClient.getStats());

        cards.add(loginPanel, CARD_LOGIN);
        cards.add(lobbyPanel, CARD_LOBBY);
        cards.add(gamePanel, CARD_GAME);

        // Pixel Achievement / Alert Toast Bar (cleanly docked at SOUTH, never covers arena)
        toastPanel.setLayout(new FlowLayout(FlowLayout.CENTER, 10, 6));
        toastPanel.setBorder(BorderFactory.createEmptyBorder(2, 12, 2, 12));
        JPanel starIcon = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(Theme.ACCENT_GOLD);
                g2.fillRect(1, 5, 10, 4);
                g2.fillRect(4, 2, 4, 10);
                g2.dispose();
            }
        };
        starIcon.setOpaque(false);
        starIcon.setPreferredSize(new Dimension(12, 14));
        toastPanel.add(starIcon);
        toastPanel.add(toastLabel);
        toastPanel.setVisible(false);

        toastClearTimer = new Timer(4500, e -> toastPanel.setVisible(false));
        toastClearTimer.setRepeats(false);

        JPanel toastWrap = new JPanel(new BorderLayout());
        toastWrap.setBackground(Theme.BG_DARK);
        toastWrap.setBorder(BorderFactory.createEmptyBorder(0, 10, 8, 10));
        toastWrap.add(toastPanel, BorderLayout.CENTER);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG_DARK);
        root.add(cards, BorderLayout.CENTER);
        root.add(toastWrap, BorderLayout.SOUTH);
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                toastClearTimer.stop();
                gamePanel.disposeResources();
                SoundEffects.shutdown();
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
                        loginPanel.setStatus("Не удалось подключиться: " + ex.getMessage(), Theme.ACCENT_RED_HI));
            }
        }, "client-connect-worker").start();
    }

    private void showToast(String text, Color bg, Color hi, Color textColor) {
        toastPanel.setPixelColors(bg, hi, Theme.BEVEL_OUTER);
        toastLabel.setForeground(textColor);
        toastLabel.setText(text);
        toastPanel.setVisible(true);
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
                    ? "ТРАНСПОРТ: TCP + UDP (ПОРТ " + serverUdpPort + ")"
                    : "ТРАНСПОРТ: ТОЛЬКО TCP";
            lobbyPanel.setTransportText(desc);
        });
    }

    @Override
    public void onUdpBound(boolean accepted) {
        SwingUtilities.invokeLater(() -> {
            if (accepted) {
                lobbyPanel.setTransportText("ТРАНСПОРТ: TCP + UDP (АКТИВЕН)");
                showToast("UDP-канал привязан к сессии (гибридный режим TCP+UDP активен)",
                        Theme.ACCENT_GREEN_LO, Theme.ACCENT_GREEN_HI, Color.WHITE);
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
        SwingUtilities.invokeLater(() -> showToast("ОШИБКА [" + code + "]: " + message,
                Theme.ACCENT_RED_LO, Theme.ACCENT_RED_HI, Color.WHITE));
    }

    @Override
    public void onAuthResult(AuthResult result) {
        SwingUtilities.invokeLater(() -> {
            if (!result.success()) {
                loginPanel.setStatus(result.message(), Theme.ACCENT_RED_HI);
                return;
            }
            currentUser = result;
            String desc = networkClient.getTransportMode() == TransportMode.HYBRID_UDP
                    ? (networkClient.getStats().udpBound ? "ТРАНСПОРТ: TCP + UDP (АКТИВЕН)" : "ТРАНСПОРТ: TCP + UDP")
                    : "ТРАНСПОРТ: ТОЛЬКО TCP";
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
            showToast("МАТЧ ЗАВЕРШЁН: " + summary.reason(),
                    Theme.ACCENT_ORANGE_LO, Theme.ACCENT_ORANGE_HI, Theme.ACCENT_GOLD);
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
        String me = currentUser != null ? currentUser.username() : "";
        SwingUtilities.invokeLater(() -> new TopScoresDialog(this, scores, me).setVisible(true));
    }

    @Override
    public void onAchievements(List<AchievementInfo> achievements) {
        SwingUtilities.invokeLater(() -> new AchievementsDialog(this, achievements).setVisible(true));
    }

    @Override
    public void onAchievementUnlocked(AchievementInfo achievement) {
        SoundEffects.playAchievement();
        SwingUtilities.invokeLater(() -> showToast(
                "ДОСТИЖЕНИЕ ОТКРЫТО: «" + achievement.title().toUpperCase() + "» — " + achievement.description(),
                new Color(0x2A1F12), Theme.ACCENT_GOLD, Theme.ACCENT_GOLD_HI
        ));
    }
}
