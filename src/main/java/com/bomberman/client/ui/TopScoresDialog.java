package com.bomberman.client.ui;

import com.bomberman.shared.model.ScoreEntry;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Modal leaderboard window displaying persistent Top-Scores from the server's SQLite DB.
 */
public class TopScoresDialog extends JDialog {
    public TopScoresDialog(Frame owner, List<ScoreEntry> scores) {
        super(owner, "Таблица лидеров — Top-Scores", true);
        setSize(640, 420);
        setLocationRelativeTo(owner);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(Theme.BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel title = Theme.createLabel("Топ игроков Bomberman", Theme.FONT_TITLE, Theme.ACCENT_GOLD);
        root.add(title, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"#", "Игрок", "Всего очков", "Лучший матч", "Победы", "Пораж.", "Ничьи", "Блоки"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };

        int rank = 1;
        for (ScoreEntry e : scores) {
            model.addRow(new Object[]{
                    rank++, e.username(), e.totalScore(), e.bestMatchScore(),
                    e.wins(), e.losses(), e.draws(), e.blocksDestroyed()
            });
        }

        JTable table = new JTable(model);
        table.setBackground(Theme.BG_CARD);
        table.setForeground(Theme.TEXT_PRIMARY);
        table.setRowHeight(25);
        table.setFont(Theme.FONT_BODY);
        table.getTableHeader().setBackground(Theme.BG_PANEL);
        table.getTableHeader().setForeground(Theme.TEXT_PRIMARY);
        table.getTableHeader().setFont(Theme.FONT_BOLD);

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
