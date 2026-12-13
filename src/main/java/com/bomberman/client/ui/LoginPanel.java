package com.bomberman.client.ui;

import com.bomberman.client.network.GameNetworkClient;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.DiscoveredServer;
import com.bomberman.shared.model.TransportMode;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/**
 * Retro pixel-art connection, LAN UDP Broadcast discovery, protocol selector,
 * and Login / Registration screen.
 */
public class LoginPanel extends JPanel {
    public interface LoginActions {
        void onConnectAndLogin(String host, int tcpPort, TransportMode mode, String user, String pass);
        void onConnectAndRegister(String host, int tcpPort, TransportMode mode, String user, String pass, String email);
    }

    private final JTextField hostField = Theme.createTextField(Constants.DEFAULT_HOST, 13);
    private final JTextField portField = Theme.createTextField(String.valueOf(Constants.DEFAULT_TCP_PORT), 6);
    private final JComboBox<String> transportBox = new JComboBox<>(new String[]{
            "TCP + UDP (гибрид)",
            "Только TCP (резерв)"
    });

    private final JTextField loginUser = Theme.createTextField("", 18);
    private final JPasswordField loginPass = Theme.createPasswordField(18);

    private final JTextField regUser = Theme.createTextField("", 18);
    private final JPasswordField regPass = Theme.createPasswordField(18);
    private final JTextField regEmail = Theme.createTextField("", 18);

    private final CardLayout authCards = new CardLayout();
    private final JPanel authCardContainer = new JPanel(authCards);
    private final PixelButton tabLoginBtn = Theme.createRedButton("ВХОД");
    private final PixelButton tabRegBtn = Theme.createNeutralButton("РЕГИСТРАЦИЯ");

    private final JLabel statusLabel = Theme.createLabel(
            "Укажите сервер и выполните вход или регистрацию", Theme.FONT_MONO, Theme.TEXT_MUTED);
    private volatile Color ledColor = Theme.ACCENT_GREEN_HI;

    public LoginPanel(LoginActions actions) {
        setLayout(new GridBagLayout());
        setBackground(Theme.BG_DARK);
        Theme.styleComboBox(transportBox);
        hostField.setToolTipText("IP-адрес или домен сервера (локально: 127.0.0.1)");
        portField.setToolTipText("TCP-порт сервера от 1 до 65535 (по умолчанию: 9000)");
        transportBox.setToolTipText("Гибрид: TCP (:9000) для управления + UDP (:9001) для игры");


        PixelPanel card = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(20, 26, 18, 26));
        card.setPreferredSize(new Dimension(660, 568));

        // 1. Arcade Title Banner with Radiant & Dire Spoon pixel sprites (keeping BOMBERMAN title!)
        JPanel titleRow = new JPanel(new BorderLayout(12, 0));
        titleRow.setOpaque(false);
        titleRow.setMaximumSize(new Dimension(610, 74));

        JLabel p1Icon = new JLabel(PixelSprites.createPlayerIcon(0, 3, 3));
        JLabel p2Icon = new JLabel(PixelSprites.createPlayerIcon(1, 3, 2));

        JPanel titleCenter = new JPanel();
        titleCenter.setLayout(new BoxLayout(titleCenter, BoxLayout.Y_AXIS));
        titleCenter.setOpaque(false);

        JLabel title = new JLabel("BOMBERMAN") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                int tx = (getWidth() - fm.stringWidth(getText())) / 2;
                int ty = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                g2.setColor(Theme.BEVEL_OUTER);
                g2.drawString(getText(), tx + 3, ty + 3);
                g2.setColor(Theme.ACCENT_RED);
                g2.drawString(getText(), tx + 2, ty + 2);
                g2.setColor(Theme.ACCENT_GOLD);
                g2.drawString(getText(), tx, ty);
                g2.dispose();
            }
        };
        title.setFont(Theme.pixelFont(26f));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setPreferredSize(new Dimension(360, 42));

        JLabel sub = Theme.createLabel("PIXEL NETWORK 1v1 • TCP + UDP", Theme.pixelFont(8.5f), Theme.ACCENT_GREEN_HI);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);
        titleCenter.add(title);
        titleCenter.add(Box.createVerticalStrut(4));
        titleCenter.add(sub);

        titleRow.add(p1Icon, BorderLayout.WEST);
        titleRow.add(titleCenter, BorderLayout.CENTER);
        titleRow.add(p2Icon, BorderLayout.EAST);
        card.add(titleRow);
        card.add(Box.createVerticalStrut(14));

        // 2. Server Connection Pixel Card
        PixelPanel netPanel = new PixelPanel(Theme.BG_CARD);
        netPanel.setLayout(new GridBagLayout());
        netPanel.setBorder(BorderFactory.createEmptyBorder(10, 14, 12, 14));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0; g.gridwidth = 4;
        netPanel.add(Theme.createLabel("ПОДКЛЮЧЕНИЕ К СЕРВЕРУ", Theme.pixelFont(9.5f), Theme.ACCENT_GOLD), g);

        g.gridwidth = 1; g.gridy = 1;
        g.gridx = 0; g.weightx = 0;
        netPanel.add(Theme.createLabel("IP / ХОСТ:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        netPanel.add(hostField, g);
        g.gridx = 2; g.weightx = 0;
        netPanel.add(Theme.createLabel("ПОРТ:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 3; g.weightx = 0.35;
        netPanel.add(portField, g);

        g.gridy = 2;
        g.gridx = 0; g.weightx = 0;
        netPanel.add(Theme.createLabel("ПРОТОКОЛ:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1.0;
        netPanel.add(transportBox, g);

        PixelButton discoverBtn = Theme.createGoldButton("LAN (UDP)");
        discoverBtn.setFont(Theme.FONT_BTN_SM);
        discoverBtn.addActionListener(e -> runLanDiscovery());
        g.gridx = 3; g.gridwidth = 1; g.weightx = 0;
        netPanel.add(discoverBtn, g);

        card.add(netPanel);
        card.add(Box.createVerticalStrut(12));

        // 3. Pixel Tab Bar (ВХОД | РЕГИСТРАЦИЯ)
        JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        tabRow.setOpaque(false);
        tabRow.setMaximumSize(new Dimension(600, 38));
        tabLoginBtn.setPreferredSize(new Dimension(150, 34));
        tabRegBtn.setPreferredSize(new Dimension(190, 34));
        tabLoginBtn.addActionListener(e -> selectTab(true));
        tabRegBtn.addActionListener(e -> selectTab(false));
        tabRow.add(tabLoginBtn);
        tabRow.add(tabRegBtn);
        card.add(tabRow);
        card.add(Box.createVerticalStrut(6));

        // 4. Auth Card Body
        authCardContainer.setOpaque(false);
        authCardContainer.add(buildLoginTab(actions), "LOGIN");
        authCardContainer.add(buildRegisterTab(actions), "REG");
        card.add(authCardContainer);
        card.add(Box.createVerticalStrut(10));

        // 5. Status Line with Pixel LED
        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
            }
        };
        statusRow.setOpaque(false);
        JPanel ledBox = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                PixelSprites.drawPixelLed(g2, 2, 3, ledColor);
                g2.dispose();
            }
        };
        ledBox.setOpaque(false);
        ledBox.setPreferredSize(new Dimension(14, 16));
        statusRow.add(ledBox);
        statusRow.add(statusLabel);
        card.add(statusRow);

        add(card);
        selectTab(true);
    }

    private void selectTab(boolean isLogin) {
        authCards.show(authCardContainer, isLogin ? "LOGIN" : "REG");
        if (isLogin) {
            tabLoginBtn.setPalette(Theme.ACCENT_RED, Theme.ACCENT_RED_HI, Theme.ACCENT_RED_LO);
            tabLoginBtn.setForeground(Color.WHITE);
            tabRegBtn.setPalette(Theme.BG_CARD, Theme.BEVEL_HI, Theme.BEVEL_LO);
            tabRegBtn.setForeground(Theme.TEXT_MUTED);
        } else {
            tabRegBtn.setPalette(Theme.ACCENT_RED, Theme.ACCENT_RED_HI, Theme.ACCENT_RED_LO);
            tabRegBtn.setForeground(Color.WHITE);
            tabLoginBtn.setPalette(Theme.BG_CARD, Theme.BEVEL_HI, Theme.BEVEL_LO);
            tabLoginBtn.setForeground(Theme.TEXT_MUTED);
        }
    }

    private JPanel buildLoginTab(LoginActions actions) {
        PixelPanel p = new PixelPanel(Theme.BG_CARD);
        p.setLayout(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(7, 6, 7, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0; g.weightx = 0;
        p.add(Theme.createLabel("ЛОГИН:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(loginUser, g);

        g.gridx = 0; g.gridy = 1; g.weightx = 0;
        p.add(Theme.createLabel("ПАРОЛЬ:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(loginPass, g);

        PixelButton loginBtn = Theme.createGreenButton("ВОЙТИ НА СЕРВЕР");
        loginBtn.setFont(Theme.pixelFont(11f));
        loginBtn.setPreferredSize(new Dimension(260, 44));
        Runnable doLogin = () -> {
            int port = parsePort();
            if (port < 0) return;
            setStatus("Подключение к серверу...", Theme.ACCENT_GOLD);
            actions.onConnectAndLogin(hostField.getText().trim(), port, selectedMode(),
                    loginUser.getText().trim(), new String(loginPass.getPassword()));
        };
        loginBtn.addActionListener(e -> doLogin.run());
        loginPass.addActionListener(e -> doLogin.run());

        g.gridx = 0; g.gridy = 2; g.gridwidth = 2;
        g.insets = new Insets(14, 6, 4, 6);
        p.add(loginBtn, g);
        return p;
    }

    private JPanel buildRegisterTab(LoginActions actions) {
        PixelPanel p = new PixelPanel(Theme.BG_CARD);
        p.setLayout(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 18, 12, 18));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 6, 5, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0; g.weightx = 0;
        p.add(Theme.createLabel("ЛОГИН (3–20):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regUser, g);

        g.gridx = 0; g.gridy = 1; g.weightx = 0;
        p.add(Theme.createLabel("ПАРОЛЬ (4+):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regPass, g);

        g.gridx = 0; g.gridy = 2; g.weightx = 0;
        p.add(Theme.createLabel("EMAIL (AES):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regEmail, g);

        PixelButton regBtn = Theme.createGreenButton("ЗАРЕГИСТРИРОВАТЬСЯ");
        regBtn.setFont(Theme.pixelFont(10.5f));
        regBtn.setPreferredSize(new Dimension(260, 42));
        Runnable doReg = () -> {
            int port = parsePort();
            if (port < 0) return;
            setStatus("Регистрация аккаунта...", Theme.ACCENT_GOLD);
            actions.onConnectAndRegister(hostField.getText().trim(), port, selectedMode(),
                    regUser.getText().trim(), new String(regPass.getPassword()), regEmail.getText().trim());
        };
        regBtn.addActionListener(e -> doReg.run());
        regEmail.addActionListener(e -> doReg.run());

        g.gridx = 0; g.gridy = 3; g.gridwidth = 2;
        g.insets = new Insets(10, 6, 2, 6);
        p.add(regBtn, g);
        return p;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        int w = getWidth();
        int h = getHeight();

        // Dark mossy temple flagstones backdrop
        int bt = 48; // 24x24 * 2
        for (int y = 0; y < h; y += bt) {
            for (int x = 0; x < w; x += bt) {
                PixelSprites.drawFloor(g2, x, y, 2, x / bt, y / bt, false);
            }
        }

        // Crisp centered Skywrath stone pillar perimeter
        int cols = Math.max(4, w / bt);
        int rows = Math.max(4, h / bt);
        int bx0 = (w - cols * bt) / 2;
        int by0 = (h - rows * bt) / 2;
        for (int gx = 0; gx < cols; gx++) {
            PixelSprites.drawSolid(g2, bx0 + gx * bt, by0, 2);
            PixelSprites.drawSolid(g2, bx0 + gx * bt, by0 + (rows - 1) * bt, 2);
        }
        for (int gy = 1; gy < rows - 1; gy++) {
            PixelSprites.drawSolid(g2, bx0, by0 + gy * bt, 2);
            PixelSprites.drawSolid(g2, bx0 + (cols - 1) * bt, by0 + gy * bt, 2);
        }
        g2.dispose();
    }

    private void runLanDiscovery() {
        setStatus("Поиск серверов через UDP Broadcast :" + Constants.DEFAULT_DISCOVERY_PORT + "...", Theme.ACCENT_GOLD);
        new SwingWorker<List<DiscoveredServer>, Void>() {
            @Override
            protected List<DiscoveredServer> doInBackground() {
                return GameNetworkClient.discoverLanServers(Constants.DEFAULT_DISCOVERY_PORT, 900);
            }

            @Override
            protected void done() {
                try {
                    List<DiscoveredServer> found = get();
                    if (found.isEmpty()) {
                        setStatus("Серверы в локальной сети не найдены. Введите IP вручную.", Theme.ACCENT_ORANGE);
                        return;
                    }
                    DiscoveredServer first = found.get(0);
                    if (found.size() > 1) {
                        String[] options = found.stream()
                                .map(s -> s.serverName() + " (" + s.host() + ":" + s.tcpPort()
                                        + ", комнат: " + s.activeRooms() + ")")
                                .toArray(String[]::new);
                        int idx = JOptionPane.showOptionDialog(LoginPanel.this,
                                "Выберите найденный сервер:", "LAN Discovery",
                                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                                null, options, options[0]);
                        if (idx >= 0) first = found.get(idx);
                    }
                    hostField.setText(first.host());
                    portField.setText(String.valueOf(first.tcpPort()));
                    setStatus("Найден сервер: " + first.serverName() + " (" + first.host()
                            + ":" + first.tcpPort() + ", UDP:" + first.udpPort() + ")", Theme.ACCENT_GREEN_HI);
                } catch (Exception ex) {
                    setStatus("Ошибка поиска: " + ex.getMessage(), Theme.ACCENT_RED_HI);
                }
            }
        }.execute();
    }

    private int parsePort() {
        try {
            int p = Integer.parseInt(portField.getText().trim());
            if (p < 1 || p > 65535) throw new NumberFormatException();
            return p;
        } catch (NumberFormatException ex) {
            setStatus("Некорректный TCP порт. Введите число от 1 до 65535.", Theme.ACCENT_RED_HI);
            return -1;
        }
    }

    private TransportMode selectedMode() {
        return transportBox.getSelectedIndex() == 1 ? TransportMode.TCP_ONLY : TransportMode.HYBRID_UDP;
    }

    public void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
        ledColor = color;
        repaint();
    }
}
