package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.WeekParity;
import com.timetable.util.WeekResolver;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Teacher-wise Timetable Tab:
 * - Teacher dropdown on top + Week view selector
 * - Timetable grid with real time headers showing STANDARD AND SECTION + Subject + Period time
 * - Summary table below listing each Standard/Section handled -> Subject and Periods/Week
 */
public class TeacherViewPanel extends JPanel {
    private final DataStore dataStore;

    private final JComboBox<String> teacherCombo = new JComboBox<>();
    private final JComboBox<String> weekModeCombo = new JComboBox<>(new String[]{
            "Base Repeating (Week A)", "Base Week B", "Specific Calendar Week"
    });
    private final JTextField weekDateField = new JTextField(LocalDate.of(2026, 1, 5).toString(), 9);
    private final JButton prevWeekBtn = UiTheme.secondaryButton("<");
    private final JButton nextWeekBtn = UiTheme.secondaryButton(">");
    private final JLabel activeWeekBadge = new JLabel("Standard Weekly");

    private final TeacherGridModel teacherGridModel;
    private final JTable teacherGridTable;

    private final TeacherSummaryModel summaryModel;
    private final JTable summaryTable;

    public TeacherViewPanel(DataStore dataStore) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.teacherGridModel = new TeacherGridModel();
        this.teacherGridTable = new JTable(teacherGridModel);
        this.summaryModel = new TeacherSummaryModel();
        this.summaryTable = new JTable(summaryModel);

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(UiTheme.BG_CARD);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));

        toolbar.add(new JLabel("Teacher:"));
        teacherCombo.setPreferredSize(new Dimension(280, 28));
        toolbar.add(teacherCombo);
        toolbar.add(new JLabel("Week:"));
        toolbar.add(weekModeCombo);
        toolbar.add(prevWeekBtn);
        toolbar.add(weekDateField);
        toolbar.add(nextWeekBtn);
        activeWeekBadge.setFont(UiTheme.FONT_BOLD);
        activeWeekBadge.setForeground(UiTheme.PRIMARY_DARK);
        toolbar.add(activeWeekBadge);

        UiTheme.styleTable(teacherGridTable, 62);
        teacherGridTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(table, value, false, false, row, col);
                String text = value != null ? value.toString() : "";
                setHorizontalAlignment(CENTER);
                if (col == 0) {
                    c.setBackground(new Color(236, 241, 248));
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                    setText(text);
                } else if (text.startsWith("BREAK") || text.startsWith("LUNCH")) {
                    c.setBackground(UiTheme.CELL_BREAK);
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                    setText("<html><center>" + text.replace(" ", "<br>") + "</center></html>");
                } else if (text.startsWith("HOLIDAY")) {
                    c.setBackground(UiTheme.CELL_HOLIDAY);
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                    setText(text);
                } else if (text.startsWith("UNAVAILABLE")) {
                    c.setBackground(new Color(248, 215, 218));
                    c.setForeground(new Color(153, 27, 27));
                    setFont(UiTheme.FONT_SMALL);
                    setText("<html><center><b>UNAVAILABLE</b></center></html>");
                } else if (text.equals("FREE")) {
                    c.setBackground(UiTheme.CELL_FREE);
                    c.setForeground(UiTheme.TEXT_MUTED);
                    setFont(UiTheme.FONT_SMALL);
                    setText("FREE");
                } else {
                    c.setBackground(text.startsWith("[SUB]") ? UiTheme.CELL_SUB : UiTheme.CELL_KEY_CORE);
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_SMALL);
                    String[] parts = text.split("\\s*\\|\\s*", 2);
                    if (parts.length == 2) {
                        setText("<html><center><b>" + parts[0] + "</b><br><span style='color:#475569'>"
                                + parts[1] + "</span></center></html>");
                    } else {
                        setText("<html><center><b>" + text + "</b></center></html>");
                    }
                }
                return c;
            }
        });

        JPanel gridCard = new JPanel(new BorderLayout());
        gridCard.setBackground(UiTheme.BG_CARD);
        gridCard.setBorder(UiTheme.cardBorder("Teacher Weekly Schedule (Standard / Section, Subject & Time)"));
        gridCard.add(new JScrollPane(teacherGridTable), BorderLayout.CENTER);

        UiTheme.styleTable(summaryTable, 24);
        JPanel summaryCard = new JPanel(new BorderLayout());
        summaryCard.setBackground(UiTheme.BG_CARD);
        summaryCard.setBorder(UiTheme.cardBorder("Assigned Standards & Subjects Summary"));
        summaryCard.add(new JScrollPane(summaryTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, gridCard, summaryCard);
        split.setResizeWeight(0.68);

        add(toolbar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        teacherCombo.addActionListener(e -> refreshGridAndSummary());
        weekModeCombo.addActionListener(e -> refreshGridAndSummary());
        prevWeekBtn.addActionListener(e -> shiftWeek(-1));
        nextWeekBtn.addActionListener(e -> shiftWeek(1));
        weekDateField.addActionListener(e -> refreshGridAndSummary());
    }

    public final void refresh() {
        int prevIndex = teacherCombo.getSelectedIndex();
        teacherCombo.removeAllItems();
        for (Teacher t : dataStore.getTeachersArray()) {
            teacherCombo.addItem(t.getId() + " - " + t.getName());
        }
        if (prevIndex >= 0 && prevIndex < teacherCombo.getItemCount()) {
            teacherCombo.setSelectedIndex(prevIndex);
        }
        refreshGridAndSummary();
    }

    public void refreshGridAndSummary() {
        updateWeekControlsState();
        teacherGridModel.fireTableStructureChanged();
        Teacher selected = getSelectedTeacher();
        summaryModel.setRows(WeekResolver.buildTeacherSummary(dataStore, selected));
    }

    private void shiftWeek(int deltaWeeks) {
        LocalDate current = parseWeekDateOrDefault();
        weekDateField.setText(current.plusWeeks(deltaWeeks).toString());
        weekModeCombo.setSelectedIndex(2);
        refreshGridAndSummary();
    }

    private void updateWeekControlsState() {
        boolean calendarMode = weekModeCombo.getSelectedIndex() == 2;
        weekDateField.setEnabled(calendarMode);
        prevWeekBtn.setEnabled(calendarMode);
        nextWeekBtn.setEnabled(calendarMode);
        TimetableConfig cfg = dataStore.getConfig();
        if (calendarMode) {
            LocalDate mon = WeekResolver.normalizeToMonday(parseWeekDateOrDefault());
            WeekParity resolved = WeekResolver.resolveParityForWeek(cfg, mon);
            activeWeekBadge.setText("Week of " + mon + " (" + (cfg.isAlternatingWeeksEnabled() ? resolved.getDisplayName() : "Standard") + ")");
        } else if (cfg.isAlternatingWeeksEnabled()) {
            activeWeekBadge.setText((weekModeCombo.getSelectedIndex() == 1 ? WeekParity.WEEK_B : WeekParity.WEEK_A).getDisplayName());
        } else {
            activeWeekBadge.setText("Standard Weekly");
        }
    }

    private LocalDate parseWeekDateOrDefault() {
        try {
            return LocalDate.parse(weekDateField.getText().trim());
        } catch (Exception ex) {
            return dataStore.getConfig().getSemesterStartDate();
        }
    }

    private Teacher getSelectedTeacher() {
        int idx = teacherCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getTeachers().size()) {
            return null;
        }
        return dataStore.getTeachers().get(idx);
    }

    private class TeacherGridModel extends AbstractTableModel {
        @Override
        public int getRowCount() {
            return dataStore.getConfig().getWorkingDays();
        }

        @Override
        public int getColumnCount() {
            return dataStore.getConfig().getPeriodsPerDay() + 1;
        }

        @Override
        public String getColumnName(int col) {
            if (col == 0) {
                return "Day / Time";
            }
            return dataStore.getConfig().getPeriodHeader(col - 1);
        }

        @Override
        public Object getValueAt(int row, int col) {
            Day day = Day.activeDays(dataStore.getConfig().getWorkingDays())[row];
            if (col == 0) {
                return day.getDisplayName();
            }
            Teacher t = getSelectedTeacher();
            if (t == null) {
                return "";
            }
            WeekParity parity = weekModeCombo.getSelectedIndex() == 1 ? WeekParity.WEEK_B : WeekParity.WEEK_A;
            LocalDate weekDate = weekModeCombo.getSelectedIndex() == 2 ? parseWeekDateOrDefault() : null;
            String[][] grid = WeekResolver.buildTeacherScheduleGrid(dataStore, t, parity, weekDate);
            return grid[row][col - 1];
        }
    }

    private static class TeacherSummaryModel extends AbstractTableModel {
        private final String[] cols = {"Standard / Class", "Section ID", "Level", "Subject", "Periods / Week"};
        private List<WeekResolver.TeacherStandardSummaryRow> rows = new ArrayList<>();

        void setRows(List<WeekResolver.TeacherStandardSummaryRow> rows) {
            this.rows = rows != null ? rows : new ArrayList<>();
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int col) {
            return cols[col];
        }

        @Override
        public Object getValueAt(int r, int c) {
            WeekResolver.TeacherStandardSummaryRow row = rows.get(r);
            return switch (c) {
                case 0 -> row.standardLabel;
                case 1 -> row.sectionId;
                case 2 -> row.levelName;
                case 3 -> row.subjectName + " (" + row.subjectCode + ")";
                case 4 -> row.periodsPerWeek;
                default -> "";
            };
        }
    }
}
