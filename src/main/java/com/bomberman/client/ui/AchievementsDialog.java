package com.bomberman.client.ui;

import com.bomberman.shared.model.AchievementInfo;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Modal window displaying all server achievements and unlock progress for the authenticated user.
 */
public class AchievementsDialog extends JDialog {
    public AchievementsDialog(Frame owner, List<AchievementInfo> items) {
        super(owner, "Достижения игрока (Achievements)", true);
        setSize(660, 400);
        setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(Theme.BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        long unlockedCount = items.stream().filter(AchievementInfo::unlocked).count();
        JLabel title = Theme.createLabel(
                String.format("Достижения: %d / %d", unlockedCount, items.size()),
                Theme.FONT_TITLE, Theme.ACCENT_PURPLE);
        root.add(title, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Статус", "Достижение", "Описание", "Получено"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };

        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yyyy HH:mm");
        for (AchievementInfo a : items) {
            model.addRow(new Object[]{
                    a.unlocked() ? "✓ Открыто" : "— Закрыто",
                    a.title(),
                    a.description(),
                    a.unlocked() ? fmt.format(new Date(a.unlockedAtMs())) : "—"
            });
        }

        JTable table = new JTable(model);
        table.setBackground(Theme.BG_CARD);
        table.setForeground(Theme.TEXT_PRIMARY);
        table.setRowHeight(28);
        table.setFont(Theme.FONT_BODY);
        table.getTableHeader().setBackground(Theme.BG_PANEL);
        table.getTableHeader().setForeground(Theme.TEXT_PRIMARY);
        table.getTableHeader().setFont(Theme.FONT_BOLD);
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(290);
        table.getColumnModel().getColumn(3).setPreferredWidth(120);

        JScrollPane scroll = new JScrollPane(table);
        scroll.getViewport().setBackground(Theme.BG_CARD);
        root.add(scroll, BorderLayout.CENTER);

        JButton closeBtn = Theme.createButton("Закрыть", Theme.ACCENT_BLUE);
        closeBtn.addActionListener(e -> dispose());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.setOpaque(false);
        bottom.add(closeBtn);
        root.add(bottom, BorderLayout.SOUTH);

        setContentPane(root);
    }
}
