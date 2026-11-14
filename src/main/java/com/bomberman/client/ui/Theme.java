package com.bomberman.client.ui;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;

/**
 * Unified cross-platform visual theme designed to render identically
 * on Windows and macOS under Swing Cross-Platform Look & Feel.
 */
public final class Theme {
    private Theme() {}

    public static final Color BG_DARK = new Color(20, 24, 34);
    public static final Color BG_PANEL = new Color(30, 36, 50);
    public static final Color BG_CARD = new Color(39, 47, 65);
    public static final Color BORDER = new Color(62, 74, 98);

    public static final Color TEXT_PRIMARY = new Color(238, 242, 250);
    public static final Color TEXT_MUTED = new Color(156, 168, 192);

    public static final Color ACCENT_BLUE = new Color(59, 130, 246);
    public static final Color ACCENT_ORANGE = new Color(249, 115, 22);
    public static final Color ACCENT_GREEN = new Color(34, 197, 94);
    public static final Color ACCENT_RED = new Color(239, 68, 68);
    public static final Color ACCENT_PURPLE = new Color(168, 85, 247);
    public static final Color ACCENT_GOLD = new Color(250, 204, 21);

    public static final Font FONT_TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    public static final Font FONT_SUBTITLE = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    public static final Font FONT_BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    public static final Font FONT_MONO = new Font(Font.MONOSPACED, Font.PLAIN, 12);

    public static void applyGlobalLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        UIManager.put("Panel.background", BG_DARK);
        UIManager.put("OptionPane.background", BG_PANEL);
        UIManager.put("OptionPane.messageForeground", TEXT_PRIMARY);
        UIManager.put("TabbedPane.background", BG_PANEL);
        UIManager.put("TabbedPane.foreground", TEXT_PRIMARY);
        UIManager.put("TabbedPane.selected", BG_CARD);
        UIManager.put("ComboBox.background", BG_CARD);
        UIManager.put("ComboBox.foreground", TEXT_PRIMARY);
    }

    public static JButton createButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(FONT_BOLD);
        b.setFocusPainted(false);
        b.setOpaque(true);
        b.setBorderPainted(true);
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(bg.darker(), 1),
                BorderFactory.createEmptyBorder(7, 14, 7, 14)
        ));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    public static JTextField createTextField(String initial, int cols) {
        JTextField tf = new JTextField(initial, cols);
        styleInput(tf);
        return tf;
    }

    public static JPasswordField createPasswordField(int cols) {
        JPasswordField pf = new JPasswordField(cols);
        styleInput(pf);
        return pf;
    }

    public static void styleInput(JTextField tf) {
        tf.setBackground(BG_DARK);
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(TEXT_PRIMARY);
        tf.setFont(FONT_BODY);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)
        ));
    }

    public static JLabel createLabel(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static Border cardBorder(String title) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(BORDER, 1),
                        " " + title + " ",
                        0, 0, FONT_BOLD, TEXT_MUTED
                ),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)
        );
    }
}
