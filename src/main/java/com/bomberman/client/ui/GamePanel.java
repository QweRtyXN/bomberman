package com.bomberman.client.ui;

import com.bomberman.client.network.NetworkStats;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Active game room screen featuring:
 * - 2D primitive ArenaCanvas
 * - Live HUD (scores, rounds, timer, power-ups)
 * - Live Network Monitor with real-time Hybrid (TCP+UDP) / TCP-Only switcher
 * - Room Chat & Spectators list
 * - Cross-platform WASD / Arrow / Space input polling (disabled in Spectator Mode)
 */
public class GamePanel extends JPanel {
    public interface GameActions {
        void onToggleReady(boolean ready);
        void onLeaveRoom();
        void onSendInput(int roomId, int inputMask);
        void onSendRoomChat(String text);
        void onSwitchTransport(TransportMode mode);
    }

    private final GameActions actions;
    private final NetworkStats stats;
    private final ArenaCanvas canvas = new ArenaCanvas();

    private final JLabel p1Hud = Theme.createLabel("P1: —", Theme.FONT_BOLD, Theme.ACCENT_BLUE);
    private final JLabel centerHud = Theme.createLabel("Ожидание", Theme.FONT_SUBTITLE, Theme.ACCENT_GOLD);
    private final JLabel p2Hud = Theme.createLabel("P2: —", Theme.FONT_BOLD, Theme.ACCENT_RED);

    private final JLabel netStatsLabel = Theme.createLabel("TCP: 0/0 | UDP: 0/0 | Ping: 0 ms",
            Theme.FONT_MONO, Theme.TEXT_MUTED);
    private final JComboBox<String> transportSwitcher = new JComboBox<>(new String[]{
            "TCP + UDP (гибрид)", "Только TCP"
    });
    private boolean suppressTransportEvent = false;

    private final JLabel roomInfoLabel = Theme.createLabel("Комната: —", Theme.FONT_BOLD, Theme.TEXT_PRIMARY);
    private final JLabel spectatorsLabel = Theme.createLabel("Зрители (0): —", Theme.FONT_BODY, Theme.ACCENT_PURPLE);
    private final JButton readyBtn = Theme.createButton("Готов к игре", Theme.ACCENT_GREEN);

    private final JTextArea roomChatArea = new JTextArea();
    private final JTextField roomChatInput = Theme.createTextField("", 16);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss");

    private final Set<Integer> pressedKeys = ConcurrentHashMap.newKeySet();
    private final Timer inputAndHudTimer;
    private final KeyEventDispatcher keyEventDispatcher;

    private volatile RoomStateData currentRoom;
    private volatile boolean localReady = false;
    private volatile String p1Name = "Игрок 1";
    private volatile String p2Name = "Игрок 2";

    public GamePanel(GameActions actions, NetworkStats stats) {
        this.actions = actions;
        this.stats = stats;
        setLayout(new BorderLayout(8, 8));
        setBackground(Theme.BG_DARK);
        setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        // Top HUD + Network Monitor strip
        JPanel northContainer = new JPanel();
        northContainer.setLayout(new BoxLayout(northContainer, BoxLayout.Y_AXIS));
        northContainer.setBackground(Theme.BG_DARK);

        JPanel hudBar = new JPanel(new BorderLayout(12, 0));
        hudBar.setBackground(Theme.BG_PANEL);
        hudBar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        hudBar.add(p1Hud, BorderLayout.WEST);
        centerHud.setHorizontalAlignment(SwingConstants.CENTER);
        hudBar.add(centerHud, BorderLayout.CENTER);
        p2Hud.setHorizontalAlignment(SwingConstants.RIGHT);
        hudBar.add(p2Hud, BorderLayout.EAST);

        JPanel netBar = new JPanel(new BorderLayout(10, 0));
        netBar.setBackground(Theme.BG_CARD);
        netBar.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        netBar.add(netStatsLabel, BorderLayout.WEST);

        JPanel switchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        switchBox.setOpaque(false);
        switchBox.add(Theme.createLabel("Протокол игры:", Theme.FONT_BODY, Theme.TEXT_MUTED));
        transportSwitcher.addActionListener(e -> {
            if (suppressTransportEvent) return;
            TransportMode mode = transportSwitcher.getSelectedIndex() == 1
                    ? TransportMode.TCP_ONLY : TransportMode.HYBRID_UDP;
            actions.onSwitchTransport(mode);
            canvas.requestFocusInWindow();
        });
        switchBox.add(transportSwitcher);
        netBar.add(switchBox, BorderLayout.EAST);

        northContainer.add(hudBar);
        northContainer.add(Box.createVerticalStrut(4));
        northContainer.add(netBar);
        add(northContainer, BorderLayout.NORTH);

        // Center: Arena Canvas
        add(canvas, BorderLayout.CENTER);

        // Right Sidebar: Room info, Controls, Spectators, Room Chat
        JPanel sidebar = new JPanel(new BorderLayout(8, 8));
        sidebar.setPreferredSize(new Dimension(295, 500));
        sidebar.setBackground(Theme.BG_DARK);

        JPanel infoCard = new JPanel();
        infoCard.setLayout(new BoxLayout(infoCard, BoxLayout.Y_AXIS));
        infoCard.setBackground(Theme.BG_PANEL);
        infoCard.setBorder(Theme.cardBorder("Комната и управление"));
        infoCard.add(roomInfoLabel);
        infoCard.add(Box.createVerticalStrut(4));
        infoCard.add(spectatorsLabel);
        infoCard.add(Box.createVerticalStrut(8));
        infoCard.add(Theme.createLabel("Управление: WASD / Стрелки, Пробел — бомба",
                Theme.FONT_BODY, Theme.TEXT_MUTED));
        infoCard.add(Box.createVerticalStrut(10));

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        btnRow.setOpaque(false);
        readyBtn.addActionListener(e -> {
            localReady = !localReady;
            actions.onToggleReady(localReady);
            canvas.requestFocusInWindow();
        });
        JButton leaveBtn = Theme.createButton("В лобби", Theme.ACCENT_RED);
        leaveBtn.addActionListener(e -> actions.onLeaveRoom());
        btnRow.add(readyBtn);
        btnRow.add(leaveBtn);
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        infoCard.add(btnRow);
        sidebar.add(infoCard, BorderLayout.NORTH);

        JPanel chatCard = new JPanel(new BorderLayout(6, 6));
        chatCard.setBackground(Theme.BG_PANEL);
        chatCard.setBorder(Theme.cardBorder("Чат комнаты"));
        roomChatArea.setEditable(false);
        roomChatArea.setLineWrap(true);
        roomChatArea.setWrapStyleWord(true);
        roomChatArea.setBackground(Theme.BG_DARK);
        roomChatArea.setForeground(Theme.TEXT_PRIMARY);
        roomChatArea.setFont(Theme.FONT_BODY);
        chatCard.add(new JScrollPane(roomChatArea), BorderLayout.CENTER);

        JPanel chatInputRow = new JPanel(new BorderLayout(6, 0));
        chatInputRow.setOpaque(false);
        JButton sendChatBtn = Theme.createButton("Отпр.", Theme.ACCENT_BLUE);
        Runnable sendChat = () -> {
            String txt = roomChatInput.getText().trim();
            if (!txt.isEmpty()) {
                actions.onSendRoomChat(txt);
                roomChatInput.setText("");
            }
            canvas.requestFocusInWindow();
        };
        sendChatBtn.addActionListener(e -> sendChat.run());
        roomChatInput.addActionListener(e -> sendChat.run());
        chatInputRow.add(roomChatInput, BorderLayout.CENTER);
        chatInputRow.add(sendChatBtn, BorderLayout.EAST);
        chatCard.add(chatInputRow, BorderLayout.SOUTH);

        sidebar.add(chatCard, BorderLayout.CENTER);
        add(sidebar, BorderLayout.EAST);

        // Global keyboard dispatcher for crisp Windows & macOS key handling
        this.keyEventDispatcher = this::handleKeyEvent;
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this.keyEventDispatcher);

        // 30 Hz input sender & HUD network stats refresher
        inputAndHudTimer = new Timer(Constants.TICK_INTERVAL_MS, e -> onTickTimer());
        inputAndHudTimer.start();
    }

    public void disposeResources() {
        inputAndHudTimer.stop();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this.keyEventDispatcher);
    }

    private boolean handleKeyEvent(KeyEvent e) {
        if (!isShowing()) {
            pressedKeys.clear();
            return false;
        }
        // Do not hijack typing when the chat box is focused
        if (roomChatInput.isFocusOwner()) {
            pressedKeys.clear();
            return false;
        }
        if (e.getID() == KeyEvent.KEY_PRESSED) {
            pressedKeys.add(e.getKeyCode());
        } else if (e.getID() == KeyEvent.KEY_RELEASED) {
            pressedKeys.remove(e.getKeyCode());
        }
        return false;
    }

    private void onTickTimer() {
        updateNetStatsLabel();
        RoomStateData r = currentRoom;
        if (r == null || r.status() != RoomStatus.PLAYING || r.yourRole() != RoomRole.PLAYER) {
            return;
        }
        int mask = 0;
        if (pressedKeys.contains(KeyEvent.VK_W) || pressedKeys.contains(KeyEvent.VK_UP)) mask |= InputMask.UP;
        if (pressedKeys.contains(KeyEvent.VK_S) || pressedKeys.contains(KeyEvent.VK_DOWN)) mask |= InputMask.DOWN;
        if (pressedKeys.contains(KeyEvent.VK_A) || pressedKeys.contains(KeyEvent.VK_LEFT)) mask |= InputMask.LEFT;
        if (pressedKeys.contains(KeyEvent.VK_D) || pressedKeys.contains(KeyEvent.VK_RIGHT)) mask |= InputMask.RIGHT;
        if (pressedKeys.contains(KeyEvent.VK_SPACE) || pressedKeys.contains(KeyEvent.VK_E)) mask |= InputMask.BOMB;
        actions.onSendInput(r.roomId(), mask);
    }

    private void updateNetStatsLabel() {
        String modeStr = stats.transportMode == TransportMode.HYBRID_UDP
                ? (stats.udpBound ? "HYBRID TCP+UDP (UDP OK)" : "HYBRID (UDP binding...)")
                : "TCP-ONLY";
        netStatsLabel.setText(String.format(
                "%s  |  Ping: %d ms  |  TCP: %d↑/%d↓  |  UDP: %d↑/%d↓ (drop: %d)",
                modeStr, stats.pingMs.get(),
                stats.tcpSent.get(), stats.tcpReceived.get(),
                stats.udpSent.get(), stats.udpReceived.get(),
                stats.udpDroppedOutOfOrder.get()
        ));
    }

    public void resetForNewRoom() {
        currentRoom = null;
        localReady = false;
        pressedKeys.clear();
        roomChatArea.setText("");
        canvas.setSnapshot(null);
        canvas.setOverlayBanner("Ожидание игроков...");
        syncTransportDropdown();
    }

    public void syncTransportDropdown() {
        suppressTransportEvent = true;
        transportSwitcher.setSelectedIndex(stats.transportMode == TransportMode.TCP_ONLY ? 1 : 0);
        suppressTransportEvent = false;
    }

    public void onRoomState(RoomStateData state) {
        this.currentRoom = state;
        this.p1Name = state.player1Name().isEmpty() ? "Ожидание..." : state.player1Name();
        this.p2Name = state.player2Name().isEmpty() ? "Ожидание..." : state.player2Name();

        boolean isSpec = state.yourRole() == RoomRole.SPECTATOR;
        canvas.setViewerInfo(isSpec, state.yourSlot());

        String modeText = state.mode() == GameMode.PVE ? "PvE vs Bot" : "1v1 PvP";
        roomInfoLabel.setText(String.format("Комната #%d «%s» (%s)", state.roomId(), state.roomName(), modeText));
        spectatorsLabel.setText("Зрители (" + state.spectators().size() + "): "
                + (state.spectators().isEmpty() ? "нет" : String.join(", ", state.spectators())));

        if (isSpec) {
            readyBtn.setVisible(false);
        } else {
            readyBtn.setVisible(state.status() != RoomStatus.PLAYING);
            localReady = (state.yourSlot() == 0 && state.player1Ready())
                    || (state.yourSlot() == 1 && state.player2Ready());
            readyBtn.setText(localReady ? "Отменить готовность" : "Готов к игре!");
            readyBtn.setBackground(localReady ? Theme.ACCENT_ORANGE : Theme.ACCENT_GREEN);
        }

        if (state.status() == RoomStatus.WAITING) {
            String p1Stat = state.player1Name().isEmpty() ? "—" : (p1Name + (state.player1Ready() ? " ✓" : " …"));
            String p2Stat = state.player2Name().isEmpty() ? "—" : (p2Name + (state.player2Ready() ? " ✓" : " …"));
            p1Hud.setText("P1: " + p1Stat);
            p2Hud.setText("P2: " + p2Stat);
            centerHud.setText("Ожидание готовности (до " + state.roundsToWin() + ")");
            canvas.setOverlayBanner(isSpec
                    ? "Режим наблюдателя — ожидание старта матча..."
                    : "Нажмите «Готов к игре!» для начала матча");
        }
        syncTransportDropdown();
    }

    public void onMatchStart(int roundNumber, int roundsToWin, String p1, String p2) {
        this.p1Name = p1;
        this.p2Name = p2;
        pressedKeys.clear();
        canvas.setOverlayBanner("");
        centerHud.setText("Раунд " + roundNumber + " (до " + roundsToWin + ")");
        canvas.requestFocusInWindow();
    }

    public void onWorldSnapshot(WorldSnapshot snap) {
        canvas.setSnapshot(snap);
        int secs = Math.max(0, snap.roundTimeLeftMs() / 1000);
        centerHud.setText(String.format("Раунд %d (до %d)  •  %02d:%02d",
                snap.roundNumber(), snap.roundsToWin(), secs / 60, secs % 60));

        if (snap.players().size() >= 2) {
            PlayerState p1 = snap.players().get(0);
            PlayerState p2 = snap.players().get(1);
            p1Hud.setText(String.format("%s [%d] • %d pts (B:%d R:%d S:%d)",
                    p1Name, p1.roundsWon(), p1.score(), p1.maxBombs(), p1.blastRadius(), p1.speedLevel()));
            p2Hud.setText(String.format("%s [%d] • %d pts (B:%d R:%d S:%d)",
                    p2Name, p2.roundsWon(), p2.score(), p2.maxBombs(), p2.blastRadius(), p2.speedLevel()));
        }
    }

    public void onRoundEnd(MatchSummary s) {
        String banner = s.winnerSlot() < 0
                ? "Раунд " + s.roundNumber() + ": Ничья!"
                : "Раунд " + s.roundNumber() + " выиграл " + s.winnerName() + " (" + s.p1RoundsWon() + ":" + s.p2RoundsWon() + ")";
        canvas.setOverlayBanner(banner);
    }

    public void onMatchEnd(MatchSummary s) {
        pressedKeys.clear();
        String banner = s.winnerSlot() < 0
                ? "Матч завершён вничью!"
                : "Победитель матча: " + s.winnerName() + " (" + s.p1RoundsWon() + ":" + s.p2RoundsWon() + ")";
        canvas.setOverlayBanner(banner);
    }

    public void appendRoomChat(ChatMessage msg) {
        String ts = timeFmt.format(new Date(msg.timestampMs()));
        String roleTag = switch (msg.senderRole()) {
            case SPECTATOR -> "[Зритель] ";
            case SYSTEM -> "[Сервер] ";
            default -> "";
        };
        roomChatArea.append(String.format("[%s] %s%s: %s%n", ts, roleTag, msg.senderName(), msg.text()));
        roomChatArea.setCaretPosition(roomChatArea.getDocument().getLength());
    }
}
