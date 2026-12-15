package com.bomberman.client.ui;

import com.bomberman.shared.model.*;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Retro pixel-art lobby hub displaying simultaneous active rooms,
 * room creation, join/spectate controls, Top-Scores/Achievements buttons, and colored Global Chat.
 */
public class LobbyPanel extends JPanel {
    public interface LobbyActions {
        void onRefreshRooms();
        void onCreateRoom(String name, int roundsToWin, int softPercent);
        void onJoinRoom(int roomId, RoomRole role);
        void onSendGlobalChat(String text);
        void onRequestTopScores();
        void onRequestAchievements();
        void onLogout();
    }

    private final LobbyActions actions;
    private final JLabel userLabel = Theme.createLabel("ИГРОК: —", Theme.pixelFont(10.5f), Theme.TEXT_PRIMARY);
    private final JLabel roomsTitleLabel =
            Theme.createLabel("АКТИВНЫЕ ИГРОВЫЕ КОМНАТЫ (0)", Theme.pixelFont(10.5f), Theme.ACCENT_GOLD);

    private final JLabel transportLabel = Theme.createLabel("ТРАНСПОРТ: —", Theme.FONT_MONO, Theme.ACCENT_GREEN_HI);

    private final DefaultTableModel roomTableModel;
    private final JTable roomTable;
    private List<RoomInfo> cachedRooms = new ArrayList<>();

    private final JTextPane globalChatPane = new JTextPane();
    private final JTextField chatInput = Theme.createTextField("", 18);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm");

    public LobbyPanel(LobbyActions actions) {
        this.actions = actions;
        setLayout(new BorderLayout(10, 10));
        setBackground(Theme.BG_DARK);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        // 1. Top Pixel Header Bar
        PixelPanel topBar = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        topBar.setLayout(new BorderLayout(10, 0));
        topBar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        JPanel leftProfile = new JPanel(new BorderLayout(12, 0));
        leftProfile.setOpaque(false);
        leftProfile.add(new JLabel(PixelSprites.createPlayerIcon(0, 2, 1)), BorderLayout.WEST);

        JPanel infoCol = new JPanel();
        infoCol.setLayout(new BoxLayout(infoCol, BoxLayout.Y_AXIS));
        infoCol.setOpaque(false);
        infoCol.add(userLabel);
        infoCol.add(Box.createVerticalStrut(4));

        JPanel ledRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        ledRow.setOpaque(false);
        JPanel led = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                PixelSprites.drawPixelLed(g2, 1, 2, Theme.ACCENT_GREEN_HI);
                g2.dispose();
            }
        };
        led.setOpaque(false);
        led.setPreferredSize(new Dimension(13, 14));
        ledRow.add(led);
        ledRow.add(Box.createHorizontalStrut(6));
        ledRow.add(transportLabel);
        ledRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        userLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        infoCol.add(ledRow);
        leftProfile.add(infoCol, BorderLayout.CENTER);
        topBar.add(leftProfile, BorderLayout.WEST);

        JPanel topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        topButtons.setOpaque(false);
        PixelButton helpBtn = Theme.createBlueButton("? ПРАВИЛА");
        PixelButton scoresBtn = Theme.createGoldButton("ТОП-ИГРОКИ");
        PixelButton achBtn = Theme.createPurpleButton("АЧИВКИ");
        PixelButton refreshBtn = Theme.createNeutralButton("ОБНОВ.");
        PixelButton logoutBtn = Theme.createRedButton("ВЫХОД");

        helpBtn.setFont(Theme.FONT_BTN_SM);
        scoresBtn.setFont(Theme.FONT_BTN_SM);
        achBtn.setFont(Theme.FONT_BTN_SM);
        refreshBtn.setFont(Theme.FONT_BTN_SM);
        logoutBtn.setFont(Theme.FONT_BTN_SM);

        helpBtn.addActionListener(e -> new HelpDialog(SwingUtilities.getWindowAncestor(this)).setVisible(true));
        scoresBtn.addActionListener(e -> actions.onRequestTopScores());
        achBtn.addActionListener(e -> actions.onRequestAchievements());
        refreshBtn.addActionListener(e -> actions.onRefreshRooms());
        logoutBtn.addActionListener(e -> actions.onLogout());

        topButtons.add(helpBtn);
        topButtons.add(scoresBtn);
        topButtons.add(achBtn);
        topButtons.add(refreshBtn);
        topButtons.add(logoutBtn);
        topBar.add(topButtons, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // 2. Left Panel: Active Rooms Table
        roomTableModel = new DefaultTableModel(
                new Object[]{"ID", "КОМНАТА", "ИГРОКИ (1v1)", "ЗРИТ.", "РАУНД.", "СТАТУС"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        roomTable = new JTable(roomTableModel);
        Theme.styleTable(roomTable);
        roomTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        installRoomTableRenderers();
        roomTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && roomTable.getSelectedRow() >= 0) {
                    joinSelected(RoomRole.PLAYER);
                }
            }
        });


        PixelPanel roomsPanel = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        roomsPanel.setLayout(new BorderLayout(8, 10));
        roomsPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        roomsPanel.add(roomsTitleLabel, BorderLayout.NORTH);
        roomsPanel.add(Theme.createPixelScroll(roomTable), BorderLayout.CENTER);

        JPanel roomButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        roomButtons.setOpaque(false);
        PixelButton createBtn = Theme.createGreenButton("+ СОЗДАТЬ ИГРУ");
        PixelButton joinBtn = Theme.createBlueButton("ВОЙТИ ИГРОКОМ");
        PixelButton spectateBtn = Theme.createPurpleButton("СМОТРЕТЬ (SPEC)");

        createBtn.addActionListener(e -> openCreateRoomDialog());
        joinBtn.addActionListener(e -> joinSelected(RoomRole.PLAYER));
        spectateBtn.addActionListener(e -> joinSelected(RoomRole.SPECTATOR));

        roomButtons.add(createBtn);
        roomButtons.add(joinBtn);
        roomButtons.add(spectateBtn);
        roomsPanel.add(roomButtons, BorderLayout.SOUTH);

        // 3. Right Panel: Global Lobby Chat
        PixelPanel chatPanel = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        chatPanel.setLayout(new BorderLayout(6, 10));
        chatPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        chatPanel.setPreferredSize(new Dimension(330, 420));
        chatPanel.add(Theme.createLabel("ОБЩИЙ ЧАТ ЛОББИ", Theme.pixelFont(10.5f), Theme.ACCENT_GOLD),
                BorderLayout.NORTH);

        globalChatPane.setEditable(false);
        globalChatPane.setBackground(Theme.BG_INPUT);
        globalChatPane.setForeground(Theme.TEXT_PRIMARY);
        globalChatPane.setFont(Theme.FONT_BODY);
        globalChatPane.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        chatPanel.add(Theme.createPixelScroll(globalChatPane), BorderLayout.CENTER);

        JPanel chatBottom = new JPanel(new BorderLayout(8, 0));
        chatBottom.setOpaque(false);
        PixelButton sendBtn = Theme.createGoldButton("OK");
        sendBtn.setPreferredSize(new Dimension(64, 38));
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

        JPanel centerGrid = new JPanel(new BorderLayout(10, 0));
        centerGrid.setOpaque(false);
        centerGrid.add(roomsPanel, BorderLayout.CENTER);
        centerGrid.add(chatPanel, BorderLayout.EAST);
        add(centerGrid, BorderLayout.CENTER);
    }

    private void installRoomTableRenderers() {
        roomTable.getColumnModel().getColumn(0).setPreferredWidth(48);
        roomTable.getColumnModel().getColumn(1).setPreferredWidth(165);
        roomTable.getColumnModel().getColumn(2).setPreferredWidth(215);
        roomTable.getColumnModel().getColumn(3).setPreferredWidth(58);
        roomTable.getColumnModel().getColumn(4).setPreferredWidth(72);
        roomTable.getColumnModel().getColumn(5).setPreferredWidth(110);

        DefaultTableCellRenderer colored = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel,
                                                           boolean focus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, val, sel, false, row, col);
                c.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                if (!sel) {
                    c.setBackground(row % 2 == 0 ? Theme.BG_INPUT : new Color(0x131829));
                    String s = val == null ? "" : val.toString();
                    if (col == 0) c.setForeground(Theme.ACCENT_GOLD);
                    else if (col == 3) c.setForeground(Theme.ACCENT_PURPLE_HI);
                    else if (col == 5) {
                        if (s.contains("ОЖИДАНИЕ")) c.setForeground(Theme.ACCENT_GREEN_HI);
                        else if (s.contains("МАТЧ")) c.setForeground(Theme.ACCENT_ORANGE);
                        else c.setForeground(Theme.TEXT_MUTED);
                    } else {
                        c.setForeground(Theme.TEXT_PRIMARY);
                    }
                }
                return c;
            }
        };
        for (int i = 0; i < roomTable.getColumnCount(); i++) {
            roomTable.getColumnModel().getColumn(i).setCellRenderer(colored);
        }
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

    public void setUserInfo(AuthResult auth, String transportDesc) {
        userLabel.setText(String.format("%s  |  %d PTS  |  W/L: %d/%d",
                auth.username().toUpperCase(), auth.totalScore(), auth.wins(), auth.losses()));
        transportLabel.setText(transportDesc.toUpperCase());
    }

    public void setTransportText(String text) {
        transportLabel.setText(text.toUpperCase());
    }

    public void updateRoomList(List<RoomInfo> rooms) {
        this.cachedRooms = new ArrayList<>(rooms);
        roomsTitleLabel.setText("АКТИВНЫЕ ИГРОВЫЕ КОМНАТЫ (" + rooms.size() + ")");
        roomTableModel.setRowCount(0);
        for (RoomInfo r : rooms) {
            String statusStr = switch (r.status()) {
                case WAITING -> "ОЖИДАНИЕ";
                case PLAYING -> "ИДЁТ МАТЧ";
                case FINISHED -> "ЗАВЕРШЁН";
            };
            String playersStr = r.playerCount() + "/" + r.maxPlayers()
                    + (r.player1Name().isEmpty() ? "" : " [" + r.player1Name()
                    + (r.player2Name().isEmpty() ? "" : " vs " + r.player2Name()) + "]");
            roomTableModel.addRow(new Object[]{
                    "#" + r.roomId(), r.roomName(), playersStr,
                    r.spectatorCount(), "до " + r.roundsToWin(), statusStr
            });
        }
    }

    public void appendChat(ChatMessage msg) {
        String ts = timeFmt.format(new Date(msg.timestampMs()));
        StyledDocument doc = globalChatPane.getStyledDocument();
        try {
            appendStyled(doc, "[" + ts + "] ", Theme.TEXT_MUTED);
            appendStyled(doc, msg.senderName() + ": ", Theme.ACCENT_CYAN);
            appendStyled(doc, msg.text() + "\n", Theme.TEXT_PRIMARY);
            globalChatPane.setCaretPosition(doc.getLength());
        } catch (Exception ignored) {
        }
    }

    private void appendStyled(StyledDocument doc, String text, Color color) throws Exception {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        StyleConstants.setFontFamily(attrs, Theme.FONT_BODY.getFamily());
        StyleConstants.setFontSize(attrs, 13);
        doc.insertString(doc.getLength(), text, attrs);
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
        JSpinner roundsSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 5, 1));
        JSpinner blocksSpinner = new JSpinner(new SpinnerNumberModel(60, 30, 80, 5));

        PixelPanel form = new PixelPanel(Theme.BG_PANEL);
        form.setLayout(new GridLayout(3, 2, 10, 10));
        form.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        form.add(Theme.createLabel("НАЗВАНИЕ КОМНАТЫ:", Theme.FONT_BOLD, Theme.ACCENT_GOLD));
        form.add(nameField);
        form.add(Theme.createLabel("ПОБЕД В РАУНДАХ:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(roundsSpinner);
        form.add(Theme.createLabel("ЯЩИКИ НА КАРТЕ (%):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY));
        form.add(blocksSpinner);

        int res = JOptionPane.showConfirmDialog(this, form, "СОЗДАТЬ КОМНАТУ 1v1",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res == JOptionPane.OK_OPTION) {
            actions.onCreateRoom(
                    nameField.getText().trim(),
                    (Integer) roundsSpinner.getValue(),
                    (Integer) blocksSpinner.getValue()
            );
        }
    }
}
