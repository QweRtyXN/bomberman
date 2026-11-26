package com.bomberman.client.ui;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.io.InputStream;

/**
 * Retro 16-bit pixel-art visual theme with embedded Cyrillic OFL fonts
 * (Press Start 2P for titles/buttons/HUD + IBM Plex Mono Bold for tables/chat)
 * rendering identically on Windows and macOS under Swing Cross-Platform Look & Feel.
 */
public final class Theme {
    private Theme() {}

    // Deep retro arcade palette
    public static final Color BG_DARK = new Color(0x10131F);
    public static final Color BG_DOT = new Color(0x171C2E);
    public static final Color BG_PANEL = new Color(0x1A1F33);
    public static final Color BG_CARD = new Color(0x232A45);
    public static final Color BG_INPUT = new Color(0x0C0F1A);

    public static final Color BEVEL_OUTER = new Color(0x06080F);
    public static final Color BEVEL_HI = new Color(0x536391);
    public static final Color BEVEL_LO = new Color(0x090B14);
    public static final Color BEVEL_SUNKEN_HI = new Color(0x060810);
    public static final Color BEVEL_SUNKEN_LO = new Color(0x3E4C75);
    public static final Color BORDER = new Color(0x374368);

    public static final Color TEXT_PRIMARY = new Color(0xF4F7FF);
    public static final Color TEXT_MUTED = new Color(0x90A0C4);

    public static final Color ACCENT_BLUE = new Color(0x2584FF);
    public static final Color ACCENT_BLUE_HI = new Color(0x60A5FA);
    public static final Color ACCENT_BLUE_LO = new Color(0x1E3A8A);

    public static final Color ACCENT_ORANGE = new Color(0xFF6B2B);
    public static final Color ACCENT_ORANGE_HI = new Color(0xFDBA74);
    public static final Color ACCENT_ORANGE_LO = new Color(0x9A3412);

    public static final Color ACCENT_GREEN = new Color(0x16A34A);
    public static final Color ACCENT_GREEN_HI = new Color(0x4ADE80);
    public static final Color ACCENT_GREEN_LO = new Color(0x14532D);

    public static final Color ACCENT_RED = new Color(0xDC2626);
    public static final Color ACCENT_RED_HI = new Color(0xF87171);
    public static final Color ACCENT_RED_LO = new Color(0x7F1D1D);

    public static final Color ACCENT_PURPLE = new Color(0x9333EA);
    public static final Color ACCENT_PURPLE_HI = new Color(0xC084FC);
    public static final Color ACCENT_PURPLE_LO = new Color(0x581C87);

    public static final Color ACCENT_GOLD = new Color(0xFFD23F);
    public static final Color ACCENT_GOLD_BTN = new Color(0xCA8A04);
    public static final Color ACCENT_GOLD_HI = new Color(0xFDE047);
    public static final Color ACCENT_GOLD_LO = new Color(0x713F12);

    public static final Color ACCENT_CYAN = new Color(0x22D3EE);

    // Embedded fonts loaded from classpath (/fonts/...)
    private static final Font BASE_PIXEL_FONT = loadEmbeddedFont("/fonts/PressStart2P-Regular.ttf", Font.BOLD);
    private static final Font BASE_MONO_FONT = loadEmbeddedFont("/fonts/IBMPlexMono-Bold.ttf", Font.BOLD);

    public static Font pixelFont(float size) {
        return BASE_PIXEL_FONT.deriveFont(Font.PLAIN, size);
    }

    public static Font monoFont(float size) {
        return BASE_MONO_FONT.deriveFont(Font.PLAIN, size);
    }

    public static final Font FONT_TITLE = pixelFont(22f);
    public static final Font FONT_SUBTITLE = pixelFont(11f);
    public static final Font FONT_BTN = pixelFont(9.5f);
    public static final Font FONT_BTN_SM = pixelFont(8.5f);
    public static final Font FONT_BODY = monoFont(13f);
    public static final Font FONT_BOLD = monoFont(13.5f);
    public static final Font FONT_MONO = monoFont(12f);

    private static Font loadEmbeddedFont(String resourcePath, int fallbackStyle) {
        try (InputStream is = Theme.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                Font f = Font.createFont(Font.TRUETYPE_FONT, is);
                GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);
                return f;
            }
        } catch (Exception e) {
            System.err.println("[THEME] Failed to load font " + resourcePath + ": " + e.getMessage());
        }
        return new Font(Font.MONOSPACED, fallbackStyle, 13);
    }

    public static void applyGlobalLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        UIManager.put("Panel.background", BG_DARK);
        UIManager.put("OptionPane.background", BG_PANEL);
        UIManager.put("OptionPane.messageForeground", TEXT_PRIMARY);
        UIManager.put("OptionPane.messageFont", FONT_BODY);
        UIManager.put("OptionPane.buttonFont", FONT_BTN_SM);
        UIManager.put("ComboBox.background", BG_INPUT);
        UIManager.put("ComboBox.foreground", ACCENT_GOLD);
        UIManager.put("ComboBox.selectionBackground", ACCENT_BLUE);
        UIManager.put("ComboBox.selectionForeground", Color.WHITE);
        UIManager.put("ComboBox.buttonBackground", BG_CARD);
        UIManager.put("ComboBox.buttonDarkShadow", BEVEL_OUTER);
        UIManager.put("ComboBox.buttonHighlight", BEVEL_HI);
        UIManager.put("ScrollBar.background", BG_DARK);
        UIManager.put("ScrollBar.thumb", BORDER);
        UIManager.put("ScrollBar.track", BG_INPUT);
        UIManager.put("Spinner.background", BG_INPUT);
        UIManager.put("Spinner.foreground", TEXT_PRIMARY);
    }

    public static PixelButton createBlueButton(String text) {
        return new PixelButton(text, ACCENT_BLUE, ACCENT_BLUE_HI, ACCENT_BLUE_LO, FONT_BTN);
    }

    public static PixelButton createGreenButton(String text) {
        return new PixelButton(text, ACCENT_GREEN, ACCENT_GREEN_HI, ACCENT_GREEN_LO, FONT_BTN);
    }

    public static PixelButton createRedButton(String text) {
        return new PixelButton(text, ACCENT_RED, ACCENT_RED_HI, ACCENT_RED_LO, FONT_BTN);
    }

    public static PixelButton createPurpleButton(String text) {
        return new PixelButton(text, ACCENT_PURPLE, ACCENT_PURPLE_HI, ACCENT_PURPLE_LO, FONT_BTN);
    }

    public static PixelButton createGoldButton(String text) {
        return new PixelButton(text, ACCENT_GOLD_BTN, ACCENT_GOLD_HI, ACCENT_GOLD_LO, FONT_BTN);
    }

    public static PixelButton createNeutralButton(String text) {
        return new PixelButton(text, BG_CARD, BEVEL_HI, BEVEL_LO, FONT_BTN);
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
        tf.setBackground(BG_INPUT);
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(ACCENT_GOLD);
        tf.setFont(FONT_BODY);
        tf.setBorder(createSunkenBorder(5, 9));
    }

    public static <T> void styleComboBox(JComboBox<T> box) {
        box.setBackground(BG_INPUT);
        box.setForeground(ACCENT_GOLD);
        box.setFont(FONT_MONO);
        box.setBorder(BorderFactory.createLineBorder(BORDER, 2));
        box.setFocusable(false);
    }

    public static Border createSunkenBorder(int padV, int padH) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.LOWERED,
                        BEVEL_SUNKEN_LO, BEVEL_SUNKEN_LO, BEVEL_SUNKEN_HI, BEVEL_OUTER),
                BorderFactory.createEmptyBorder(padV, padH, padV, padH)
        );
    }

    public static JLabel createLabel(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static JScrollPane createPixelScroll(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.getViewport().setBackground(BG_INPUT);
        scroll.setBackground(BG_INPUT);
        scroll.setBorder(createSunkenBorder(2, 2));
        if (view instanceof JTable t) {
            scroll.setColumnHeaderView(t.getTableHeader());
            scroll.getColumnHeader().setBackground(BG_CARD);
        }
        return scroll;
    }

    public static void styleTable(JTable table) {
        table.setBackground(BG_INPUT);
        table.setForeground(TEXT_PRIMARY);
        table.setSelectionBackground(new Color(0x2B3A67));
        table.setSelectionForeground(ACCENT_GOLD);
        table.setGridColor(new Color(0x1E253D));
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setRowHeight(32);
        table.setFont(FONT_BODY);
        table.setIntercellSpacing(new Dimension(6, 2));

        JTableHeader hdr = table.getTableHeader();
        hdr.setBackground(BG_CARD);
        hdr.setForeground(ACCENT_CYAN);
        hdr.setFont(pixelFont(8.5f));
        hdr.setPreferredSize(new Dimension(hdr.getPreferredSize().width, 32));
        hdr.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, BORDER));
        hdr.setReorderingAllowed(false);

        DefaultTableCellRenderer cellPad = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(t, value, isSelected, false, row, col);
                c.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? BG_INPUT : new Color(0x121626));
                    c.setForeground(TEXT_PRIMARY);
                }
                return c;
            }
        };
        table.setDefaultRenderer(Object.class, cellPad);
    }
}
