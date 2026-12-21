package com.bomberman.client.ui;

import com.bomberman.client.network.NetworkStats;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.*;

import javax.swing.*;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Retro pixel-art active game room screen featuring:
 * - 16x16 pixel-art ArenaCanvas
 * - Arcade HUD with Bomberman portraits, scores, power-ups, and pixel clock
 * - Live TCP/UDP network telemetry strip with pixel LED and hot protocol switcher
 * - Color-coded Room Chat and Spectators panel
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

    private final JLabel p1TitleHud = Theme.createLabel("P1: —", Theme.pixelFont(10.5f), Theme.ACCENT_GREEN_HI);
    private final JLabel p1SubHud = Theme.createLabel("0 PTS • B:1 R:2 S:0", Theme.FONT_MONO, Theme.TEXT_PRIMARY);
    private final JLabel roundTitleHud = Theme.createLabel("ОЖИДАНИЕ", Theme.FONT_MONO, Theme.TEXT_MUTED);
    private final JLabel timerClockHud = Theme.createLabel("--:--", Theme.pixelFont(14f), Theme.ACCENT_GOLD);
    private final JLabel p2TitleHud = Theme.createLabel("P2: —", Theme.pixelFont(10.5f), Theme.ACCENT_RED_HI);
    private final JLabel p2SubHud = Theme.createLabel("0 PTS • B:1 R:2 S:0", Theme.FONT_MONO, Theme.TEXT_PRIMARY);

    private final JLabel netStatsLabel = Theme.createLabel("TCP: 0/0 | UDP: 0/0 | PING: 0ms",
            Theme.FONT_MONO, Theme.TEXT_PRIMARY);
    private final JComboBox<String> transportSwitcher = new JComboBox<>(new String[]{
            "TCP + UDP (гибрид)", "Только TCP"
    });
    private final PixelButton sfxBtn = Theme.createNeutralButton("SFX: ON");
    private boolean suppressTransportEvent = false;
    private volatile Color netLedColor = Theme.ACCENT_GREEN_HI;
    private int prevBombCount = 0;
    private int prevFlameCount = 0;
    private int prevPowerupSum = 0;

    private final JLabel roomInfoLabel = Theme.createLabel("КОМНАТА #—", Theme.pixelFont(9.5f), Theme.ACCENT_GOLD);
    private final JLabel modeInfoLabel = Theme.createLabel("Режим: —", Theme.FONT_BODY, Theme.TEXT_PRIMARY);
    private final JLabel spectatorsLabel = Theme.createLabel("Зрители (0): нет", Theme.FONT_BODY, Theme.ACCENT_PURPLE_HI);
    private final PixelButton readyBtn = Theme.createGreenButton("ГОТОВ!");

    private final JTextPane roomChatPane = new JTextPane();
    private final JTextField roomChatInput = Theme.createTextField("", 15);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm");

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
        Theme.styleComboBox(transportSwitcher);

        // 1. NORTH: Top Arcade HUD + Network Telemetry Strip
        JPanel northContainer = new JPanel();
        northContainer.setLayout(new BoxLayout(northContainer, BoxLayout.Y_AXIS));
        northContainer.setOpaque(false);

        PixelPanel hudBar = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        hudBar.setLayout(new BorderLayout(12, 0));
        hudBar.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));

        // Left: P1 Radiant Spoon portrait + text
        JPanel p1Box = new JPanel(new BorderLayout(10, 0));
        p1Box.setOpaque(false);
        p1Box.add(new JLabel(PixelSprites.createPlayerIcon(0, 2, 1)), BorderLayout.WEST);
        JPanel p1Text = new JPanel();
        p1Text.setLayout(new BoxLayout(p1Text, BoxLayout.Y_AXIS));
        p1Text.setOpaque(false);
        p1Text.add(Box.createVerticalStrut(4));
        p1Text.add(p1TitleHud);
        p1Text.add(Box.createVerticalStrut(4));
        p1Text.add(p1SubHud);
        p1Box.add(p1Text, BorderLayout.CENTER);
        hudBar.add(p1Box, BorderLayout.WEST);

        // Center: Sunken gold-trimmed pixel round & timer badge
        PixelPanel clockBox = new PixelPanel(Theme.BG_INPUT, Theme.BEVEL_SUNKEN_HI, Theme.ACCENT_GOLD_BTN, false);
        clockBox.setLayout(new BoxLayout(clockBox, BoxLayout.Y_AXIS));
        clockBox.setBorder(BorderFactory.createEmptyBorder(5, 22, 6, 22));
        roundTitleHud.setAlignmentX(Component.CENTER_ALIGNMENT);
        timerClockHud.setAlignmentX(Component.CENTER_ALIGNMENT);
        clockBox.add(roundTitleHud);
        clockBox.add(Box.createVerticalStrut(2));
        clockBox.add(timerClockHud);
        JPanel clockWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 2));
        clockWrap.setOpaque(false);
        clockWrap.add(clockBox);
        hudBar.add(clockWrap, BorderLayout.CENTER);

        // Right: P2 Dire Spoon text + portrait
        JPanel p2Box = new JPanel(new BorderLayout(10, 0));
        p2Box.setOpaque(false);
        JPanel p2Text = new JPanel();
        p2Text.setLayout(new BoxLayout(p2Text, BoxLayout.Y_AXIS));
        p2Text.setOpaque(false);
        p2TitleHud.setAlignmentX(Component.RIGHT_ALIGNMENT);
        p2SubHud.setAlignmentX(Component.RIGHT_ALIGNMENT);
        p2Text.add(Box.createVerticalStrut(4));
        p2Text.add(p2TitleHud);
        p2Text.add(Box.createVerticalStrut(4));
        p2Text.add(p2SubHud);
        p2Box.add(p2Text, BorderLayout.CENTER);
        p2Box.add(new JLabel(PixelSprites.createPlayerIcon(1, 2, 1)), BorderLayout.EAST);
        hudBar.add(p2Box, BorderLayout.EAST);

        // Second bar: Retro Network Telemetry Strip
        PixelPanel netBar = new PixelPanel(Theme.BG_CARD);
        netBar.setLayout(new BorderLayout(10, 0));
        netBar.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));

        JPanel netLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        netLeft.setOpaque(false);
        JPanel netLed = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                PixelSprites.drawPixelLed(g2, 1, 2, netLedColor);
                g2.dispose();
            }
        };
        netLed.setOpaque(false);
        netLed.setPreferredSize(new Dimension(13, 14));
        netLeft.add(netLed);
        netLeft.add(netStatsLabel);
        netBar.add(netLeft, BorderLayout.WEST);

        JPanel switchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        switchBox.setOpaque(false);
        switchBox.add(Theme.createLabel("ПРОТОКОЛ:", Theme.FONT_MONO, Theme.TEXT_MUTED));
        transportSwitcher.addActionListener(e -> {
            if (suppressTransportEvent) return;
            TransportMode mode = transportSwitcher.getSelectedIndex() == 1
                    ? TransportMode.TCP_ONLY : TransportMode.HYBRID_UDP;
            actions.onSwitchTransport(mode);
            canvas.requestFocusInWindow();
        });
        switchBox.add(transportSwitcher);
        sfxBtn.setFont(Theme.FONT_BTN_SM);
        sfxBtn.setToolTipText("Включить/выключить 8-бит звуки");
        sfxBtn.addActionListener(e -> {
            boolean on = SoundEffects.toggleEnabled();
            sfxBtn.setText(on ? "SFX: ON" : "SFX: OFF");
            canvas.requestFocusInWindow();
        });
        switchBox.add(sfxBtn);
        PixelButton helpBtn = Theme.createBlueButton("?");
        helpBtn.setFont(Theme.FONT_BTN_SM);
        helpBtn.setToolTipText("Правила и управление");
        helpBtn.addActionListener(e -> {
            new HelpDialog(SwingUtilities.getWindowAncestor(this)).setVisible(true);
            canvas.requestFocusInWindow();
        });
        switchBox.add(helpBtn);
        netBar.add(switchBox, BorderLayout.EAST);

        northContainer.add(hudBar);
        northContainer.add(Box.createVerticalStrut(5));
        northContainer.add(netBar);
        add(northContainer, BorderLayout.NORTH);

        // 2. CENTER: Pixel Arena Canvas
        add(canvas, BorderLayout.CENTER);

        // 3. EAST: Pixel Room Info + Room Chat Sidebar
        JPanel sidebar = new JPanel(new BorderLayout(8, 8));
        sidebar.setPreferredSize(new Dimension(312, 500));
        sidebar.setOpaque(false);

        PixelPanel infoCard = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        infoCard.setLayout(new BoxLayout(infoCard, BoxLayout.Y_AXIS));
        infoCard.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        roomInfoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        modeInfoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        spectatorsLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        infoCard.add(roomInfoLabel);
        infoCard.add(Box.createVerticalStrut(6));
        infoCard.add(modeInfoLabel);
        infoCard.add(Box.createVerticalStrut(3));
        infoCard.add(spectatorsLabel);
        infoCard.add(Box.createVerticalStrut(8));
        JLabel ctrl1 = Theme.createLabel("WASD / Стрелки — ход", Theme.FONT_MONO, Theme.TEXT_MUTED);
        JLabel ctrl2 = Theme.createLabel("Пробел — поставить бомбу", Theme.FONT_MONO, Theme.TEXT_MUTED);
        ctrl1.setAlignmentX(Component.LEFT_ALIGNMENT);
        ctrl2.setAlignmentX(Component.LEFT_ALIGNMENT);
        infoCard.add(ctrl1);
        infoCard.add(ctrl2);
        infoCard.add(Box.createVerticalStrut(12));

        JPanel btnRow = new JPanel(new GridLayout(1, 2, 8, 0));
        btnRow.setOpaque(false);
        btnRow.setMaximumSize(new Dimension(285, 38));
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        readyBtn.setFont(Theme.FONT_BTN_SM);
        readyBtn.addActionListener(e -> {
            localReady = !localReady;
            actions.onToggleReady(localReady);
            canvas.requestFocusInWindow();
        });
        PixelButton leaveBtn = Theme.createRedButton("В ЛОББИ");
        leaveBtn.setFont(Theme.FONT_BTN_SM);
        leaveBtn.addActionListener(e -> actions.onLeaveRoom());
        btnRow.add(readyBtn);
        btnRow.add(leaveBtn);
        infoCard.add(btnRow);
        sidebar.add(infoCard, BorderLayout.NORTH);

        PixelPanel chatCard = new PixelPanel(Theme.BG_PANEL);
        chatCard.setLayout(new BorderLayout(6, 8));
        chatCard.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        chatCard.add(Theme.createLabel("ЧАТ КОМНАТЫ", Theme.pixelFont(9.5f), Theme.ACCENT_GOLD),
                BorderLayout.NORTH);

        roomChatPane.setEditable(false);
        roomChatPane.setBackground(Theme.BG_INPUT);
        roomChatPane.setForeground(Theme.TEXT_PRIMARY);
        roomChatPane.setFont(Theme.FONT_BODY);
        roomChatPane.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        chatCard.add(Theme.createPixelScroll(roomChatPane), BorderLayout.CENTER);

        JPanel chatInputRow = new JPanel(new BorderLayout(6, 0));
        chatInputRow.setOpaque(false);
        PixelButton sendChatBtn = Theme.createGoldButton("OK");
        sendChatBtn.setPreferredSize(new Dimension(60, 36));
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

        // 60 Hz input sender & HUD network stats refresher
        inputAndHudTimer = new Timer(Constants.TICK_INTERVAL_MS, e -> onTickTimer());
        inputAndHudTimer.start();
    }

    public void disposeResources() {
        inputAndHudTimer.stop();
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this.keyEventDispatcher);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(Theme.BG_DOT);
        for (int y = 8; y < getHeight(); y += 16) {
            for (int x = 8; x < getWidth(); x += 16) {
                g2.fillRect(x, y, 2, 2);
            }
        }
        g2.dispose();
    }

    private boolean handleKeyEvent(KeyEvent e) {
        if (!isShowing()) {
            pressedKeys.clear();
            return false;
        }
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
        String modeStr;
        if (stats.transportMode == TransportMode.HYBRID_UDP) {
            modeStr = stats.udpBound ? "HYBRID TCP+UDP (OK)" : "HYBRID (UDP...)";
            netLedColor = stats.udpBound ? Theme.ACCENT_GREEN_HI : Theme.ACCENT_GOLD;
        } else {
            modeStr = "TCP-ONLY";
            netLedColor = Theme.ACCENT_CYAN;
        }
        netStatsLabel.setText(String.format(
                "%s | PING: %dms | TCP: %d↑/%d↓ | UDP: %d↑/%d↓ (DROP: %d)",
                modeStr, stats.pingMs.get(),
                stats.tcpSent.get(), stats.tcpReceived.get(),
                stats.udpSent.get(), stats.udpReceived.get(),
                stats.udpDroppedOutOfOrder.get()
        ));
    }

    public void resetForNewRoom() {
        currentRoom = null;
        localReady = false;
        prevBombCount = 0;
        prevFlameCount = 0;
        prevPowerupSum = 0;
        pressedKeys.clear();
        roomChatPane.setText("");
        canvas.setSnapshot(null);
        canvas.setOverlayBanner("ОЖИДАНИЕ ИГРОКОВ...");
        syncTransportDropdown();
    }

    public void syncTransportDropdown() {
        suppressTransportEvent = true;
        transportSwitcher.setSelectedIndex(stats.transportMode == TransportMode.TCP_ONLY ? 1 : 0);
        suppressTransportEvent = false;
    }

    public void onRoomState(RoomStateData state) {
        this.currentRoom = state;
        this.p1Name = state.player1Name().isEmpty() ? "Ожидание" : state.player1Name();
        this.p2Name = state.player2Name().isEmpty() ? "Ожидание" : state.player2Name();

        boolean isSpec = state.yourRole() == RoomRole.SPECTATOR;
        canvas.setViewerInfo(isSpec, state.yourSlot(), "1v1 PVP • 60 HZ");

        roomInfoLabel.setText(String.format("КОМНАТА #%d «%s»", state.roomId(), state.roomName().toUpperCase()));
        modeInfoLabel.setText("Режим: 1v1 PvP");
        spectatorsLabel.setText("Зрители (" + state.spectators().size() + "): "
                + (state.spectators().isEmpty() ? "нет" : String.join(", ", state.spectators())));

        if (isSpec) {
            readyBtn.setVisible(false);
        } else {
            readyBtn.setVisible(state.status() != RoomStatus.PLAYING);
            localReady = (state.yourSlot() == 0 && state.player1Ready())
                    || (state.yourSlot() == 1 && state.player2Ready());
            if (localReady) {
                readyBtn.setText("ОТМЕНА");
                readyBtn.setPalette(Theme.ACCENT_ORANGE, Theme.ACCENT_ORANGE_HI, Theme.ACCENT_ORANGE_LO);
            } else {
                readyBtn.setText("ГОТОВ!");
                readyBtn.setPalette(Theme.ACCENT_GREEN, Theme.ACCENT_GREEN_HI, Theme.ACCENT_GREEN_LO);
            }
        }

        if (state.status() == RoomStatus.WAITING) {
            p1TitleHud.setText("P1: " + p1Name.toUpperCase());
            p1SubHud.setText(state.player1Ready() ? "ГОТОВ К БОЮ" : "ОЖИДАНИЕ...");
            p2TitleHud.setText("P2: " + p2Name.toUpperCase());
            p2SubHud.setText(state.player2Ready() ? "ГОТОВ К БОЮ" : "ОЖИДАНИЕ...");
            roundTitleHud.setText("ДО " + state.roundsToWin() + " ПОБЕД(Ы)");
            timerClockHud.setText("WAIT");
            canvas.setOverlayBanner(isSpec
                    ? "SPECTATOR MODE — ОЖИДАНИЕ СТАРТА МАТЧА..."
                    : "НАЖМИТЕ «ГОТОВ!» ДЛЯ НАЧАЛА МАТЧА");
        }
        syncTransportDropdown();
    }

    public void onMatchStart(int roundNumber, int roundsToWin, String p1, String p2) {
        this.p1Name = p1;
        this.p2Name = p2;
        pressedKeys.clear();
        canvas.setOverlayBanner("");
        roundTitleHud.setText("РАУНД " + roundNumber + " (ДО " + roundsToWin + ")");
        canvas.requestFocusInWindow();
    }

    public void onWorldSnapshot(WorldSnapshot snap) {
        canvas.setSnapshot(snap);
        int secs = Math.max(0, snap.roundTimeLeftMs() / 1000);
        roundTitleHud.setText("РАУНД " + snap.roundNumber() + " (ДО " + snap.roundsToWin() + ")");
        timerClockHud.setText(String.format("%02d:%02d", secs / 60, secs % 60));
        timerClockHud.setForeground(snap.suddenDeathActive() ? Theme.ACCENT_RED_HI : Theme.ACCENT_GOLD);

        if (snap.players().size() >= 2) {
            PlayerState p1 = snap.players().get(0);
            PlayerState p2 = snap.players().get(1);
            p1TitleHud.setText(String.format("P1: %s [%d]", p1Name.toUpperCase(), p1.roundsWon()));
            p1SubHud.setText(String.format("%d PTS • B:%d R:%d S:%d",
                    p1.score(), p1.maxBombs(), p1.blastRadius(), p1.speedLevel()));
            p2TitleHud.setText(String.format("P2: %s [%d]", p2Name.toUpperCase(), p2.roundsWon()));
            p2SubHud.setText(String.format("%d PTS • B:%d R:%d S:%d",
                    p2.score(), p2.maxBombs(), p2.blastRadius(), p2.speedLevel()));

            int powerupSum = p1.maxBombs() + p1.blastRadius() + p1.speedLevel()
                    + p2.maxBombs() + p2.blastRadius() + p2.speedLevel();
            if (prevPowerupSum > 0 && powerupSum > prevPowerupSum) {
                SoundEffects.playBonusPickup();
            }
            prevPowerupSum = powerupSum;
        }

        int bombCount = snap.bombs().size();
        int flameCount = snap.flames().size();
        if (bombCount > prevBombCount) {
            SoundEffects.playBombPlace();
        }
        if (flameCount > prevFlameCount) {
            SoundEffects.playExplosion();
        }
        prevBombCount = bombCount;
        prevFlameCount = flameCount;
    }

    public void onRoundEnd(MatchSummary s) {
        RoomStateData r = currentRoom;
        if (r != null && r.yourRole() == RoomRole.PLAYER && s.winnerSlot() >= 0) {
            if (s.winnerSlot() == r.yourSlot()) {
                SoundEffects.playRoundWin();
            } else {
                SoundEffects.playRoundLoss();
            }
        }
        String banner = s.winnerSlot() < 0
                ? "РАУНД " + s.roundNumber() + ": НИЧЬЯ!"
                : "РАУНД " + s.roundNumber() + " ВЫИГРАЛ " + s.winnerName().toUpperCase()
                + " (" + s.p1RoundsWon() + ":" + s.p2RoundsWon() + ")";
        canvas.setOverlayBanner(banner);
    }

    public void onMatchEnd(MatchSummary s) {
        pressedKeys.clear();
        String banner = s.winnerSlot() < 0
                ? "МАТЧ ЗАВЕРШЁН ВНИЧЬЮ!"
                : "ПОБЕДИТЕЛЬ: " + s.winnerName().toUpperCase()
                + " (" + s.p1RoundsWon() + ":" + s.p2RoundsWon() + ")";
        canvas.setOverlayBanner(banner);
    }

    public void appendRoomChat(ChatMessage msg) {
        String ts = timeFmt.format(new Date(msg.timestampMs()));
        StyledDocument doc = roomChatPane.getStyledDocument();
        try {
            appendStyled(doc, "[" + ts + "] ", Theme.TEXT_MUTED);
            if (msg.senderRole() == RoomRole.SYSTEM) {
                appendStyled(doc, "[Сервер] " + msg.text() + "\n", Theme.ACCENT_GOLD);
            } else if (msg.senderRole() == RoomRole.SPECTATOR) {
                appendStyled(doc, "[Зритель] " + msg.senderName() + ": ", Theme.ACCENT_PURPLE_HI);
                appendStyled(doc, msg.text() + "\n", Theme.TEXT_PRIMARY);
            } else {
                Color nameCol = msg.senderName().equalsIgnoreCase(p1Name)
                        ? Theme.ACCENT_GREEN_HI
                        : (msg.senderName().equalsIgnoreCase(p2Name) ? Theme.ACCENT_RED_HI : Theme.ACCENT_BLUE_HI);
                appendStyled(doc, msg.senderName() + ": ", nameCol);
                appendStyled(doc, msg.text() + "\n", Theme.TEXT_PRIMARY);
            }
            roomChatPane.setCaretPosition(doc.getLength());
        } catch (Exception ignored) {
        }
    }

    private void appendStyled(StyledDocument doc, String text, Color color) throws Exception {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        StyleConstants.setFontFamily(attrs, Theme.FONT_BODY.getFamily());
        StyleConstants.setFontSize(attrs, 12);
        doc.insertString(doc.getLength(), text, attrs);
    }
}
