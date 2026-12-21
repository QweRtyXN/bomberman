package com.bomberman.client.ui;

import com.bomberman.shared.Constants;
import com.bomberman.shared.model.BonusType;

import javax.swing.*;
import java.awt.*;

/**
 * Pixel-art modal dialog explaining Bomberman 1v1 controls, explosion mechanics,
 * power-ups (rendered with PixelSprites fillRect icons), and TCP/UDP transport modes.
 */
public class HelpDialog extends JDialog {
    public HelpDialog(Window owner) {
        super(owner, "ПРАВИЛА И УПРАВЛЕНИЕ — BOMBERMAN", ModalityType.APPLICATION_MODAL);
        setSize(680, 520);
        setLocationRelativeTo(owner);

        PixelPanel root = new PixelPanel(Theme.BG_PANEL).withGoldCorners();
        root.setLayout(new BorderLayout(10, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JLabel title = Theme.createLabel("ПРАВИЛА ИГРЫ BOMBERMAN 1v1", Theme.pixelFont(12.5f), Theme.ACCENT_GOLD);
        root.add(title, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);

        body.add(buildSection("УПРАВЛЕНИЕ",
                "• WASD или Стрелки — перемещение по лабиринту (Corner-Assist помогает огибать колонны).",
                "• Пробел или E — установить бомбу в текущей клетке (фитиль 2.5 сек).",
                "• Ввод в чате справа — общение в комнате (игроки + зрители) и в общем лобби."));
        body.add(Box.createVerticalStrut(10));

        body.add(buildSection("МЕХАНИКА АРЕНЫ И ОЧКИ",
                "• Взрыв расходится крестом: каменные колонны останавливают луч, ящики разрушаются (+10 очков).",
                "• Цепная детонация: волна взрыва мгновенно подрывает соседнюю бомбу (+50 очков, ачивка).",
                "• Sudden Death: за последние 30 секунд раунда арена сужается по спирали каменными блоками.",
                "• Победа в раунде: +" + Constants.SCORE_ROUND_WIN + " очков; победа в матче: +" + Constants.SCORE_MATCH_WIN + " очков."));
        body.add(Box.createVerticalStrut(10));

        // Power-ups card with live 24x24 pixel sprites
        PixelPanel bonusCard = new PixelPanel(Theme.BG_INPUT);
        bonusCard.setLayout(new BoxLayout(bonusCard, BoxLayout.Y_AXIS));
        bonusCard.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        bonusCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel bonusHdr = Theme.createLabel("БОНУСЫ ИЗ РАЗРУШЕННЫХ ЯЩИКОВ (32% ШАНС, +25 ОЧКОВ)",
                Theme.pixelFont(8.5f), Theme.ACCENT_GOLD);
        bonusHdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        bonusCard.add(bonusHdr);
        bonusCard.add(Box.createVerticalStrut(8));

        bonusCard.add(buildBonusRow(BonusType.EXTRA_BOMB, "Доп. мина (+B)",
                "Увеличивает максимум одновременных бомб (до " + Constants.LIMIT_MAX_BOMBS + ")."));
        bonusCard.add(Box.createVerticalStrut(5));
        bonusCard.add(buildBonusRow(BonusType.BLAST_RADIUS, "Пламя (+R)",
                "Расширяет радиус крестообразного взрыва (до " + Constants.LIMIT_BLAST_RADIUS + " клеток)."));
        bonusCard.add(Box.createVerticalStrut(5));
        bonusCard.add(buildBonusRow(BonusType.SPEED_UP, "Сапоги скорости (+S)",
                "Повышает скорость бега по коридорам (до +" + Constants.MAX_SPEED_LEVEL + " уровней)."));
        body.add(bonusCard);
        body.add(Box.createVerticalStrut(10));

        body.add(buildSection("СЕТЬ И РЕЖИМ ЗРИТЕЛЯ",
                "• TCP + UDP (гибрид): вход, чат и события идут по TCP, ввод и снапшоты 60 Гц — по UDP.",
                "• Только TCP: весь трафик идёт по TCP; режим можно переключать прямо во время матча.",
                "• Spectator Mode: кнопка «СМОТРЕТЬ (SPEC)» открывает прямую трансляцию любой комнаты."));

        JScrollPane scroll = Theme.createPixelScroll(body);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        root.add(scroll, BorderLayout.CENTER);

        PixelButton closeBtn = Theme.createGoldButton("ПОНЯТНО");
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

    private JPanel buildSection(String heading, String... lines) {
        PixelPanel card = new PixelPanel(Theme.BG_INPUT);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel hdr = Theme.createLabel(heading, Theme.pixelFont(8.5f), Theme.ACCENT_GOLD);
        hdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(hdr);
        card.add(Box.createVerticalStrut(6));

        for (String line : lines) {
            JLabel lbl = Theme.createLabel(line, Theme.FONT_BODY, Theme.TEXT_PRIMARY);
            lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(lbl);
            card.add(Box.createVerticalStrut(3));
        }
        return card;
    }

    private JPanel buildBonusRow(BonusType type, String name, String desc) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(new JLabel(PixelSprites.createBonusIcon(type, 1)), BorderLayout.WEST);
        JLabel text = Theme.createLabel(name + " — " + desc, Theme.FONT_BODY, Theme.TEXT_PRIMARY);
        row.add(text, BorderLayout.CENTER);
        return row;
    }
}
