package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.scheduler.AvailabilityReport;
import com.timetable.scheduler.ConstraintScheduler;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * STEP 3 - CHECK AVAILABILITY (Automatic Feasibility Check)
 * Compares every teacher's required weekly periods vs available slots on their availability grid,
 * and every class's required periods vs available teaching slots, showing green/red status & warnings.
 */
public class AvailabilityCheckPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onProceedToGenerate;

    private final JLabel bannerLabel = new JLabel("Checking availability...");
    private final JButton proceedBtn = UiTheme.primaryButton("Proceed to Step 4: Generate ->");

    private final TeacherFeasibilityModel teacherModel;
    private final JTable teacherTable;

    private final ClassFeasibilityModel classModel;
    private final JTable classTable;

    private final JTextArea warningsArea = new JTextArea(4, 50);

    public AvailabilityCheckPanel(DataStore dataStore, Runnable onProceedToGenerate) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onProceedToGenerate = onProceedToGenerate;
        this.teacherModel = new TeacherFeasibilityModel();
        this.teacherTable = new JTable(teacherModel);
        this.classModel = new ClassFeasibilityModel();
        this.classTable = new JTable(classModel);

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel topBar = new JPanel(new BorderLayout(10, 4));
        topBar.setBackground(UiTheme.BG_CARD);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));

        bannerLabel.setFont(UiTheme.FONT_SECTION);
        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightBtns.setBackground(UiTheme.BG_CARD);
        JButton recheckBtn = UiTheme.secondaryButton("Re-run Check");
        recheckBtn.addActionListener(e -> refresh());
        proceedBtn.addActionListener(e -> onProceedToGenerate.run());
        rightBtns.add(recheckBtn);
        rightBtns.add(proceedBtn);

        topBar.add(bannerLabel, BorderLayout.CENTER);
        topBar.add(rightBtns, BorderLayout.EAST);

        UiTheme.styleTable(teacherTable, 26);
        teacherTable.setDefaultRenderer(Object.class, new StatusRenderer(6));
        JPanel teacherCard = new JPanel(new BorderLayout());
        teacherCard.setBackground(UiTheme.BG_CARD);
        teacherCard.setBorder(UiTheme.cardBorder("Teacher Availability Check (Required vs Available Slots)"));
        teacherCard.add(new JScrollPane(teacherTable), BorderLayout.CENTER);

        UiTheme.styleTable(classTable, 26);
        classTable.setDefaultRenderer(Object.class, new StatusRenderer(5));
        JPanel classCard = new JPanel(new BorderLayout());
        classCard.setBackground(UiTheme.BG_CARD);
        classCard.setBorder(UiTheme.cardBorder("Class Capacity Check (Required Periods vs Teaching Slots)"));
        classCard.add(new JScrollPane(classTable), BorderLayout.CENTER);

        JSplitPane tablesSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, teacherCard, classCard);
        tablesSplit.setResizeWeight(0.55);

        warningsArea.setEditable(false);
        warningsArea.setFont(UiTheme.FONT_REGULAR);
        warningsArea.setLineWrap(true);
        warningsArea.setWrapStyleWord(true);
        JPanel warnCard = new JPanel(new BorderLayout());
        warnCard.setBackground(UiTheme.BG_CARD);
        warnCard.setBorder(UiTheme.cardBorder("Feasibility Warnings & Suggested Fixes"));
        warnCard.add(new JScrollPane(warningsArea), BorderLayout.CENTER);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tablesSplit, warnCard);
        mainSplit.setResizeWeight(0.76);

        add(topBar, BorderLayout.NORTH);
        add(mainSplit, BorderLayout.CENTER);
    }

    public final void refresh() {
        AvailabilityReport report = new ConstraintScheduler().checkAvailability(dataStore);
        teacherModel.setRows(report.teacherRows);
        classModel.setRows(report.classRows);

        if (report.isAllPassed()) {
            bannerLabel.setText("ALL CHECKS PASSED: Every teacher and class has enough available slots.");
            bannerLabel.setForeground(new Color(22, 101, 52));
            warningsArea.setText("No availability shortages or unassigned subjects detected. Ready for Step 4: Generate.");
        } else {
            bannerLabel.setText("WARNINGS FOUND (" + report.warnings.size() + "): Fix shortages in Step 1/2 before generating.");
            bannerLabel.setForeground(UiTheme.ACCENT_RED);
            StringBuilder sb = new StringBuilder();
            for (String w : report.warnings) {
                sb.append(" - ").append(w).append("\n");
            }
            warningsArea.setText(sb.toString());
        }
    }

    private static class StatusRenderer extends DefaultTableCellRenderer {
        private final int statusCol;

        StatusRenderer(int statusCol) {
            this.statusCol = statusCol;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int col) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
            if (col == statusCol) {
                String text = value != null ? value.toString() : "";
                setHorizontalAlignment(CENTER);
                setFont(UiTheme.FONT_BOLD);
                if ("OK".equals(text)) {
                    c.setBackground(UiTheme.CELL_FREE_TEACHER);
                    c.setForeground(new Color(22, 101, 52));
                } else {
                    c.setBackground(UiTheme.CELL_UNAVAIL);
                    c.setForeground(new Color(153, 27, 27));
                }
            } else {
                setHorizontalAlignment(LEFT);
                setFont(UiTheme.FONT_REGULAR);
                c.setBackground(isSelected ? table.getSelectionBackground() : Color.WHITE);
                c.setForeground(UiTheme.TEXT_DARK);
            }
            return c;
        }
    }

    private static class TeacherFeasibilityModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Teacher Name", "Subjects", "Required/Wk", "Grid Avail", "Max/Day Cap", "Status", "Details"};
        private List<AvailabilityReport.TeacherFeasibilityRow> rows = new ArrayList<>();

        void setRows(List<AvailabilityReport.TeacherFeasibilityRow> rows) {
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
            AvailabilityReport.TeacherFeasibilityRow row = rows.get(r);
            return switch (c) {
                case 0 -> row.teacherId;
                case 1 -> row.teacherName;
                case 2 -> row.subjectsSummary;
                case 3 -> row.requiredPeriods;
                case 4 -> row.rawAvailableSlots;
                case 5 -> row.effectiveCapacity;
                case 6 -> row.ok ? "OK" : "SHORTAGE";
                case 7 -> row.statusMessage;
                default -> "";
            };
        }
    }

    private static class ClassFeasibilityModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Standard / Class", "Level", "Required/Wk", "Available Slots", "Status", "Details"};
        private List<AvailabilityReport.ClassFeasibilityRow> rows = new ArrayList<>();

        void setRows(List<AvailabilityReport.ClassFeasibilityRow> rows) {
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
            AvailabilityReport.ClassFeasibilityRow row = rows.get(r);
            return switch (c) {
                case 0 -> row.classId;
                case 1 -> row.standardLabel;
                case 2 -> row.levelName;
                case 3 -> row.requiredPeriods;
                case 4 -> row.availableTeachingSlots;
                case 5 -> row.ok ? "OK" : "ISSUE";
                case 6 -> row.statusMessage;
                default -> "";
            };
        }
    }
}
