package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Department;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Teacher Management Panel:
 * - Add/edit/delete teachers with department and max periods/day
 * - Multi-select teachable subjects
 * - Multi-select Standards & Sections taught with Subject & Periods/Week per combination
 * - Interactive 2D unavailability grid with real time headers
 */
public class TeachersPanel extends JPanel {
    private static class StandardAssignRow {
        boolean assigned;
        final Section section;
        String subjectCode;
        int periodsPerWeek;

        StandardAssignRow(boolean assigned, Section section, String subjectCode, int periodsPerWeek) {
            this.assigned = assigned;
            this.section = section;
            this.subjectCode = subjectCode;
            this.periodsPerWeek = periodsPerWeek;
        }
    }

    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final TeacherTableModel tableModel;
    private final JTable teacherTable;

    private final JTextField idField = new JTextField(10);
    private final JTextField nameField = new JTextField(18);
    private final JComboBox<Department> deptCombo = new JComboBox<>(Department.values());
    private final JTextField maxPerDayField = new JTextField("5", 6);
    private final JPanel subjectsCheckPanel = new JPanel(new GridLayout(0, 3, 6, 4));
    private final List<JCheckBox> subjectCheckBoxes = new ArrayList<>();

    // Multi-select Standards & Sections + Subject + Periods/Week editor
    private final List<StandardAssignRow> standardRows = new ArrayList<>();
    private final StandardAssignModel standardAssignModel;
    private final JTable standardAssignTable;
    private final JComboBox<String> gridSubjectEditorCombo = new JComboBox<>();

    // 2D unavailability editor grid
    private boolean[][] editingUnavailable = new boolean[Teacher.MAX_DAYS][Teacher.MAX_PERIODS];
    private final UnavailabilityTableModel unavailModel;
    private final JTable unavailTable;

    public TeachersPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.tableModel = new TeacherTableModel();
        this.teacherTable = new JTable(tableModel);
        this.standardAssignModel = new StandardAssignModel();
        this.standardAssignTable = new JTable(standardAssignModel);
        this.unavailModel = new UnavailabilityTableModel();
        this.unavailTable = new JTable(unavailModel);

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        UiTheme.styleTable(teacherTable, 26);
        teacherTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        teacherTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedTeacher();
            }
        });

        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
        leftPanel.setBackground(UiTheme.BG_CARD);
        leftPanel.setBorder(UiTheme.cardBorder("Faculty Directory"));
        leftPanel.add(new JScrollPane(teacherTable), BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Add / Edit Teacher & Standard Assignments"));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.BG_CARD);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addFormRow(form, gc, row++, "Teacher ID:", idField);
        addFormRow(form, gc, row++, "Full Name:", nameField);
        addFormRow(form, gc, row++, "Department:", deptCombo);
        addFormRow(form, gc, row++, "Max Periods / Day:", maxPerDayField);

        gc.gridx = 0;
        gc.gridy = row++;
        gc.gridwidth = 2;
        JLabel subjLabel = new JLabel("Subjects Can Teach:");
        subjLabel.setFont(UiTheme.FONT_BOLD);
        form.add(subjLabel, gc);

        subjectsCheckPanel.setBackground(UiTheme.BG_CARD);
        JScrollPane subjScroll = new JScrollPane(subjectsCheckPanel);
        subjScroll.setPreferredSize(new Dimension(420, 90));
        gc.gridy = row++;
        gc.weightx = 1.0;
        form.add(subjScroll, gc);

        gc.gridy = row++;
        JLabel stdLabel = new JLabel("Standards & Sections Taught (check to assign, choose Subject & Periods/Week):");
        stdLabel.setFont(UiTheme.FONT_BOLD);
        form.add(stdLabel, gc);

        UiTheme.styleTable(standardAssignTable, 24);
        standardAssignTable.getColumnModel().getColumn(2).setCellEditor(new DefaultCellEditor(gridSubjectEditorCombo));
        JScrollPane stdScroll = new JScrollPane(standardAssignTable);
        stdScroll.setPreferredSize(new Dimension(420, 145));
        gc.gridy = row++;
        gc.weighty = 0.55;
        gc.fill = GridBagConstraints.BOTH;
        form.add(stdScroll, gc);

        gc.weighty = 0.0;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.gridy = row++;
        JLabel unavailLabel = new JLabel("Unavailable Slots (click teaching slots to toggle Red = Unavailable):");
        unavailLabel.setFont(UiTheme.FONT_BOLD);
        form.add(unavailLabel, gc);

        UiTheme.styleTable(unavailTable, 24);
        unavailTable.setCellSelectionEnabled(true);
        unavailTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int r, int c) {
                Component comp = super.getTableCellRendererComponent(table, value, false, false, r, c);
                setHorizontalAlignment(CENTER);
                if (c == 0) {
                    comp.setBackground(new Color(236, 241, 248));
                    comp.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                } else if (dataStore.getConfig().isBreakOrLunch(c - 1)) {
                    comp.setBackground(UiTheme.CELL_BREAK);
                    comp.setForeground(UiTheme.TEXT_MUTED);
                    setFont(UiTheme.FONT_SMALL);
                } else {
                    boolean unavail = editingUnavailable[r][c - 1];
                    comp.setBackground(unavail ? new Color(254, 202, 202) : new Color(220, 252, 231));
                    comp.setForeground(unavail ? new Color(153, 27, 27) : new Color(22, 101, 52));
                    setFont(UiTheme.FONT_SMALL);
                }
                return comp;
            }
        });
        unavailTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int r = unavailTable.rowAtPoint(e.getPoint());
                int c = unavailTable.columnAtPoint(e.getPoint());
                if (r >= 0 && c > 0 && !dataStore.getConfig().isBreakOrLunch(c - 1)) {
                    editingUnavailable[r][c - 1] = !editingUnavailable[r][c - 1];
                    unavailModel.fireTableCellUpdated(r, c);
                }
            }
        });

        JScrollPane unavailScroll = new JScrollPane(unavailTable);
        unavailScroll.setPreferredSize(new Dimension(420, 155));
        gc.gridy = row++;
        gc.weighty = 0.45;
        gc.fill = GridBagConstraints.BOTH;
        form.add(unavailScroll, gc);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setBackground(UiTheme.BG_CARD);
        JButton clearBtn = UiTheme.secondaryButton("New / Clear");
        JButton saveBtn = UiTheme.primaryButton("Save Teacher");
        JButton deleteBtn = UiTheme.dangerButton("Delete");

        clearBtn.addActionListener(e -> clearForm());
        saveBtn.addActionListener(e -> saveTeacher());
        deleteBtn.addActionListener(e -> deleteTeacher());

        btnRow.add(clearBtn);
        btnRow.add(deleteBtn);
        btnRow.add(saveBtn);

        rightPanel.add(form, BorderLayout.CENTER);
        rightPanel.add(btnRow, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setResizeWeight(0.45);
        add(split, BorderLayout.CENTER);
    }

    private void addFormRow(JPanel form, GridBagConstraints gc, int row, String label, Component comp) {
        gc.gridwidth = 1;
        gc.weightx = 0.0;
        gc.gridx = 0;
        gc.gridy = row;
        JLabel lbl = new JLabel(label);
        lbl.setFont(UiTheme.FONT_BOLD);
        form.add(lbl, gc);

        gc.gridx = 1;
        gc.weightx = 1.0;
        form.add(comp, gc);
    }

    public final void refresh() {
        rebuildSubjectCheckboxes();
        rebuildSubjectDropdown();
        rebuildStandardRows(idField.getText().trim().toUpperCase());
        tableModel.fireTableDataChanged();
        unavailModel.fireTableStructureChanged();
    }

    private void rebuildSubjectCheckboxes() {
        subjectsCheckPanel.removeAll();
        subjectCheckBoxes.clear();
        for (Subject s : dataStore.getSubjectsArray()) {
            JCheckBox cb = new JCheckBox(s.getCode() + " - " + s.getName());
            cb.setActionCommand(s.getCode());
            cb.setBackground(UiTheme.BG_CARD);
            cb.setFont(UiTheme.FONT_SMALL);
            subjectCheckBoxes.add(cb);
            subjectsCheckPanel.add(cb);
        }
        subjectsCheckPanel.revalidate();
        subjectsCheckPanel.repaint();
    }

    private void rebuildSubjectDropdown() {
        gridSubjectEditorCombo.removeAllItems();
        for (Subject s : dataStore.getSubjectsArray()) {
            gridSubjectEditorCombo.addItem(s.getCode());
        }
    }

    private void rebuildStandardRows(String teacherId) {
        standardRows.clear();
        Subject[] allSubjects = dataStore.getSubjectsArray();
        String defaultCode = allSubjects.length > 0 ? allSubjects[0].getCode() : "";
        int defaultPeriods = allSubjects.length > 0 ? allSubjects[0].getPeriodsPerWeek() : 4;

        for (Section sec : dataStore.getSectionsArray()) {
            boolean foundForTeacher = false;
            for (Map.Entry<String, String> entry : sec.getSubjectTeacherMap().entrySet()) {
                if (!teacherId.isBlank() && teacherId.equalsIgnoreCase(entry.getValue())) {
                    Subject sub = dataStore.findSubjectByCode(entry.getKey());
                    int hrs = sub != null ? sec.getRequiredPeriods(sub) : 4;
                    standardRows.add(new StandardAssignRow(true, sec, entry.getKey(), hrs));
                    foundForTeacher = true;
                }
            }
            if (!foundForTeacher) {
                // Show unassigned / available section option for multi-select
                String firstSub = sec.getSubjectCodeArray().length > 0 ? sec.getSubjectCodeArray()[0] : defaultCode;
                Subject sub = dataStore.findSubjectByCode(firstSub);
                int hrs = sub != null ? sec.getRequiredPeriods(sub) : defaultPeriods;
                standardRows.add(new StandardAssignRow(false, sec, firstSub, hrs));
            }
        }
        standardAssignModel.fireTableDataChanged();
    }

    private void loadSelectedTeacher() {
        int row = teacherTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getTeachers().size()) {
            return;
        }
        Teacher t = dataStore.getTeachers().get(row);
        idField.setText(t.getId());
        nameField.setText(t.getName());
        deptCombo.setSelectedItem(t.getDepartment());
        maxPerDayField.setText(String.valueOf(t.getMaxPeriodsPerDay()));
        for (JCheckBox cb : subjectCheckBoxes) {
            cb.setSelected(t.canTeach(cb.getActionCommand()));
        }
        editingUnavailable = t.getUnavailableSlots();
        rebuildStandardRows(t.getId());
        unavailModel.fireTableDataChanged();
    }

    private void clearForm() {
        teacherTable.clearSelection();
        idField.setText("");
        nameField.setText("");
        deptCombo.setSelectedIndex(0);
        maxPerDayField.setText("5");
        for (JCheckBox cb : subjectCheckBoxes) {
            cb.setSelected(false);
        }
        editingUnavailable = new boolean[Teacher.MAX_DAYS][Teacher.MAX_PERIODS];
        rebuildStandardRows("");
        unavailModel.fireTableDataChanged();
    }

    private void saveTeacher() {
        if (standardAssignTable.isEditing() && standardAssignTable.getCellEditor() != null) {
            standardAssignTable.getCellEditor().stopCellEditing();
        }
        String id = idField.getText().trim().toUpperCase();
        String name = nameField.getText().trim();
        if (id.isBlank() || name.isBlank()) {
            JOptionPane.showMessageDialog(this, "Teacher ID and Name are required.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int maxPerDay;
        try {
            maxPerDay = Integer.parseInt(maxPerDayField.getText().trim());
            if (maxPerDay < 1 || maxPerDay > 10) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Max Periods/Day must be an integer between 1 and 10.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }

        List<String> selectedSubjects = new ArrayList<>();
        for (JCheckBox cb : subjectCheckBoxes) {
            if (cb.isSelected()) {
                selectedSubjects.add(cb.getActionCommand());
            }
        }
        // Ensure any subject assigned in standardRows is also included in teachableSubjects
        for (StandardAssignRow r : standardRows) {
            if (r.assigned && r.subjectCode != null && !r.subjectCode.isBlank()
                    && !selectedSubjects.contains(r.subjectCode)) {
                selectedSubjects.add(r.subjectCode);
            }
        }

        Teacher teacher = new Teacher(id, name, (Department) deptCombo.getSelectedItem(), maxPerDay, selectedSubjects);
        teacher.setUnavailableSlots(editingUnavailable);
        dataStore.addOrUpdateTeacher(teacher);

        // Apply Standards & Sections assignments for this teacher
        for (Section sec : dataStore.getSectionsArray()) {
            // Clear existing assignments owned by this teacher that were unchecked
            Map<String, String> existing = new LinkedHashMap<>(sec.getSubjectTeacherMap());
            for (Map.Entry<String, String> e : existing.entrySet()) {
                if (id.equalsIgnoreCase(e.getValue())) {
                    boolean stillChecked = false;
                    for (StandardAssignRow r : standardRows) {
                        if (r.assigned && r.section.getId().equalsIgnoreCase(sec.getId())
                                && r.subjectCode.equalsIgnoreCase(e.getKey())) {
                            stillChecked = true;
                            break;
                        }
                    }
                    if (!stillChecked) {
                        sec.assignSubject(e.getKey(), ""); // Unassign teacher while keeping subject in section
                    }
                }
            }
        }
        for (StandardAssignRow r : standardRows) {
            if (r.assigned && r.subjectCode != null && !r.subjectCode.isBlank()) {
                r.section.assignSubject(r.subjectCode, id, Math.max(1, r.periodsPerWeek));
            }
        }

        refresh();
        onDataChanged.run();
    }

    private void deleteTeacher() {
        String id = idField.getText().trim().toUpperCase();
        if (id.isBlank()) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete teacher " + id + "? Section assignments referencing this teacher will become unassigned.",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            dataStore.removeTeacher(id);
            clearForm();
            refresh();
            onDataChanged.run();
        }
    }

    private class TeacherTableModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Name", "Department", "Max/Day", "Subjects", "Standards Taught", "Unavail"};

        @Override
        public int getRowCount() {
            return dataStore.getTeachers().size();
        }

        @Override
        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int column) {
            return cols[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            Teacher t = dataStore.getTeachers().get(rowIndex);
            return switch (columnIndex) {
                case 0 -> t.getId();
                case 1 -> t.getName();
                case 2 -> t.getDepartment().getDisplayName();
                case 3 -> t.getMaxPeriodsPerDay();
                case 4 -> String.join(", ", t.getTeachableSubjectsArray());
                case 5 -> summarizeStandards(t.getId());
                case 6 -> countUnavailable(t);
                default -> "";
            };
        }

        private String summarizeStandards(String teacherId) {
            List<String> stds = new ArrayList<>();
            for (Section sec : dataStore.getSectionsArray()) {
                for (String tid : sec.getSubjectTeacherMap().values()) {
                    if (teacherId.equalsIgnoreCase(tid)) {
                        if (!stds.contains(sec.getStandardLabel())) {
                            stds.add(sec.getStandardLabel());
                        }
                        break;
                    }
                }
            }
            return stds.isEmpty() ? "-" : String.join(", ", stds);
        }

        private int countUnavailable(Teacher t) {
            TimetableConfig cfg = dataStore.getConfig();
            int count = 0;
            for (int d = 0; d < cfg.getWorkingDays(); d++) {
                for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                    if (!cfg.isBreakOrLunch(p) && t.isUnavailable(d, p)) {
                        count++;
                    }
                }
            }
            return count;
        }
    }

    private class StandardAssignModel extends AbstractTableModel {
        private final String[] cols = {"Teach?", "Standard / Section", "Subject", "Periods/Wk"};

        @Override
        public int getRowCount() {
            return standardRows.size();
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
        public Class<?> getColumnClass(int col) {
            return switch (col) {
                case 0 -> Boolean.class;
                case 3 -> Integer.class;
                default -> String.class;
            };
        }

        @Override
        public boolean isCellEditable(int row, int col) {
            return col == 0 || col == 2 || col == 3;
        }

        @Override
        public Object getValueAt(int row, int col) {
            StandardAssignRow r = standardRows.get(row);
            return switch (col) {
                case 0 -> r.assigned;
                case 1 -> r.section.getDisplayName();
                case 2 -> r.subjectCode;
                case 3 -> r.periodsPerWeek;
                default -> "";
            };
        }

        @Override
        public void setValueAt(Object value, int row, int col) {
            StandardAssignRow r = standardRows.get(row);
            switch (col) {
                case 0 -> r.assigned = Boolean.TRUE.equals(value);
                case 2 -> {
                    r.subjectCode = value != null ? value.toString() : "";
                    Subject s = dataStore.findSubjectByCode(r.subjectCode);
                    if (s != null) {
                        r.periodsPerWeek = r.section.getRequiredPeriods(s);
                    }
                }
                case 3 -> {
                    if (value instanceof Number n) {
                        r.periodsPerWeek = Math.max(1, Math.min(12, n.intValue()));
                    } else if (value != null) {
                        try {
                            r.periodsPerWeek = Math.max(1, Math.min(12, Integer.parseInt(value.toString().trim())));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                default -> { }
            }
            fireTableRowsUpdated(row, row);
        }
    }

    private class UnavailabilityTableModel extends AbstractTableModel {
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
                return "Day";
            }
            TimetableConfig cfg = dataStore.getConfig();
            return cfg.getSlotShortName(col - 1) + " " + cfg.getSlotStartTime(col - 1);
        }

        @Override
        public Object getValueAt(int row, int col) {
            if (col == 0) {
                return Day.values()[row].getShortName();
            }
            if (dataStore.getConfig().isBreakOrLunch(col - 1)) {
                return dataStore.getConfig().getSlotShortName(col - 1);
            }
            return editingUnavailable[row][col - 1] ? "X" : "OK";
        }
    }
}
