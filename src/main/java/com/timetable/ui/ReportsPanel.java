package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.util.ReportGenerator;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reports Panel: Teacher Workload (total periods/week, periods per standard, average),
 * Unassigned Subjects, and Utilization Summary.
 */
public class ReportsPanel extends JPanel {
    private final DataStore dataStore;

    private final JLabel totalHoursVal = new JLabel("0");
    private final JLabel avgHoursVal = new JLabel("0.0");
    private final JLabel sectionUtilVal = new JLabel("0%");
    private final JLabel teacherUtilVal = new JLabel("0%");

    private final WorkloadTableModel workloadModel;
    private final JTable workloadTable;
    private final JTextArea unassignedArea = new JTextArea(8, 40);

    public ReportsPanel(DataStore dataStore) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.workloadModel = new WorkloadTableModel();
        this.workloadTable = new JTable(workloadModel);
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel statsRow = new JPanel(new GridLayout(1, 4, 10, 10));
        statsRow.setBackground(UiTheme.BG_APP);
        statsRow.add(UiTheme.statCard("Total Weekly Teaching Periods", totalHoursVal, UiTheme.PRIMARY));
        statsRow.add(UiTheme.statCard("Average Periods / Teacher", avgHoursVal, UiTheme.ACCENT_GREEN));
        statsRow.add(UiTheme.statCard("Section Slot Utilization", sectionUtilVal, UiTheme.ACCENT_AMBER));
        statsRow.add(UiTheme.statCard("Teacher Capacity Utilization", teacherUtilVal, UiTheme.BG_HEADER));

        UiTheme.styleTable(workloadTable, 26);
        JPanel tableCard = new JPanel(new BorderLayout(6, 6));
        tableCard.setBackground(UiTheme.BG_CARD);
        tableCard.setBorder(UiTheme.cardBorder("Teacher Workload & Periods Per Standard"));
        tableCard.add(new JScrollPane(workloadTable), BorderLayout.CENTER);

        unassignedArea.setEditable(false);
        unassignedArea.setFont(UiTheme.FONT_REGULAR);
        JPanel unassignedCard = new JPanel(new BorderLayout(6, 6));
        unassignedCard.setBackground(UiTheme.BG_CARD);
        unassignedCard.setBorder(UiTheme.cardBorder("Unassigned Subjects & Placement Gaps"));
        unassignedCard.add(new JScrollPane(unassignedArea), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableCard, unassignedCard);
        split.setResizeWeight(0.66);

        add(statsRow, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    public final void refresh() {
        ReportGenerator.UtilizationReport report = ReportGenerator.generateReport(dataStore);
        totalHoursVal.setText(String.valueOf(report.totalWeeklyHours));
        avgHoursVal.setText(String.format("%.1f hrs", report.averageTeacherWeeklyHours));
        sectionUtilVal.setText(String.format("%.1f%% (%d/%d)",
                report.sectionUtilizationPercent, report.occupiedTeachingSlots, report.totalTeachingSlotCapacity));
        teacherUtilVal.setText(String.format("%.1f%%", report.teacherCapacityUtilizationPercent));

        workloadModel.setRows(report.workloadRows);

        if (report.unassignedItems.isEmpty()) {
            unassignedArea.setText("All section subjects have assigned teachers and all required weekly periods are scheduled!");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String item : report.unassignedItems) {
                sb.append(" - ").append(item).append("\n");
            }
            unassignedArea.setText(sb.toString());
        }
    }

    private static class WorkloadTableModel extends AbstractTableModel {
        private final String[] cols = {
                "ID", "Teacher Name", "Department", "Total/Wk", "Week B",
                "Avg/Wk", "Peak/Max Day", "Periods Per Standard"
        };
        private List<ReportGenerator.TeacherWorkloadRow> rows = new ArrayList<>();

        void setRows(List<ReportGenerator.TeacherWorkloadRow> rows) {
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
            ReportGenerator.TeacherWorkloadRow row = rows.get(r);
            return switch (c) {
                case 0 -> row.teacherId;
                case 1 -> row.teacherName;
                case 2 -> row.department;
                case 3 -> row.weekAHours;
                case 4 -> row.weekBHours;
                case 5 -> String.format("%.1f", row.averageWeeklyHours);
                case 6 -> row.peakDailyHours + " / " + row.maxDailyAllowed;
                case 7 -> row.standardBreakdown;
                default -> "";
            };
        }
    }
}
