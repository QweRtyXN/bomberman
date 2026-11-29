package com.bomberman.client.ui;

import com.bomberman.shared.model.ScoreEntry;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Pixel-art modal leaderboard displaying persistent Top-Scores from SQLite.
 */
public class TopScoresDialog extends JDialog {
    public TopScoresDialog(Frame owner, List<ScoreEntry> scores) {
        super(owner, "ТАБЛИЦА ЛИДЕРОВ — TOP-SCORES", true);
        setSize(680, 440);
        setLocationRelativeTo(owner);

        PixelPanel root = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        root.setLayout(new BorderLayout(10, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JLabel title = Theme.createLabel("ТОП ИГРОКОВ BOMBERMAN", Theme.pixelFont(13f), Theme.ACCENT_GOLD);
        root.add(title, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"#", "ИГРОК", "ОЧКИ", "РЕКОРД", "ПОБ.", "ПОР.", "НИЧ.", "БЛОКИ"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };

        int rank = 1;
        for (ScoreEntry e : scores) {
            model.addRow(new Object[]{
                    "#" + rank++, e.username(), e.totalScore(), e.bestMatchScore(),
                    e.wins(), e.losses(), e.draws(), e.blocksDestroyed()
            });
        }

        JTable table = new JTable(model);
        Theme.styleTable(table);
        DefaultTableCellRenderer rankRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel,
                                                           boolean focus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, val, sel, false, row, col);
                c.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                if (!sel) {
                    c.setBackground(row % 2 == 0 ? Theme.BG_INPUT : new Color(0x131829));
                    if (col == 0) {
                        c.setForeground(row == 0 ? Theme.ACCENT_GOLD : (row == 1 ? Theme.ACCENT_CYAN : Theme.TEXT_MUTED));
                    } else if (col == 2) {
                        c.setForeground(Theme.ACCENT_GREEN_HI);
                    } else {
                        c.setForeground(Theme.TEXT_PRIMARY);
                    }
                }
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(rankRenderer);
        }
        root.add(Theme.createPixelScroll(table), BorderLayout.CENTER);

        PixelButton closeBtn = Theme.createBlueButton("ЗАКРЫТЬ");
        closeBtn.addActionListener(e -> dispose());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        bottom.setOpaque(false);
        bottom.add(closeBtn);
        root.add(bottom, BorderLayout.SOUTH);

        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(Theme.BG_DARK);
        outer.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        outer.add(root, BorderLayout.CENTER);
        setContentPane(outer);
    }
}
