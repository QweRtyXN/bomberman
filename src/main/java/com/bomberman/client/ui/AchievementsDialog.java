package com.bomberman.client.ui;

import com.bomberman.shared.model.AchievementInfo;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Pixel-art modal dialog displaying all 8 server achievements and unlock progress.
 */
public class AchievementsDialog extends JDialog {
    public AchievementsDialog(Frame owner, List<AchievementInfo> items) {
        super(owner, "ДОСТИЖЕНИЯ ИГРОКА (ACHIEVEMENTS)", true);
        setSize(700, 430);
        setLocationRelativeTo(owner);

        PixelPanel root = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        root.setLayout(new BorderLayout(10, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        long unlockedCount = items.stream().filter(AchievementInfo::unlocked).count();
        JLabel title = Theme.createLabel(
                String.format("ДОСТИЖЕНИЯ: %d / %d", unlockedCount, items.size()),
                Theme.pixelFont(13f), Theme.ACCENT_PURPLE_HI);
        root.add(title, BorderLayout.NORTH);

        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"СТАТУС", "ДОСТИЖЕНИЕ", "ОПИСАНИЕ", "ПОЛУЧЕНО"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };

        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yy HH:mm");
        for (AchievementInfo a : items) {
            model.addRow(new Object[]{
                    a.unlocked() ? "ОТКРЫТО" : "ЗАКРЫТО",
                    a.title(),
                    a.description(),
                    a.unlocked() ? fmt.format(new Date(a.unlockedAtMs())) : "—"
            });
        }

        JTable table = new JTable(model);
        Theme.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(92);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(300);
        table.getColumnModel().getColumn(3).setPreferredWidth(118);

        DefaultTableCellRenderer achRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel,
                                                           boolean focus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, val, sel, false, row, col);
                c.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                if (!sel) {
                    c.setBackground(row % 2 == 0 ? Theme.BG_INPUT : new Color(0x131829));
                    boolean isUnlocked = "ОТКРЫТО".equals(t.getValueAt(row, 0));
                    if (col == 0) {
                        c.setForeground(isUnlocked ? Theme.ACCENT_GREEN_HI : Theme.TEXT_MUTED);
                    } else if (col == 1) {
                        c.setForeground(isUnlocked ? Theme.ACCENT_GOLD : Theme.TEXT_MUTED);
                    } else {
                        c.setForeground(isUnlocked ? Theme.TEXT_PRIMARY : Theme.TEXT_MUTED);
                    }
                }
                return c;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(achRenderer);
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
