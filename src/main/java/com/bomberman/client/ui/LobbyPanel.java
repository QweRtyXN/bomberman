package com.bomberman.client.ui;

import com.bomberman.shared.model.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Lobby hub displaying all simultaneous active rooms, room creation,
 * join/spectate controls, Top-Scores / Achievements launchers, and Global Chat.
 */
public class LobbyPanel extends JPanel {
    public interface LobbyActions {
        void onRefreshRooms();
        void onCreateRoom(String name, GameMode mode, int roundsToWin, int softPercent);
        void onJoinRoom(int roomId, RoomRole role);
        void onSendGlobalChat(String text);
        void onRequestTopScores();
        void onRequestAchievements();
        void onLogout();
    }

    private final LobbyActions actions;
    private final JLabel userLabel = Theme.createLabel("Игрок: —", Theme.FONT_SUBTITLE, Theme.TEXT_PRIMARY);
    private final JLabel transportLabel = Theme.createLabel("Транспорт: —", Theme.FONT_MONO, Theme.ACCENT_GOLD);

    private final DefaultTableModel roomTableModel;
    private final JTable roomTable;
    private List<RoomInfo> cachedRooms = new ArrayList<>();

    private final JTextArea globalChatArea = new JTextArea();
    private final JTextField chatInput = Theme.createTextField("", 20);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss");

    public LobbyPanel(LobbyActions actions) {
        this.actions = actions;
        setLayout(new BorderLayout(10, 10));
        setBackground(Theme.BG_DARK);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Top bar
        JPanel topBar = new JPanel(new BorderLayout(10, 0));
        topBar.setBackground(Theme.BG_PANEL);
        topBar.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JPanel leftInfo = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        leftInfo.setOpaque(false);
        leftInfo.add(userLabel);
        leftInfo.add(transportLabel);
        topBar.add(leftInfo, BorderLayout.WEST);

        JPanel topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topButtons.setOpaque(false);
        JButton scoresBtn = Theme.createButton("Топ-игроки", Theme.ACCENT_GOLD.darker());
        JButton achBtn = Theme.createButton("Достижения", Theme.ACCENT_PURPLE);
        JButton refreshBtn = Theme.createButton("Обновить", Theme.BG_CARD);
        JButton logoutBtn = Theme.createButton("Выход", Theme.ACCENT_RED);

        scoresBtn.addActionListener(e -> actions.onRequestTopScores());
        achBtn.addActionListener(e -> actions.onRequestAchievements());
        refreshBtn.addActionListener(e -> actions.onRefreshRooms());
        logoutBtn.addActionListener(e -> actions.onLogout());

        topButtons.add(scoresBtn);
        topButtons.add(achBtn);
        topButtons.add(refreshBtn);
        topButtons.add(logoutBtn);
        topBar.add(topButtons, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // Center split: Rooms (left) + Global Chat (right)
        roomTableModel = new DefaultTableModel(
                new Object[]{"ID", "Комната", "Режим", "Игроки", "Зрители", "Раунды", "Статус"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        roomTable = new JTable(roomTableModel);
        roomTable.setBackground(Theme.BG_CARD);
        roomTable.setForeground(Theme.TEXT_PRIMARY);
        roomTable.setSelectionBackground(Theme.ACCENT_BLUE);
        roomTable.setSelectionForeground(Color.WHITE);
        roomTable.setRowHeight(26);
        roomTable.setFont(Theme.FONT_BODY);
        roomTable.getTableHeader().setBackground(Theme.BG_PANEL);
        roomTable.getTableHeader().setForeground(Theme.TEXT_PRIMARY);
        roomTable.getTableHeader().setFont(Theme.FONT_BOLD);
        roomTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel roomsPanel = new JPanel(new BorderLayout(8, 8));
        roomsPanel.setBackground(Theme.BG_PANEL);
        roomsPanel.setBorder(Theme.cardBorder("Активные игровые комнаты (многопользовательский сервер)"));
        JScrollPane tableScroll = new JScrollPane(roomTable);
        tableScroll.getViewport().setBackground(Theme.BG_CARD);
        roomsPanel.add(tableScroll, BorderLayout.CENTER);

        JPanel roomButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        roomButtons.setOpaque(false);
        JButton createBtn = Theme.createButton("+ Создать игру", Theme.ACCENT_GREEN);
        JButton joinBtn = Theme.createButton("Войти игроком", Theme.ACCENT_BLUE);
        JButton spectateBtn = Theme.createButton("Смотреть (Spectator)", Theme.ACCENT_PURPLE);

        createBtn.addActionListener(e -> openCreateRoomDialog());
        joinBtn.addActionListener(e -> joinSelected(RoomRole.PLAYER));
        spectateBtn.addActionListener(e -> joinSelected(RoomRole.SPECTATOR));

        roomButtons.add(createBtn);
        roomButtons.add(joinBtn);
        roomButtons.add(spectateBtn);
        roomsPanel.add(roomButtons, BorderLayout.SOUTH);

        // Global chat panel
        JPanel chatPanel = new JPanel(new BorderLayout(6, 6));
        chatPanel.setBackground(Theme.BG_PANEL);
        chatPanel.setBorder(Theme.cardBorder("Общий чат лобби"));
        chatPanel.setPreferredSize(new Dimension(320, 400));

        globalChatArea.setEditable(false);
        globalChatArea.setLineWrap(true);
        globalChatArea.setWrapStyleWord(true);
        globalChatArea.setBackground(Theme.BG_DARK);
        globalChatArea.setForeground(Theme.TEXT_PRIMARY);
        globalChatArea.setFont(Theme.FONT_BODY);

        JScrollPane chatScroll = new JScrollPane(globalChatArea);
        chatPanel.add(chatScroll, BorderLayout.CENTER);

        JPanel chatBottom = new JPanel(new BorderLayout(6, 0));
        chatBottom.setOpaque(false);
        JButton sendBtn = Theme.createButton("Отпр.", Theme.ACCENT_BLUE);
        Runnable doSend = () -> {
            String txt = chatInput.getText().trim();
            if (!txt.isEmpty()) {
                actions.onSendGlobalChat(txt);
                chatInput.setText("");
            }
        };
        sendBtn.addActionListener(e -> doSend.run());
        chatInput.addActionListener(e -> doSend.run());
        chatBottom.add(chatInput, BorderLayout.CENTER);
        chatBottom.add(sendBtn, BorderLayout.EAST);
        chatPanel.add(chatBottom, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, roomsPanel, chatPanel);
        split.setResizeWeight(0.68);
        split.setBackground(Theme.BG_DARK);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);
    }

    public void setUserInfo(AuthResult auth, String transportDesc) {
        userLabel.setText(String.format("Игрок: %s  |  Очки: %d  |  W/L: %d/%d",
                auth.username(), auth.totalScore(), auth.wins(), auth.losses()));
        transportLabel.setText(transportDesc);
    }

    public void setTransportText(String text) {
        transportLabel.setText(text);
    }

    public void updateRoomList(List<RoomInfo> rooms) {
        this.cachedRooms = new ArrayList<>(rooms);
        roomTableModel.setRowCount(0);
        for (RoomInfo r : rooms) {
            String modeStr = r.mode() == GameMode.PVE ? "PvE (vs Bot)" : "1v1 PvP";
            String statusStr = switch (r.status()) {
                case WAITING -> "Ожидание";
                case PLAYING -> "Идёт матч";
                case FINISHED -> "Завершён";
            };
            String playersStr = r.playerCount() + "/" + r.maxPlayers()
                    + (r.player1Name().isEmpty() ? "" : " [" + r.player1Name()
                    + (r.player2Name().isEmpty() ? "" : " vs " + r.player2Name()) + "]");
            roomTableModel.addRow(new Object[]{
                    r.roomId(), r.roomName(), modeStr, playersStr,
                    r.spectatorCount(), "до " + r.roundsToWin(), statusStr
            });
        }
    }

    public void appendChat(ChatMessage msg) {
        String ts = timeFmt.format(new Date(msg.timestampMs()));
        globalChatArea.append(String.format("[%s] %s: %s%n", ts, msg.senderName(), msg.text()));
        globalChatArea.setCaretPosition(globalChatArea.getDocument().getLength());
    }

    private void joinSelected(RoomRole role) {
        int row = roomTable.getSelectedRow();
        if (row < 0 || row >= cachedRooms.size()) {
            JOptionPane.showMessageDialog(this, "Выберите комнату из списка.", "Комната не выбрана",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        actions.onJoinRoom(cachedRooms.get(row).roomId(), role);
    }

    private void openCreateRoomDialog() {
        JTextField nameField = Theme.createTextField("Арена #" + (cachedRooms.size() + 1), 16);
        JComboBox<String> modeBox = new JComboBox<>(new String[]{
                "1v1 PvP (Игрок против Игрока)",
                "PvE (Игрок против Серверного Бота)"
        });
        JSpinner roundsSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 5, 1));
        JSpinner blocksSpinner = new JSpinner(new SpinnerNumberModel(60, 30, 80, 5));

        JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
        form.setBackground(Theme.BG_PANEL);
        form.add(Theme.createLabel("Название комнаты:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(nameField);
        form.add(Theme.createLabel("Режим игры:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(modeBox);
        form.add(Theme.createLabel("Побед в раундах:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(roundsSpinner);
        form.add(Theme.createLabel("Кирпичи на карте (%):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(blocksSpinner);

        int res = JOptionPane.showConfirmDialog(this, form, "Создать новую игру",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            GameMode mode = modeBox.getSelectedIndex() == 1 ? GameMode.PVE : GameMode.PVP;
            actions.onCreateRoom(
                    nameField.getText().trim(),
                    mode,
                    (Integer) roundsSpinner.getValue(),
                    (Integer) blocksSpinner.getValue()
            );
        }
    }
}
