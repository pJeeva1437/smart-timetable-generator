package com.timetable.ui;

import com.timetable.exceptions.ClassClashException;
import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.exceptions.TeacherUnavailableException;
import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Slot;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableChange;
import com.timetable.model.TimetableConfig;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.util.ScheduleHelper;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * STEP 5 - VIEW & ADJUST
 * - Class-wise timetable: dropdown -> weekly grid with Subject, Teacher name, and Period times;
 *   manual swap of two periods with availability/clash validation + Stack UNDO.
 * - Teacher-wise timetable: dropdown -> weekly grid showing STANDARD AND SECTION + Subject + time,
 *   free periods highlighted distinctly, and summary table below (Standard/Section -> Subject -> Periods/Wk).
 */
public class ViewAdjustPanel extends JPanel {
    private final DataStore dataStore;
    private final TimetableEditor editor;
    private final Runnable onDataChanged;

    // Class-wise components
    private final JComboBox<String> classCombo = new JComboBox<>();
    private final ClassGridModel classGridModel;
    private final JTable classGridTable;
    private final JButton swapModeBtn = UiTheme.secondaryButton("Select & Swap Two Slots");
    private final JButton undoBtn = UiTheme.secondaryButton("Undo (0)");
    private final JLabel swapStatusLabel = new JLabel("Tip: Click 'Select & Swap Two Slots', then click two cells in the Class grid.");
    private int pendingSwapDay = -1;
    private int pendingSwapPeriod = -1;
    private boolean swapModeActive = false;

    // Teacher-wise components
    private final JComboBox<String> teacherCombo = new JComboBox<>();
    private final TeacherGridModel teacherGridModel;
    private final JTable teacherGridTable;
    private final TeacherSummaryModel teacherSummaryModel;
    private final JTable teacherSummaryTable;

    public ViewAdjustPanel(DataStore dataStore, TimetableEditor editor, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.onDataChanged = onDataChanged;

        this.classGridModel = new ClassGridModel();
        this.classGridTable = new JTable(classGridModel);
        this.teacherGridModel = new TeacherGridModel();
        this.teacherGridTable = new JTable(teacherGridModel);
        this.teacherSummaryModel = new TeacherSummaryModel();
        this.teacherSummaryTable = new JTable(teacherSummaryModel);

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JTabbedPane subTabs = new JTabbedPane();
        subTabs.setFont(UiTheme.FONT_BOLD);
        subTabs.addTab("Class-wise Timetable (Swap & Undo)", buildClassView());
        subTabs.addTab("Teacher-wise Timetable & Summary", buildTeacherView());
        add(subTabs, BorderLayout.CENTER);
    }

    private JPanel buildClassView() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(UiTheme.BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(UiTheme.BG_CARD);
        toolbar.add(new JLabel("Class / Standard:"));
        classCombo.setPreferredSize(new Dimension(280, 28));
        toolbar.add(classCombo);
        toolbar.add(swapModeBtn);
        toolbar.add(undoBtn);

        UiTheme.styleTable(classGridTable, 64);
        classGridTable.setCellSelectionEnabled(true);
        classGridTable.setDefaultRenderer(Object.class, new ClassSlotRenderer());

        JPanel bottomBar = new JPanel(new BorderLayout(8, 4));
        bottomBar.setBackground(UiTheme.BG_CARD);
        swapStatusLabel.setFont(UiTheme.FONT_REGULAR);

        JPanel legend = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        legend.setBackground(UiTheme.BG_CARD);
        legend.add(chip("KEY", UiTheme.CELL_KEY_CORE));
        legend.add(chip("Normal", UiTheme.CELL_CORE));
        legend.add(chip("Lab (2x)", UiTheme.CELL_LAB));
        legend.add(chip("Break/Lunch", UiTheme.CELL_BREAK));

        bottomBar.add(swapStatusLabel, BorderLayout.CENTER);
        bottomBar.add(legend, BorderLayout.EAST);

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(classGridTable), BorderLayout.CENTER);
        panel.add(bottomBar, BorderLayout.SOUTH);

        classCombo.addActionListener(e -> {
            resetPendingSwap();
            classGridModel.fireTableStructureChanged();
        });

        swapModeBtn.addActionListener(e -> {
            swapModeActive = !swapModeActive;
            pendingSwapDay = -1;
            pendingSwapPeriod = -1;
            swapModeBtn.setText(swapModeActive ? "Cancel Swap Mode" : "Select & Swap Two Slots");
            swapStatusLabel.setText(swapModeActive
                    ? "SWAP MODE: Click first period in the Class grid."
                    : "Tip: Click 'Select & Swap Two Slots', then click two cells in the Class grid.");
            classGridTable.repaint();
        });

        undoBtn.addActionListener(e -> performUndo());

        classGridTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!swapModeActive) {
                    return;
                }
                int r = classGridTable.rowAtPoint(e.getPoint());
                int c = classGridTable.columnAtPoint(e.getPoint());
                if (r < 0 || c <= 0) {
                    return;
                }
                handleSwapClick(r, c - 1);
            }
        });

        return panel;
    }

    private JPanel buildTeacherView() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(UiTheme.BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(UiTheme.BG_CARD);
        toolbar.add(new JLabel("Teacher:"));
        teacherCombo.setPreferredSize(new Dimension(280, 28));
        toolbar.add(teacherCombo);
        toolbar.add(chip("Teaching", UiTheme.CELL_KEY_CORE));
        toolbar.add(chip("Free Period", UiTheme.CELL_FREE_TEACHER));
        toolbar.add(chip("Not Available", UiTheme.CELL_UNAVAIL));
        toolbar.add(chip("Break/Lunch", UiTheme.CELL_BREAK));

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
                } else if (text.equals("NOT AVAILABLE")) {
                    c.setBackground(UiTheme.CELL_UNAVAIL);
                    c.setForeground(new Color(153, 27, 27));
                    setFont(UiTheme.FONT_SMALL);
                    setText("<html><center><b>NOT AVAILABLE</b></center></html>");
                } else if (text.equals("FREE")) {
                    c.setBackground(UiTheme.CELL_FREE_TEACHER);
                    c.setForeground(new Color(22, 101, 52));
                    setFont(UiTheme.FONT_BOLD);
                    setText("FREE");
                } else {
                    c.setBackground(UiTheme.CELL_KEY_CORE);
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

        UiTheme.styleTable(teacherSummaryTable, 24);
        JPanel summaryCard = new JPanel(new BorderLayout());
        summaryCard.setBackground(UiTheme.BG_CARD);
        summaryCard.setBorder(UiTheme.cardBorder("Standards & Subjects Handled (Summary)"));
        summaryCard.add(new JScrollPane(teacherSummaryTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(teacherGridTable), summaryCard);
        split.setResizeWeight(0.68);

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);

        teacherCombo.addActionListener(e -> refreshTeacherView());
        return panel;
    }

    private JLabel chip(String text, Color color) {
        JLabel lbl = new JLabel(" " + text + " ");
        lbl.setOpaque(true);
        lbl.setBackground(color);
        lbl.setFont(UiTheme.FONT_SMALL);
        lbl.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT));
        return lbl;
    }

    private void handleSwapClick(int dayIdx, int periodIdx) {
        ClassSection cls = getSelectedClass();
        if (cls == null) {
            return;
        }
        if (pendingSwapDay == -1) {
            pendingSwapDay = dayIdx;
            pendingSwapPeriod = periodIdx;
            swapStatusLabel.setText("First slot selected: " + Day.values()[dayIdx].getShortName()
                    + " " + dataStore.getConfig().getSlotShortName(periodIdx) + ". Click second slot.");
            classGridTable.repaint();
        } else {
            try {
                editor.swapSlots(dataStore, cls, pendingSwapDay, pendingSwapPeriod, dayIdx, periodIdx);
                swapStatusLabel.setText("Swapped " + Day.values()[pendingSwapDay].getShortName()
                        + " " + dataStore.getConfig().getSlotShortName(pendingSwapPeriod)
                        + " <-> " + Day.values()[dayIdx].getShortName()
                        + " " + dataStore.getConfig().getSlotShortName(periodIdx)
                        + " in " + cls.getStandardLabel() + ".");
                onDataChanged.run();
            } catch (ClassClashException | TeacherUnavailableException | TeacherClashException | OverloadedTeacherException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(),
                        "Swap Validation Error (" + ex.getClass().getSimpleName() + ")",
                        JOptionPane.ERROR_MESSAGE);
                swapStatusLabel.setText("Swap rejected: " + ex.getMessage());
            } finally {
                resetPendingSwap();
                refreshGridsOnly();
            }
        }
    }

    private void resetPendingSwap() {
        swapModeActive = false;
        pendingSwapDay = -1;
        pendingSwapPeriod = -1;
        swapModeBtn.setText("Select & Swap Two Slots");
    }

    private void performUndo() {
        TimetableChange undone = editor.undoLastEdit(dataStore);
        if (undone != null) {
            swapStatusLabel.setText("Undid: " + undone.getDescription());
            refreshGridsOnly();
            onDataChanged.run();
        } else {
            swapStatusLabel.setText("Nothing to undo.");
        }
    }

    public final void refresh() {
        int prevCls = classCombo.getSelectedIndex();
        classCombo.removeAllItems();
        for (ClassSection c : dataStore.getClassesArray()) {
            classCombo.addItem(c.getStandardLabel() + " (" + c.getId() + ")");
        }
        if (prevCls >= 0 && prevCls < classCombo.getItemCount()) {
            classCombo.setSelectedIndex(prevCls);
        }

        int prevTeacher = teacherCombo.getSelectedIndex();
        teacherCombo.removeAllItems();
        for (Teacher t : dataStore.getTeachersArray()) {
            teacherCombo.addItem(t.getId() + " - " + t.getName());
        }
        if (prevTeacher >= 0 && prevTeacher < teacherCombo.getItemCount()) {
            teacherCombo.setSelectedIndex(prevTeacher);
        }
        refreshGridsOnly();
    }

    public void refreshGridsOnly() {
        undoBtn.setText("Undo (" + editor.getUndoCount() + ")");
        undoBtn.setEnabled(editor.canUndo());
        classGridModel.fireTableStructureChanged();
        refreshTeacherView();
    }

    private void refreshTeacherView() {
        teacherGridModel.fireTableStructureChanged();
        Teacher t = getSelectedTeacher();
        teacherSummaryModel.setRows(ScheduleHelper.buildTeacherSummary(dataStore, t));
    }

    private ClassSection getSelectedClass() {
        int idx = classCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getClasses().size()) {
            return null;
        }
        return dataStore.getClasses().get(idx);
    }

    private Teacher getSelectedTeacher() {
        int idx = teacherCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getTeachers().size()) {
            return null;
        }
        return dataStore.getTeachers().get(idx);
    }

    private class ClassGridModel extends AbstractTableModel {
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
            return col == 0 ? "Day / Time" : dataStore.getConfig().getPeriodHeader(col - 1);
        }

        @Override
        public Object getValueAt(int row, int col) {
            Day day = Day.activeDays(dataStore.getConfig().getWorkingDays())[row];
            if (col == 0) {
                return day.getDisplayName();
            }
            ClassSection cls = getSelectedClass();
            if (cls == null) {
                return "";
            }
            Slot[][] grid = cls.getTimetableGrid();
            if (grid == null || row >= grid.length || (col - 1) >= grid[row].length) {
                return "";
            }
            return grid[row][col - 1];
        }
    }

    private class ClassSlotRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int col) {
            Component c = super.getTableCellRendererComponent(table, value, false, false, row, col);
            setHorizontalAlignment(CENTER);
            if (col == 0) {
                c.setBackground(new Color(236, 241, 248));
                c.setForeground(UiTheme.TEXT_DARK);
                setFont(UiTheme.FONT_BOLD);
                setText(value != null ? value.toString() : "");
                return c;
            }
            if (!(value instanceof Slot slot)) {
                c.setBackground(UiTheme.CELL_FREE);
                setText("");
                return c;
            }

            TimetableConfig cfg = dataStore.getConfig();
            int slotIdx = col - 1;
            String timeRange = cfg.getSlotTimeRange(slotIdx);

            if (swapModeActive && row == pendingSwapDay && slotIdx == pendingSwapPeriod) {
                c.setBackground(new Color(147, 197, 253));
            } else if (slot.isBreakOrLunch()) {
                c.setBackground(UiTheme.CELL_BREAK);
            } else if (!slot.isOccupiedTeachingSlot()) {
                c.setBackground(UiTheme.CELL_FREE);
            } else if (slot.getLabPart() > 0 || slot.getSubjectType() == SubjectType.LAB) {
                c.setBackground(UiTheme.CELL_LAB);
            } else if (slot.isKeySubject()) {
                c.setBackground(UiTheme.CELL_KEY_CORE);
            } else {
                c.setBackground(UiTheme.CELL_CORE);
            }

            c.setForeground(UiTheme.TEXT_DARK);
            setFont(UiTheme.FONT_SMALL);
            if (slot.isBreakOrLunch()) {
                setText("<html><center><b>" + cfg.getSlotShortName(slotIdx) + "</b><br>" + timeRange + "</center></html>");
            } else if (slot.isOccupiedTeachingSlot()) {
                String lab = slot.getLabPart() > 0 ? " [Lab " + slot.getLabPart() + "/2]" : "";
                String teacherLabel = !slot.getTeacherName().isBlank() ? slot.getTeacherName() : slot.getTeacherId();
                String subjLabel = !slot.getSubjectName().isBlank()
                        ? (!slot.getSubjectCode().isBlank()
                            ? slot.getSubjectName() + " (" + slot.getSubjectCode() + ")"
                            : slot.getSubjectName())
                        : slot.getSubjectCode();
                setText("<html><center><b>" + subjLabel + lab + "</b><br>"
                        + teacherLabel + "<br><span style='color:#475569'>" + timeRange + "</span></center></html>");
            } else {
                setText("<html><center><b>FREE</b><br><span style='color:#64748b'>" + timeRange + "</span></center></html>");
            }
            return c;
        }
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
            return col == 0 ? "Day / Time" : dataStore.getConfig().getPeriodHeader(col - 1);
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
            String[][] grid = ScheduleHelper.buildTeacherScheduleGrid(dataStore, t);
            return grid[row][col - 1];
        }
    }

    private static class TeacherSummaryModel extends AbstractTableModel {
        private final String[] cols = {"Standard / Section", "Class ID", "Level", "Subject", "Periods / Week"};
        private List<ScheduleHelper.TeacherSummaryRow> rows = new ArrayList<>();

        void setRows(List<ScheduleHelper.TeacherSummaryRow> rows) {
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
            ScheduleHelper.TeacherSummaryRow row = rows.get(r);
            return switch (c) {
                case 0 -> row.standardLabel;
                case 1 -> row.classId;
                case 2 -> row.levelName;
                case 3 -> row.subjectName + " (" + row.subjectCode + ")";
                case 4 -> row.periodsPerWeek;
                default -> "";
            };
        }
    }
}
