package com.timetable.ui;

import com.timetable.exceptions.SubjectValidationException;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TeacherSubject;
import com.timetable.model.TimetableConfig;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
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
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * STEP 1 - TEACHERS & AVAILABILITY
 * - Add/edit/delete teachers with ID, name, subjects they can teach, max periods/day
 * - Clickable 2D AVAILABILITY GRID (days Mon-Sat x periods with times)
 * - Quick actions: "Mark whole day unavailable", "Mark period unavailable for all days", "All available"
 * - Shows total available slots count
 */
public class TeachersPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final TeacherTableModel tableModel;
    private final JTable teacherTable;

    private final JTextField idField = new JTextField(10);
    private final JTextField nameField = new JTextField(18);
    private final JTextField maxPerDayField = new JTextField("5", 6);
    private final JPanel subjectsCheckPanel = new JPanel(new GridLayout(0, 3, 6, 4));
    private final List<JCheckBox> subjectCheckBoxes = new ArrayList<>();

    private final JTextField subjectNameField = new JTextField(14);
    private final JTextField subjectIdField = new JTextField(8);
    private final List<TeacherSubject> editingTeacherSubjects = new ArrayList<>();
    private final TeacherSubjectTableModel teacherSubjectModel;
    private final JTable teacherSubjectTable;

    // 2D Availability grid: true = Available, false = Not available
    private boolean[][] editingAvailable = new boolean[Teacher.MAX_DAYS][Teacher.MAX_PERIODS];
    private final AvailabilityTableModel availModel;
    private final JTable availTable;
    private final JLabel availCountLabel = new JLabel();

    public TeachersPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.tableModel = new TeacherTableModel();
        this.teacherTable = new JTable(tableModel);
        this.teacherSubjectModel = new TeacherSubjectTableModel();
        this.teacherSubjectTable = new JTable(teacherSubjectModel);
        this.availModel = new AvailabilityTableModel();
        this.availTable = new JTable(availModel);

        resetEditingAvailableAllTrue();

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void resetEditingAvailableAllTrue() {
        for (int d = 0; d < Teacher.MAX_DAYS; d++) {
            Arrays.fill(editingAvailable[d], true);
        }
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
        leftPanel.setBorder(UiTheme.cardBorder("Step 1: Teachers List"));
        leftPanel.add(new JScrollPane(teacherTable), BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Teacher Details & Clickable Availability Grid"));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.BG_CARD);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addFormRow(form, gc, row++, "Teacher ID:", idField);
        addFormRow(form, gc, row++, "Teacher Name:", nameField);
        addFormRow(form, gc, row++, "Max Periods / Day:", maxPerDayField);

        gc.gridx = 0;
        gc.gridy = row++;
        gc.gridwidth = 2;
        JLabel subjLabel = new JLabel("Subjects Can Teach:");
        subjLabel.setFont(UiTheme.FONT_BOLD);
        form.add(subjLabel, gc);

        subjectsCheckPanel.setBackground(UiTheme.BG_CARD);
        JScrollPane subjScroll = new JScrollPane(subjectsCheckPanel);
        subjScroll.setPreferredSize(new Dimension(440, 74));
        gc.gridy = row++;
        gc.weightx = 1.0;
        form.add(subjScroll, gc);

        JPanel addSubjRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        addSubjRow.setBackground(UiTheme.BG_CARD);
        JLabel sNameLbl = new JLabel("Subject Name:");
        sNameLbl.setFont(UiTheme.FONT_BOLD);
        JLabel sIdLbl = new JLabel("Subject ID:");
        sIdLbl.setFont(UiTheme.FONT_BOLD);
        JButton addSubjBtn = UiTheme.primaryButton("Add Subject");
        addSubjBtn.addActionListener(e -> addSubjectToTeacher());
        addSubjRow.add(sNameLbl);
        addSubjRow.add(subjectNameField);
        addSubjRow.add(sIdLbl);
        addSubjRow.add(subjectIdField);
        addSubjRow.add(addSubjBtn);
        gc.gridy = row++;
        form.add(addSubjRow, gc);

        UiTheme.styleTable(teacherSubjectTable, 22);
        teacherSubjectTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane teacherSubjTableScroll = new JScrollPane(teacherSubjectTable);
        teacherSubjTableScroll.setPreferredSize(new Dimension(400, 78));
        JButton removeSubjBtn = UiTheme.dangerButton("Remove");
        removeSubjBtn.addActionListener(e -> removeSelectedTeacherSubject());
        JPanel teacherSubjSide = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 4));
        teacherSubjSide.setBackground(UiTheme.BG_CARD);
        teacherSubjSide.add(removeSubjBtn);

        JPanel teacherSubjPanel = new JPanel(new BorderLayout(6, 4));
        teacherSubjPanel.setBackground(UiTheme.BG_CARD);
        teacherSubjPanel.add(teacherSubjTableScroll, BorderLayout.CENTER);
        teacherSubjPanel.add(teacherSubjSide, BorderLayout.EAST);
        gc.gridy = row++;
        form.add(teacherSubjPanel, gc);

        gc.gridy = row++;
        JPanel availHeader = new JPanel(new BorderLayout());
        availHeader.setBackground(UiTheme.BG_CARD);
        JLabel availTitle = new JLabel("Availability Grid (Click cell to toggle Green = Available / Red = Not available):");
        availTitle.setFont(UiTheme.FONT_BOLD);
        availCountLabel.setFont(UiTheme.FONT_BOLD);
        availCountLabel.setForeground(UiTheme.PRIMARY_DARK);
        availHeader.add(availTitle, BorderLayout.NORTH);
        availHeader.add(availCountLabel, BorderLayout.SOUTH);
        form.add(availHeader, gc);

        UiTheme.styleTable(availTable, 28);
        availTable.setCellSelectionEnabled(true);
        availTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        availTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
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
                    boolean avail = editingAvailable[r][c - 1];
                    comp.setBackground(avail ? UiTheme.CELL_FREE_TEACHER : UiTheme.CELL_UNAVAIL);
                    comp.setForeground(avail ? new Color(22, 101, 52) : new Color(153, 27, 27));
                    setFont(UiTheme.FONT_SMALL);
                }
                return comp;
            }
        });
        availTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int r = availTable.rowAtPoint(e.getPoint());
                int c = availTable.columnAtPoint(e.getPoint());
                if (r >= 0 && c > 0 && !dataStore.getConfig().isBreakOrLunch(c - 1)) {
                    editingAvailable[r][c - 1] = !editingAvailable[r][c - 1];
                    availModel.fireTableCellUpdated(r, c);
                    updateAvailCountLabel();
                }
            }
        });

        JScrollPane availScroll = new JScrollPane(availTable);
        availScroll.setPreferredSize(new Dimension(460, 200));
        gc.gridy = row++;
        gc.weighty = 1.0;
        gc.fill = GridBagConstraints.BOTH;
        form.add(availScroll, gc);

        JPanel quickAvailBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        quickAvailBtns.setBackground(UiTheme.BG_CARD);
        JButton wholeDayBtn = UiTheme.secondaryButton("Mark whole day unavailable");
        JButton allDaysPeriodBtn = UiTheme.secondaryButton("Mark period unavailable for all days");
        JButton allAvailBtn = UiTheme.secondaryButton("All available");

        wholeDayBtn.addActionListener(e -> markSelectedDayUnavailable());
        allDaysPeriodBtn.addActionListener(e -> markSelectedPeriodUnavailableAllDays());
        allAvailBtn.addActionListener(e -> {
            resetEditingAvailableAllTrue();
            availModel.fireTableDataChanged();
            updateAvailCountLabel();
        });

        quickAvailBtns.add(wholeDayBtn);
        quickAvailBtns.add(allDaysPeriodBtn);
        quickAvailBtns.add(allAvailBtn);

        gc.gridy = row++;
        gc.weighty = 0.0;
        gc.fill = GridBagConstraints.HORIZONTAL;
        form.add(quickAvailBtns, gc);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setBackground(UiTheme.BG_CARD);
        JButton clearBtn = UiTheme.secondaryButton("New / Clear");
        JButton deleteBtn = UiTheme.dangerButton("Delete");
        JButton saveBtn = UiTheme.primaryButton("Save Teacher");

        clearBtn.addActionListener(e -> clearForm());
        deleteBtn.addActionListener(e -> deleteTeacher());
        saveBtn.addActionListener(e -> saveTeacher());

        btnRow.add(clearBtn);
        btnRow.add(deleteBtn);
        btnRow.add(saveBtn);

        rightPanel.add(form, BorderLayout.CENTER);
        rightPanel.add(btnRow, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setResizeWeight(0.42);
        add(split, BorderLayout.CENTER);
    }

    private void markSelectedDayUnavailable() {
        int r = availTable.getSelectedRow();
        if (r < 0) {
            Day[] days = Day.activeDays(dataStore.getConfig().getWorkingDays());
            Day chosen = (Day) JOptionPane.showInputDialog(this, "Choose day to mark unavailable:",
                    "Mark Whole Day Unavailable", JOptionPane.QUESTION_MESSAGE, null, days, days[0]);
            if (chosen == null) {
                return;
            }
            r = chosen.getIndex();
        }
        for (int p = 0; p < dataStore.getConfig().getPeriodsPerDay(); p++) {
            if (!dataStore.getConfig().isBreakOrLunch(p)) {
                editingAvailable[r][p] = false;
            }
        }
        availModel.fireTableDataChanged();
        updateAvailCountLabel();
    }

    private void markSelectedPeriodUnavailableAllDays() {
        int c = availTable.getSelectedColumn();
        int periodIdx = c - 1;
        TimetableConfig cfg = dataStore.getConfig();
        if (c <= 0 || cfg.isBreakOrLunch(periodIdx)) {
            List<String> teachingHeaders = new ArrayList<>();
            List<Integer> teachingIndices = new ArrayList<>();
            for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                if (!cfg.isBreakOrLunch(p)) {
                    teachingHeaders.add(cfg.getPeriodHeader(p));
                    teachingIndices.add(p);
                }
            }
            String chosen = (String) JOptionPane.showInputDialog(this,
                    "Choose period to mark unavailable for all days:",
                    "Mark Period Unavailable", JOptionPane.QUESTION_MESSAGE, null,
                    teachingHeaders.toArray(new String[0]), teachingHeaders.get(0));
            if (chosen == null) {
                return;
            }
            periodIdx = teachingIndices.get(teachingHeaders.indexOf(chosen));
        }
        for (int d = 0; d < cfg.getWorkingDays(); d++) {
            editingAvailable[d][periodIdx] = false;
        }
        availModel.fireTableDataChanged();
        updateAvailCountLabel();
    }

    private void updateAvailCountLabel() {
        TimetableConfig cfg = dataStore.getConfig();
        int totalTeaching = cfg.getWorkingDays() * cfg.getTeachingPeriodsPerDay();
        int availCount = 0;
        for (int d = 0; d < cfg.getWorkingDays(); d++) {
            for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                if (!cfg.isBreakOrLunch(p) && editingAvailable[d][p]) {
                    availCount++;
                }
            }
        }
        availCountLabel.setText("Total Available Slots: " + availCount + " / " + totalTeaching + " teaching slots");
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
        tableModel.fireTableDataChanged();
        teacherSubjectModel.fireTableDataChanged();
        availModel.fireTableStructureChanged();
        updateAvailCountLabel();
    }

    private void rebuildSubjectCheckboxes() {
        subjectsCheckPanel.removeAll();
        subjectCheckBoxes.clear();
        for (Subject s : dataStore.getSubjectsArray()) {
            JCheckBox cb = new JCheckBox(s.getName() + " (" + s.getCode() + ")");
            cb.setActionCommand(s.getCode());
            cb.setBackground(UiTheme.BG_CARD);
            cb.setFont(UiTheme.FONT_SMALL);
            cb.setSelected(containsEditingSubject(s.getCode()));
            cb.addActionListener(e -> onSubjectCheckboxToggled(cb, s.getName()));
            subjectCheckBoxes.add(cb);
            subjectsCheckPanel.add(cb);
        }
        subjectsCheckPanel.revalidate();
        subjectsCheckPanel.repaint();
    }

    private boolean containsEditingSubject(String subjectId) {
        for (TeacherSubject ts : editingTeacherSubjects) {
            if (ts.getSubjectId().equalsIgnoreCase(subjectId)) {
                return true;
            }
        }
        return false;
    }

    private void onSubjectCheckboxToggled(JCheckBox cb, String subjectName) {
        String code = cb.getActionCommand().trim().toUpperCase();
        if (cb.isSelected()) {
            if (!containsEditingSubject(code)) {
                editingTeacherSubjects.add(new TeacherSubject(code, subjectName));
                teacherSubjectModel.fireTableDataChanged();
            }
        } else {
            String teacherId = idField.getText().trim().toUpperCase();
            try {
                dataStore.validateTeacherSubjectRemoval(teacherId, code);
                editingTeacherSubjects.removeIf(ts -> ts.getSubjectId().equalsIgnoreCase(code));
                teacherSubjectModel.fireTableDataChanged();
            } catch (SubjectValidationException ex) {
                cb.setSelected(true);
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot Remove Subject", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void addSubjectToTeacher() {
        try {
            TeacherSubject entry = dataStore.validateAndPrepareTeacherSubject(
                    subjectIdField.getText(), subjectNameField.getText(), editingTeacherSubjects);
            editingTeacherSubjects.add(entry);
            if (dataStore.findSubjectByCode(entry.getSubjectId()) == null) {
                dataStore.addOrUpdateSubject(Subject.create(entry.getSubjectId(), entry.getSubjectName(), SubjectType.NORMAL, 4));
            }
            subjectNameField.setText("");
            subjectIdField.setText("");
            rebuildSubjectCheckboxes();
            teacherSubjectModel.fireTableDataChanged();
        } catch (SubjectValidationException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Subject Validation Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void removeSelectedTeacherSubject() {
        int row = teacherSubjectTable.getSelectedRow();
        if (row < 0 || row >= editingTeacherSubjects.size()) {
            JOptionPane.showMessageDialog(this, "Select a subject row in the teacher's subject table to remove.",
                    "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        TeacherSubject selected = editingTeacherSubjects.get(row);
        String teacherId = idField.getText().trim().toUpperCase();
        try {
            dataStore.validateTeacherSubjectRemoval(teacherId, selected.getSubjectId());
            editingTeacherSubjects.remove(row);
            teacherSubjectModel.fireTableDataChanged();
            rebuildSubjectCheckboxes();
        } catch (SubjectValidationException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot Remove Subject", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void loadSelectedTeacher() {
        int row = teacherTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getTeachers().size()) {
            return;
        }
        Teacher t = dataStore.getTeachers().get(row);
        idField.setText(t.getId());
        nameField.setText(t.getName());
        maxPerDayField.setText(String.valueOf(t.getMaxPeriodsPerDay()));
        editingTeacherSubjects.clear();
        for (TeacherSubject ts : t.getTeacherSubjectsArray()) {
            editingTeacherSubjects.add(new TeacherSubject(ts.getSubjectId(), ts.getSubjectName()));
        }
        rebuildSubjectCheckboxes();
        teacherSubjectModel.fireTableDataChanged();
        editingAvailable = t.getAvailableSlots();
        availModel.fireTableDataChanged();
        updateAvailCountLabel();
    }

    private void clearForm() {
        teacherTable.clearSelection();
        idField.setText("");
        nameField.setText("");
        maxPerDayField.setText("5");
        subjectNameField.setText("");
        subjectIdField.setText("");
        editingTeacherSubjects.clear();
        rebuildSubjectCheckboxes();
        teacherSubjectModel.fireTableDataChanged();
        resetEditingAvailableAllTrue();
        availModel.fireTableDataChanged();
        updateAvailCountLabel();
    }

    private void saveTeacher() {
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

        Teacher teacher = Teacher.withSubjectEntries(id, name, maxPerDay, editingTeacherSubjects);
        teacher.setAvailableSlots(editingAvailable);
        dataStore.addOrUpdateTeacher(teacher);
        refresh();
        onDataChanged.run();
    }

    private void deleteTeacher() {
        String id = idField.getText().trim().toUpperCase();
        if (id.isBlank()) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete teacher " + id + "? Any class subjects assigned to them will become unassigned.",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            dataStore.removeTeacher(id);
            clearForm();
            refresh();
            onDataChanged.run();
        }
    }

    private class TeacherTableModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Name", "Max/Day", "Subjects Can Teach", "Available Slots"};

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
            TimetableConfig cfg = dataStore.getConfig();
            return switch (columnIndex) {
                case 0 -> t.getId();
                case 1 -> t.getName();
                case 2 -> t.getMaxPeriodsPerDay();
                case 3 -> formatTeacherSubjects(t);
                case 4 -> t.countAvailableTeachingSlots(cfg) + " / " + (cfg.getWorkingDays() * cfg.getTeachingPeriodsPerDay());
                default -> "";
            };
        }

        private String formatTeacherSubjects(Teacher t) {
            List<String> labels = new ArrayList<>();
            for (TeacherSubject ts : t.getTeacherSubjectsArray()) {
                labels.add(ts.getDisplayLabel());
            }
            return String.join(", ", labels);
        }
    }

    private class TeacherSubjectTableModel extends AbstractTableModel {
        private final String[] cols = {"Subject ID", "Subject Name"};

        @Override
        public int getRowCount() {
            return editingTeacherSubjects.size();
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
            TeacherSubject ts = editingTeacherSubjects.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> ts.getSubjectId();
                case 1 -> ts.getSubjectName();
                default -> "";
            };
        }
    }

    private class AvailabilityTableModel extends AbstractTableModel {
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
            return editingAvailable[row][col - 1] ? "Avail" : "No";
        }
    }
}
