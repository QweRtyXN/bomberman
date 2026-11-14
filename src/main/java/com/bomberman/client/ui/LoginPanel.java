package com.bomberman.client.ui;

import com.bomberman.client.network.GameNetworkClient;
import com.bomberman.shared.Constants;
import com.bomberman.shared.model.DiscoveredServer;
import com.bomberman.shared.model.TransportMode;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/**
 * Initial connection, LAN UDP Broadcast discovery, transport selection (TCP+UDP vs TCP-only),
 * and Login / Registration screen.
 */
public class LoginPanel extends JPanel {
    public interface LoginActions {
        void onConnectAndLogin(String host, int tcpPort, TransportMode mode, String user, String pass);
        void onConnectAndRegister(String host, int tcpPort, TransportMode mode, String user, String pass, String email);
    }

    private final JTextField hostField = Theme.createTextField(Constants.DEFAULT_HOST, 14);
    private final JTextField portField = Theme.createTextField(String.valueOf(Constants.DEFAULT_TCP_PORT), 6);
    private final JComboBox<String> transportBox = new JComboBox<>(new String[]{
            "TCP + UDP (гибридный, рекомендуется)",
            "Только TCP (резервный режим)"
    });

    private final JTextField loginUser = Theme.createTextField("", 18);
    private final JPasswordField loginPass = Theme.createPasswordField(18);

    private final JTextField regUser = Theme.createTextField("", 18);
    private final JPasswordField regPass = Theme.createPasswordField(18);
    private final JTextField regEmail = Theme.createTextField("", 18);

    private final JLabel statusLabel = Theme.createLabel("Укажите сервер и выполните вход или регистрацию.",
            Theme.FONT_BODY, Theme.TEXT_MUTED);

    public LoginPanel(LoginActions actions) {
        setLayout(new GridBagLayout());
        setBackground(Theme.BG_DARK);

        JPanel container = new JPanel();
        container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));
        container.setBackground(Theme.BG_PANEL);
        container.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER, 1),
                BorderFactory.createEmptyBorder(20, 26, 20, 26)
        ));

        JLabel title = Theme.createLabel("BOMBERMAN NETWORK (1v1 / PvE)", Theme.FONT_TITLE, Theme.ACCENT_ORANGE);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel sub = Theme.createLabel("Raw Sockets • TCP + UDP • Windows & macOS", Theme.FONT_BODY, Theme.TEXT_MUTED);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);
        container.add(title);
        container.add(Box.createVerticalStrut(4));
        container.add(sub);
        container.add(Box.createVerticalStrut(16));

        // Server connection block
        JPanel netPanel = new JPanel(new GridBagLayout());
        netPanel.setBackground(Theme.BG_CARD);
        netPanel.setBorder(Theme.cardBorder("Подключение к серверу"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0;
        netPanel.add(Theme.createLabel("IP / Хост:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        netPanel.add(hostField, g);
        g.gridx = 2; g.weightx = 0;
        netPanel.add(Theme.createLabel("TCP порт:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 3;
        netPanel.add(portField, g);

        g.gridx = 0; g.gridy = 1;
        netPanel.add(Theme.createLabel("Протокол:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.gridwidth = 2;
        netPanel.add(transportBox, g);

        JButton discoverBtn = Theme.createButton("Найти в LAN (UDP)", Theme.ACCENT_PURPLE);
        discoverBtn.addActionListener(e -> runLanDiscovery());
        g.gridx = 3; g.gridwidth = 1;
        netPanel.add(discoverBtn, g);

        container.add(netPanel);
        container.add(Box.createVerticalStrut(14));

        // Login / Register tabs
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.FONT_BOLD);
        tabs.addTab("Вход", buildLoginTab(actions));
        tabs.addTab("Регистрация", buildRegisterTab(actions));
        container.add(tabs);

        container.add(Box.createVerticalStrut(12));
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        container.add(statusLabel);

        add(container);
    }

    private JPanel buildLoginTab(LoginActions actions) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Theme.BG_CARD);
        p.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 6, 6, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0;
        p.add(Theme.createLabel("Логин:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(loginUser, g);

        g.gridx = 0; g.gridy = 1; g.weightx = 0;
        p.add(Theme.createLabel("Пароль:", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(loginPass, g);

        JButton loginBtn = Theme.createButton("Войти на сервер", Theme.ACCENT_BLUE);
        loginBtn.addActionListener(e -> {
            int port = parsePort();
            if (port < 0) return;
            setStatus("Подключение...", Theme.ACCENT_GOLD);
            actions.onConnectAndLogin(hostField.getText().trim(), port, selectedMode(),
                    loginUser.getText().trim(), new String(loginPass.getPassword()));
        });
        g.gridx = 0; g.gridy = 2; g.gridwidth = 2;
        p.add(loginBtn, g);
        return p;
    }

    private JPanel buildRegisterTab(LoginActions actions) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Theme.BG_CARD);
        p.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 6, 6, 6);
        g.fill = GridBagConstraints.HORIZONTAL;

        g.gridx = 0; g.gridy = 0;
        p.add(Theme.createLabel("Логин (3–20):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regUser, g);

        g.gridx = 0; g.gridy = 1; g.weightx = 0;
        p.add(Theme.createLabel("Пароль (4+):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regPass, g);

        g.gridx = 0; g.gridy = 2; g.weightx = 0;
        p.add(Theme.createLabel("Email (AES-256):", Theme.FONT_BOLD, Theme.TEXT_PRIMARY), g);
        g.gridx = 1; g.weightx = 1.0;
        p.add(regEmail, g);

        JButton regBtn = Theme.createButton("Зарегистрироваться", Theme.ACCENT_GREEN);
        regBtn.addActionListener(e -> {
            int port = parsePort();
            if (port < 0) return;
            setStatus("Регистрация...", Theme.ACCENT_GOLD);
            actions.onConnectAndRegister(hostField.getText().trim(), port, selectedMode(),
                    regUser.getText().trim(), new String(regPass.getPassword()), regEmail.getText().trim());
        });
        g.gridx = 0; g.gridy = 3; g.gridwidth = 2;
        p.add(regBtn, g);
        return p;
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
                        setStatus("Серверы в локальной сети не найдены. Укажите IP вручную.", Theme.ACCENT_ORANGE);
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
                            + ":" + first.tcpPort() + ", UDP:" + first.udpPort() + ")", Theme.ACCENT_GREEN);
                } catch (Exception ex) {
                    setStatus("Ошибка поиска: " + ex.getMessage(), Theme.ACCENT_RED);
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
            setStatus("Некорректный TCP порт.", Theme.ACCENT_RED);
            return -1;
        }
    }

    private TransportMode selectedMode() {
        return transportBox.getSelectedIndex() == 1 ? TransportMode.TCP_ONLY : TransportMode.HYBRID_UDP;
    }

    public void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }
}
