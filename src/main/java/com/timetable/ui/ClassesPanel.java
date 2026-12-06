package com.timetable.ui;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Level;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.Teacher;
import com.timetable.model.TeacherSubject;
import com.timetable.model.TimetableConfig;

import javax.swing.BorderFactory;
import javax.swing.JButton;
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
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Map;
import java.util.Objects;

/**
 * STEP 2 - CLASSES (STANDARDS & SECTIONS)
 * - Add/edit/delete classes with Standard label (e.g. "8th Std A", "UG 2nd Year CSE A") and Level
 * - Add/edit subjects for each class: Subject name, Type (Normal / KEY / Lab), Periods/week,
 *   and Teacher dropdown filtered to ONLY teachers who can teach that subject.
 */
public class ClassesPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final ClassTableModel classTableModel;
    private final JTable classTable;

    private final AssignmentTableModel assignTableModel;
    private final JTable assignTable;

    private final JTextField idField = new JTextField(10);
    private final JTextField standardLabelField = new JTextField(18);
    private final JComboBox<Level> levelCombo = new JComboBox<>(Level.values());
    private final JTextField yearField = new JTextField("10", 5);
    private final JTextField secNameField = new JTextField("A", 5);

    // Subject & Teacher assignment controls
    private final JComboBox<String> existingSubjectCombo = new JComboBox<>();
    private final JTextField subjectCodeField = new JTextField(8);
    private final JTextField subjectNameField = new JTextField(14);
    private final JComboBox<SubjectType> subjectTypeCombo = new JComboBox<>(SubjectType.values());
    private final JTextField periodsField = new JTextField("4", 4);
    private final JComboBox<String> filteredTeacherCombo = new JComboBox<>();

    private ClassSection currentClass;
    private boolean updatingCombos;

    public ClassesPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.classTableModel = new ClassTableModel();
        this.classTable = new JTable(classTableModel);
        this.assignTableModel = new AssignmentTableModel();
        this.assignTable = new JTable(assignTableModel);

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        UiTheme.styleTable(classTable, 26);
        classTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        classTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedClass();
            }
        });

        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
        leftPanel.setBackground(UiTheme.BG_CARD);
        leftPanel.setBorder(UiTheme.cardBorder("Step 2: Classes (Standards & Sections)"));
        leftPanel.add(new JScrollPane(classTable), BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Class Details & Subject Requirements"));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.BG_CARD);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addRow(form, gc, row++, "Standard / Class Label:", standardLabelField);
        addRow(form, gc, row++, "Level:", levelCombo);
        addRow(form, gc, row++, "Year / Std #:", yearField);
        addRow(form, gc, row++, "Section (A/B/C):", secNameField);
        addRow(form, gc, row++, "Class ID (auto if blank):", idField);

        JPanel clsBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        clsBtns.setBackground(UiTheme.BG_CARD);
        JButton newBtn = UiTheme.secondaryButton("New / Clear");
        JButton delBtn = UiTheme.dangerButton("Delete Class");
        JButton saveBtn = UiTheme.primaryButton("Save Class");
        newBtn.addActionListener(e -> clearForm());
        delBtn.addActionListener(e -> deleteClass());
        saveBtn.addActionListener(e -> saveClass());
        clsBtns.add(newBtn);
        clsBtns.add(delBtn);
        clsBtns.add(saveBtn);

        JPanel topRight = new JPanel(new BorderLayout());
        topRight.setBackground(UiTheme.BG_CARD);
        topRight.add(form, BorderLayout.CENTER);
        topRight.add(clsBtns, BorderLayout.SOUTH);

        UiTheme.styleTable(assignTable, 24);
        JPanel assignPanel = new JPanel(new BorderLayout(6, 6));
        assignPanel.setBackground(UiTheme.BG_CARD);
        assignPanel.setBorder(BorderFactory.createTitledBorder("Subjects & Assigned Teachers for Selected Class"));
        assignPanel.add(new JScrollPane(assignTable), BorderLayout.CENTER);

        JPanel addSubjForm = new JPanel(new GridBagLayout());
        addSubjForm.setBackground(UiTheme.BG_CARD);
        GridBagConstraints sgc = new GridBagConstraints();
        sgc.insets = new Insets(3, 4, 3, 4);
        sgc.fill = GridBagConstraints.HORIZONTAL;

        sgc.gridx = 0;
        sgc.gridy = 0;
        addSubjForm.add(new JLabel("Teacher:"), sgc);
        sgc.gridx = 1;
        sgc.gridwidth = 3;
        addSubjForm.add(filteredTeacherCombo, sgc);

        sgc.gridwidth = 1;
        sgc.gridx = 0;
        sgc.gridy = 1;
        addSubjForm.add(new JLabel("Subject (Teacher can teach):"), sgc);
        sgc.gridx = 1;
        sgc.gridwidth = 3;
        addSubjForm.add(existingSubjectCombo, sgc);

        sgc.gridwidth = 1;
        sgc.gridx = 0;
        sgc.gridy = 2;
        addSubjForm.add(new JLabel("ID / Name:"), sgc);
        sgc.gridx = 1;
        addSubjForm.add(subjectCodeField, sgc);
        sgc.gridx = 2;
        sgc.gridwidth = 2;
        addSubjForm.add(subjectNameField, sgc);

        sgc.gridwidth = 1;
        sgc.gridx = 0;
        sgc.gridy = 3;
        addSubjForm.add(new JLabel("Type / Periods:"), sgc);
        sgc.gridx = 1;
        addSubjForm.add(subjectTypeCombo, sgc);
        sgc.gridx = 2;
        addSubjForm.add(periodsField, sgc);
        sgc.gridx = 3;
        JPanel adjBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        adjBtns.setBackground(UiTheme.BG_CARD);
        JButton plusBtn = UiTheme.secondaryButton("+1");
        JButton minusBtn = UiTheme.secondaryButton("-1");
        plusBtn.addActionListener(e -> adjustSelectedSubjectPeriods(1));
        minusBtn.addActionListener(e -> adjustSelectedSubjectPeriods(-1));
        adjBtns.add(plusBtn);
        adjBtns.add(minusBtn);
        addSubjForm.add(adjBtns, sgc);

        JPanel subjActionRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        subjActionRow.setBackground(UiTheme.BG_CARD);
        JButton assignBtn = UiTheme.primaryButton("Add / Update Subject");
        JButton removeSubjBtn = UiTheme.secondaryButton("Remove Selected");
        assignBtn.addActionListener(e -> addOrUpdateClassSubject());
        removeSubjBtn.addActionListener(e -> removeSelectedAssignment());
        subjActionRow.add(removeSubjBtn);
        subjActionRow.add(assignBtn);

        JPanel bottomAssign = new JPanel(new BorderLayout());
        bottomAssign.setBackground(UiTheme.BG_CARD);
        bottomAssign.add(addSubjForm, BorderLayout.CENTER);
        bottomAssign.add(subjActionRow, BorderLayout.SOUTH);

        assignPanel.add(bottomAssign, BorderLayout.SOUTH);

        rightPanel.add(topRight, BorderLayout.NORTH);
        rightPanel.add(assignPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setResizeWeight(0.42);
        add(split, BorderLayout.CENTER);

        filteredTeacherCombo.addActionListener(e -> onTeacherPicked());
        existingSubjectCombo.addActionListener(e -> onExistingSubjectPicked());
        subjectTypeCombo.addActionListener(e -> onTypeChanged());
    }

    private void onTeacherPicked() {
        if (updatingCombos) {
            return;
        }
        rebuildSubjectComboForSelectedTeacher();
    }

    private void onExistingSubjectPicked() {
        if (updatingCombos) {
            return;
        }
        Object item = existingSubjectCombo.getSelectedItem();
        if (item == null) {
            return;
        }
        String text = item.toString();
        if (text.startsWith("(New") || text.startsWith("(No ")) {
            return;
        }
        String code = extractCodeFromSubjectCombo(text);
        Subject s = dataStore.findSubjectByCode(code);
        if (s != null) {
            subjectCodeField.setText(s.getCode());
            subjectNameField.setText(s.getName());
            subjectTypeCombo.setSelectedItem(s.getType());
            periodsField.setText(String.valueOf(currentClass != null ? currentClass.getRequiredPeriods(s) : s.getPeriodsPerWeek()));
        }
    }

    private String extractCodeFromSubjectCombo(String text) {
        int bracketIdx = text.lastIndexOf(" [");
        String base = bracketIdx > 0 ? text.substring(0, bracketIdx).trim() : text.trim();
        int open = base.lastIndexOf('(');
        int close = base.lastIndexOf(')');
        if (open >= 0 && close > open) {
            return base.substring(open + 1, close).trim().toUpperCase();
        }
        return base.split(" - ")[0].trim().toUpperCase();
    }

    private void onTypeChanged() {
        SubjectType t = (SubjectType) subjectTypeCombo.getSelectedItem();
        if (t != null && existingSubjectCombo.getSelectedItem() != null
                && existingSubjectCombo.getSelectedItem().toString().startsWith("(New")) {
            periodsField.setText(String.valueOf(t.getDefaultPeriodsPerWeek()));
        }
    }

    private String getSelectedTeacherId() {
        Object item = filteredTeacherCombo.getSelectedItem();
        if (item == null) {
            return "";
        }
        String teacherItem = item.toString();
        return teacherItem.startsWith("(") ? "" : teacherItem.split(" - ")[0].trim().toUpperCase();
    }

    private void rebuildSubjectComboForSelectedTeacher() {
        updatingCombos = true;
        try {
            Object prev = existingSubjectCombo.getSelectedItem();
            existingSubjectCombo.removeAllItems();
            String teacherId = getSelectedTeacherId();
            if (teacherId.isBlank()) {
                existingSubjectCombo.addItem("(New Subject — enter ID & Name below)");
                for (Subject s : dataStore.getSubjectsArray()) {
                    existingSubjectCombo.addItem(s.getName() + " (" + s.getCode() + ") [" + s.getType().getDisplayName() + "]");
                }
            } else {
                Teacher t = dataStore.findTeacherById(teacherId);
                if (t != null) {
                    for (TeacherSubject ts : t.getTeacherSubjectsArray()) {
                        Subject s = dataStore.findSubjectByCode(ts.getSubjectId());
                        String typeName = s != null ? s.getType().getDisplayName() : SubjectType.NORMAL.getDisplayName();
                        existingSubjectCombo.addItem(ts.getDisplayLabel() + " [" + typeName + "]");
                    }
                }
                if (existingSubjectCombo.getItemCount() == 0) {
                    existingSubjectCombo.addItem("(No subjects assigned to this teacher — add in Step 1)");
                }
            }
            if (prev != null) {
                existingSubjectCombo.setSelectedItem(prev);
            }
        } finally {
            updatingCombos = false;
        }
        onExistingSubjectPicked();
    }

    private void addRow(JPanel form, GridBagConstraints gc, int row, String label, Component comp) {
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
        updatingCombos = true;
        try {
            Object prevTeacher = filteredTeacherCombo.getSelectedItem();
            filteredTeacherCombo.removeAllItems();
            for (Teacher t : dataStore.getTeachersArray()) {
                filteredTeacherCombo.addItem(t.getId() + " - " + t.getName());
            }
            filteredTeacherCombo.addItem("(Unassigned — show all subjects)");
            if (prevTeacher != null) {
                filteredTeacherCombo.setSelectedItem(prevTeacher);
            }
        } finally {
            updatingCombos = false;
        }
        rebuildSubjectComboForSelectedTeacher();
        classTableModel.fireTableDataChanged();
        assignTableModel.fireTableDataChanged();
    }

    private void loadSelectedClass() {
        int row = classTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getClasses().size()) {
            return;
        }
        currentClass = dataStore.getClasses().get(row);
        idField.setText(currentClass.getId());
        standardLabelField.setText(currentClass.getStandardLabel());
        levelCombo.setSelectedItem(currentClass.getLevel());
        yearField.setText(String.valueOf(currentClass.getYear()));
        secNameField.setText(currentClass.getSectionName());
        assignTableModel.fireTableDataChanged();
    }

    private void clearForm() {
        classTable.clearSelection();
        currentClass = null;
        idField.setText("");
        standardLabelField.setText("");
        levelCombo.setSelectedIndex(0);
        yearField.setText("10");
        secNameField.setText("A");
        assignTableModel.fireTableDataChanged();
    }

    private void saveClass() {
        Level level = (Level) levelCombo.getSelectedItem();
        String secName = secNameField.getText().trim().toUpperCase();
        if (secName.isBlank()) {
            JOptionPane.showMessageDialog(this, "Section (e.g. A, B, C) is required.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int year;
        try {
            year = Integer.parseInt(yearField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Year / Std # must be a valid integer.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String id = idField.getText().trim().toUpperCase();
        if (id.isBlank()) {
            id = ClassSection.buildDefaultId(level, year, secName);
        }
        String stdLabel = standardLabelField.getText().trim();

        ClassSection existing = dataStore.findClassById(id);
        ClassSection cls = new ClassSection(id, level, year, secName, stdLabel);
        TimetableConfig cfg = dataStore.getConfig();
        cls.initEmptyGrid(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
        if (existing != null) {
            cls.setSubjectTeacherMap(existing.getSubjectTeacherMap());
            cls.setSubjectPeriodsOverrideMap(existing.getSubjectPeriodsOverrideMap());
        }
        dataStore.addOrUpdateClass(cls);
        currentClass = cls;
        idField.setText(cls.getId());
        standardLabelField.setText(cls.getStandardLabel());
        refresh();
        onDataChanged.run();
    }

    private void deleteClass() {
        if (currentClass == null) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete class " + currentClass.getDisplayName() + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            dataStore.removeClass(currentClass.getId());
            clearForm();
            refresh();
            onDataChanged.run();
        }
    }

    private void addOrUpdateClassSubject() {
        if (currentClass == null) {
            JOptionPane.showMessageDialog(this, "Select or save a class first.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String code = subjectCodeField.getText().trim().toUpperCase();
        String name = subjectNameField.getText().trim();
        if (name.isBlank()) {
            JOptionPane.showMessageDialog(this, "Enter a Subject Name.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (code.isBlank()) {
            code = name.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
            if (code.length() > 6) {
                code = code.substring(0, 6);
            }
            subjectCodeField.setText(code);
        }

        int periods;
        try {
            periods = Integer.parseInt(periodsField.getText().trim());
            if (periods < 1 || periods > 15) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Periods/Week must be an integer between 1 and 15.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }

        SubjectType type = (SubjectType) subjectTypeCombo.getSelectedItem();
        Subject existingSub = dataStore.findSubjectByCode(code);
        if (existingSub == null) {
            existingSub = Subject.createWithEffectivePeriods(code, name, type, periods);
            dataStore.addOrUpdateSubject(existingSub);
        } else {
            existingSub = Subject.createWithEffectivePeriods(code, name, type, existingSub.getPeriodsPerWeek());
            dataStore.addOrUpdateSubject(existingSub);
        }

        String teacherItem = (String) filteredTeacherCombo.getSelectedItem();
        String teacherId = (teacherItem == null || teacherItem.startsWith("("))
                ? ""
                : teacherItem.split(" - ")[0].trim();

        currentClass.assignSubject(code, teacherId, periods);
        refresh();
        onDataChanged.run();
    }

    private void adjustSelectedSubjectPeriods(int delta) {
        if (currentClass == null) {
            return;
        }
        int row = assignTable.getSelectedRow();
        String[] codes = currentClass.getSubjectCodeArray();
        if (row < 0 || row >= codes.length) {
            JOptionPane.showMessageDialog(this, "Select a subject row in the class table first.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Subject sub = dataStore.findSubjectByCode(codes[row]);
        if (sub != null) {
            if (delta > 0) {
                sub.increasePeriods(delta);
            } else {
                sub.decreasePeriods(-delta);
            }
            currentClass.setSubjectPeriodsOverrideMap(clearOverrideFor(currentClass.getSubjectPeriodsOverrideMap(), sub.getCode()));
            assignTableModel.fireTableDataChanged();
            classTableModel.fireTableDataChanged();
            onDataChanged.run();
        }
    }

    private Map<String, Integer> clearOverrideFor(Map<String, Integer> map, String code) {
        map.remove(code.toUpperCase());
        return map;
    }

    private void removeSelectedAssignment() {
        if (currentClass == null) {
            return;
        }
        int row = assignTable.getSelectedRow();
        String[] codes = currentClass.getSubjectCodeArray();
        if (row >= 0 && row < codes.length) {
            currentClass.removeSubject(codes[row]);
            assignTableModel.fireTableDataChanged();
            classTableModel.fireTableDataChanged();
            onDataChanged.run();
        }
    }

    private class ClassTableModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Standard / Class", "Level", "Subjects", "Total Hrs/Wk"};

        @Override
        public int getRowCount() {
            return dataStore.getClasses().size();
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
        public Object getValueAt(int row, int col) {
            ClassSection cls = dataStore.getClasses().get(row);
            return switch (col) {
                case 0 -> cls.getId();
                case 1 -> cls.getStandardLabel();
                case 2 -> cls.getLevel().getDisplayName();
                case 3 -> cls.getSubjectCodeArray().length;
                case 4 -> computeTotalHours(cls);
                default -> "";
            };
        }

        private int computeTotalHours(ClassSection cls) {
            int sum = 0;
            for (String code : cls.getSubjectCodeArray()) {
                Subject s = dataStore.findSubjectByCode(code);
                if (s != null) {
                    sum += cls.getRequiredPeriods(s);
                }
            }
            return sum;
        }
    }

    private class AssignmentTableModel extends AbstractTableModel {
        private final String[] cols = {"Subject ID", "Subject", "Type", "Periods/Wk", "Assigned Teacher"};

        @Override
        public int getRowCount() {
            return currentClass != null ? currentClass.getSubjectCodeArray().length : 0;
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
        public Object getValueAt(int row, int col) {
            String code = currentClass.getSubjectCodeArray()[row];
            Subject sub = dataStore.findSubjectByCode(code);
            String tid = currentClass.getSubjectTeacherMap().getOrDefault(code, "");
            Teacher t = tid.isBlank() ? null : dataStore.findTeacherById(tid);
            return switch (col) {
                case 0 -> code;
                case 1 -> dataStore.formatSubjectDisplay(code);
                case 2 -> sub != null ? sub.getType().getDisplayName() : "-";
                case 3 -> sub != null ? currentClass.getRequiredPeriods(sub) : 0;
                case 4 -> t != null ? t.getName() + " (" + t.getId() + ")" : "(Unassigned)";
                default -> "";
            };
        }
    }
}
