package com.timetable.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.border.Border;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;

/**
 * Shared modern palette, fonts, and Swing component styling helpers.
 */
public final class UiTheme {
    public static final Color BG_APP = new Color(244, 247, 251);
    public static final Color BG_CARD = Color.WHITE;
    public static final Color BG_HEADER = new Color(24, 43, 73);
    public static final Color PRIMARY = new Color(37, 99, 235);
    public static final Color PRIMARY_DARK = new Color(29, 78, 216);
    public static final Color ACCENT_GREEN = new Color(16, 148, 102);
    public static final Color ACCENT_AMBER = new Color(217, 119, 6);
    public static final Color ACCENT_RED = new Color(210, 48, 48);
    public static final Color BORDER_LIGHT = new Color(218, 225, 235);
    public static final Color TEXT_DARK = new Color(30, 41, 59);
    public static final Color TEXT_MUTED = new Color(100, 116, 139);

    // Timetable cell colors
    public static final Color CELL_KEY_CORE = new Color(219, 234, 254);
    public static final Color CELL_CORE = new Color(241, 245, 249);
    public static final Color CELL_LAB = new Color(209, 250, 229);
    public static final Color CELL_ELECTIVE = new Color(237, 233, 254);
    public static final Color CELL_BREAK = new Color(254, 243, 199);
    public static final Color CELL_HOLIDAY = new Color(254, 226, 226);
    public static final Color CELL_SUB = new Color(253, 230, 138);
    public static final Color CELL_FREE = new Color(250, 251, 253);

    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 18);
    public static final Font FONT_SECTION = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font FONT_REGULAR = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 11);

    private UiTheme() {
    }

    public static Border cardBorder(String title) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(BORDER_LIGHT, 1, true),
                        title,
                        0, 0, FONT_SECTION, BG_HEADER),
                BorderFactory.createEmptyBorder(8, 10, 10, 10));
    }

    public static JButton primaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(PRIMARY);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 14));
        return btn;
    }

    public static JButton secondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_REGULAR);
        btn.setBackground(new Color(236, 241, 248));
        btn.setForeground(TEXT_DARK);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)));
        return btn;
    }

    public static JButton dangerButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(ACCENT_RED);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        return btn;
    }

    public static void styleTable(JTable table, int rowHeight) {
        table.setFont(FONT_REGULAR);
        table.setRowHeight(rowHeight);
        table.setGridColor(BORDER_LIGHT);
        table.setShowGrid(true);
        table.setFillsViewportHeight(true);
        table.setSelectionBackground(new Color(214, 228, 255));
        table.setSelectionForeground(TEXT_DARK);
        JTableHeader header = table.getTableHeader();
        header.setFont(FONT_BOLD);
        header.setBackground(new Color(232, 238, 248));
        header.setForeground(BG_HEADER);
    }

    public static JPanel statCard(String labelText, JLabel valueLabel, Color accent) {
        JPanel card = new JPanel(new java.awt.BorderLayout(4, 4));
        card.setBackground(BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(3, 0, 0, 0, accent),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(BORDER_LIGHT),
                        BorderFactory.createEmptyBorder(10, 12, 10, 12))));
        JLabel title = new JLabel(labelText);
        title.setFont(FONT_SMALL);
        title.setForeground(TEXT_MUTED);
        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 20));
        valueLabel.setForeground(TEXT_DARK);
        card.add(title, java.awt.BorderLayout.NORTH);
        card.add(valueLabel, java.awt.BorderLayout.CENTER);
        return card;
    }
}
