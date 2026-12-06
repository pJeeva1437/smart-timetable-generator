package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.SchoolLevel;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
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
 * Class / Section Management Panel: CRUD for sections across HIGH_SCHOOL, UG, PG,
 * including standard labels (e.g., "10th Std B") and subject-to-teacher assignments.
 */
public class SectionsPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final SectionTableModel sectionTableModel;
    private final JTable sectionTable;

    private final AssignmentTableModel assignTableModel;
    private final JTable assignTable;

    private final JTextField idField = new JTextField(12);
    private final JTextField standardLabelField = new JTextField(18);
    private final JComboBox<SchoolLevel> levelCombo = new JComboBox<>(SchoolLevel.values());
    private final JTextField yearField = new JTextField("10", 6);
    private final JTextField secNameField = new JTextField("A", 6);

    private final JComboBox<String> subjectPicker = new JComboBox<>();
    private final JComboBox<String> teacherPicker = new JComboBox<>();

    private Section currentSection;

    public SectionsPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.sectionTableModel = new SectionTableModel();
        this.sectionTable = new JTable(sectionTableModel);
        this.assignTableModel = new AssignmentTableModel();
        this.assignTable = new JTable(assignTableModel);

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        UiTheme.styleTable(sectionTable, 26);
        sectionTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sectionTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedSection();
            }
        });

        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
        leftPanel.setBackground(UiTheme.BG_CARD);
        leftPanel.setBorder(UiTheme.cardBorder("Classes & Sections (High School / UG / PG)"));
        leftPanel.add(new JScrollPane(sectionTable), BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Section Details & Subject-Teacher Assignments"));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.BG_CARD);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addRow(form, gc, row++, "Section ID (auto if blank):", idField);
        addRow(form, gc, row++, "Standard / Class Label:", standardLabelField);
        addRow(form, gc, row++, "School Level:", levelCombo);
        addRow(form, gc, row++, "Year / Std:", yearField);
        addRow(form, gc, row++, "Section (A/B/C):", secNameField);

        JPanel secBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        secBtns.setBackground(UiTheme.BG_CARD);
        JButton newBtn = UiTheme.secondaryButton("New / Clear");
        JButton delBtn = UiTheme.dangerButton("Delete Section");
        JButton saveBtn = UiTheme.primaryButton("Save Section");
        newBtn.addActionListener(e -> clearForm());
        delBtn.addActionListener(e -> deleteSection());
        saveBtn.addActionListener(e -> saveSection());
        secBtns.add(newBtn);
        secBtns.add(delBtn);
        secBtns.add(saveBtn);

        JPanel topRight = new JPanel(new BorderLayout());
        topRight.setBackground(UiTheme.BG_CARD);
        topRight.add(form, BorderLayout.CENTER);
        topRight.add(secBtns, BorderLayout.SOUTH);

        UiTheme.styleTable(assignTable, 24);
        JPanel assignPanel = new JPanel(new BorderLayout(6, 6));
        assignPanel.setBackground(UiTheme.BG_CARD);
        assignPanel.setBorder(BorderFactory.createTitledBorder("Assigned Subjects & Teachers for Selected Section"));
        assignPanel.add(new JScrollPane(assignTable), BorderLayout.CENTER);

        JPanel assignControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        assignControls.setBackground(UiTheme.BG_CARD);
        assignControls.add(new JLabel("Subject:"));
        assignControls.add(subjectPicker);
        assignControls.add(new JLabel("Teacher:"));
        assignControls.add(teacherPicker);
        JButton addAssignBtn = UiTheme.primaryButton("Assign");
        JButton removeAssignBtn = UiTheme.secondaryButton("Remove Selected");
        addAssignBtn.addActionListener(e -> assignSubjectToSection());
        removeAssignBtn.addActionListener(e -> removeSelectedAssignment());
        assignControls.add(addAssignBtn);
        assignControls.add(removeAssignBtn);
        assignPanel.add(assignControls, BorderLayout.SOUTH);

        rightPanel.add(topRight, BorderLayout.NORTH);
        rightPanel.add(assignPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setResizeWeight(0.46);
        add(split, BorderLayout.CENTER);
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
        subjectPicker.removeAllItems();
        for (Subject s : dataStore.getSubjectsArray()) {
            subjectPicker.addItem(s.getCode() + " - " + s.getName());
        }
        teacherPicker.removeAllItems();
        teacherPicker.addItem("(Unassigned)");
        for (Teacher t : dataStore.getTeachersArray()) {
            teacherPicker.addItem(t.getId() + " - " + t.getName());
        }
        sectionTableModel.fireTableDataChanged();
        assignTableModel.fireTableDataChanged();
    }

    private void loadSelectedSection() {
        int row = sectionTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getSections().size()) {
            return;
        }
        currentSection = dataStore.getSections().get(row);
        idField.setText(currentSection.getId());
        standardLabelField.setText(currentSection.getStandardLabel());
        levelCombo.setSelectedItem(currentSection.getLevel());
        yearField.setText(String.valueOf(currentSection.getYear()));
        secNameField.setText(currentSection.getSectionName());
        assignTableModel.fireTableDataChanged();
    }

    private void clearForm() {
        sectionTable.clearSelection();
        currentSection = null;
        idField.setText("");
        standardLabelField.setText("");
        levelCombo.setSelectedIndex(0);
        yearField.setText("10");
        secNameField.setText("A");
        assignTableModel.fireTableDataChanged();
    }

    private void saveSection() {
        SchoolLevel level = (SchoolLevel) levelCombo.getSelectedItem();
        String secName = secNameField.getText().trim().toUpperCase();
        if (secName.isBlank()) {
            JOptionPane.showMessageDialog(this, "Section name (e.g. A, B, C) is required.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int year;
        try {
            year = Integer.parseInt(yearField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Year must be a valid integer.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String id = idField.getText().trim().toUpperCase();
        if (id.isBlank()) {
            id = Section.buildDefaultId(level, year, secName);
        }
        String stdLabel = standardLabelField.getText().trim();

        Section existing = dataStore.findSectionById(id);
        Section sec = new Section(id, level, year, secName, stdLabel);
        TimetableConfig cfg = dataStore.getConfig();
        sec.initEmptyGrids(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
        if (existing != null) {
            sec.setSubjectTeacherMap(existing.getSubjectTeacherMap());
            sec.setSubjectPeriodsOverrideMap(existing.getSubjectPeriodsOverrideMap());
        }
        dataStore.addOrUpdateSection(sec);
        currentSection = sec;
        idField.setText(sec.getId());
        standardLabelField.setText(sec.getStandardLabel());
        refresh();
        onDataChanged.run();
    }

    private void deleteSection() {
        if (currentSection == null) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete section " + currentSection.getDisplayName() + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            dataStore.removeSection(currentSection.getId());
            clearForm();
            refresh();
            onDataChanged.run();
        }
    }

    private void assignSubjectToSection() {
        if (currentSection == null) {
            JOptionPane.showMessageDialog(this, "Select or save a section first.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String subjItem = (String) subjectPicker.getSelectedItem();
        String teacherItem = (String) teacherPicker.getSelectedItem();
        if (subjItem == null) {
            return;
        }
        String subCode = subjItem.split(" - ")[0].trim();
        String teacherId = (teacherItem == null || teacherItem.startsWith("(Unassigned)"))
                ? ""
                : teacherItem.split(" - ")[0].trim();

        if (!teacherId.isBlank()) {
            Teacher t = dataStore.findTeacherById(teacherId);
            if (t != null && !t.canTeach(subCode)) {
                int proceed = JOptionPane.showConfirmDialog(this,
                        t.getName() + " does not list " + subCode + " in teachable subjects. Assign anyway?",
                        "Subject Mismatch Warning", JOptionPane.YES_NO_OPTION);
                if (proceed != JOptionPane.YES_OPTION) {
                    return;
                }
            }
        }
        currentSection.assignSubject(subCode, teacherId);
        assignTableModel.fireTableDataChanged();
        sectionTableModel.fireTableDataChanged();
        onDataChanged.run();
    }

    private void removeSelectedAssignment() {
        if (currentSection == null) {
            return;
        }
        int row = assignTable.getSelectedRow();
        String[] codes = currentSection.getSubjectCodeArray();
        if (row >= 0 && row < codes.length) {
            currentSection.removeSubject(codes[row]);
            assignTableModel.fireTableDataChanged();
            sectionTableModel.fireTableDataChanged();
            onDataChanged.run();
        }
    }

    private class SectionTableModel extends AbstractTableModel {
        private final String[] cols = {"Section ID", "Standard / Class", "Level", "Year", "Subjects", "Weekly Hrs"};

        @Override
        public int getRowCount() {
            return dataStore.getSections().size();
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
            Section sec = dataStore.getSections().get(row);
            return switch (col) {
                case 0 -> sec.getId();
                case 1 -> sec.getStandardLabel();
                case 2 -> sec.getLevel().getDisplayName();
                case 3 -> sec.getYear();
                case 4 -> sec.getSubjectCodeArray().length;
                case 5 -> computeTotalHours(sec);
                default -> "";
            };
        }

        private int computeTotalHours(Section sec) {
            int sum = 0;
            for (String code : sec.getSubjectCodeArray()) {
                Subject s = dataStore.findSubjectByCode(code);
                if (s != null) {
                    sum += sec.getRequiredPeriods(s);
                }
            }
            return sum;
        }
    }

    private class AssignmentTableModel extends AbstractTableModel {
        private final String[] cols = {"Code", "Subject", "Type", "Hrs/Wk", "Assigned Teacher"};

        @Override
        public int getRowCount() {
            return currentSection != null ? currentSection.getSubjectCodeArray().length : 0;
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
            String code = currentSection.getSubjectCodeArray()[row];
            Subject sub = dataStore.findSubjectByCode(code);
            Map<String, String> map = currentSection.getSubjectTeacherMap();
            String tid = map.getOrDefault(code, "");
            Teacher t = tid.isBlank() ? null : dataStore.findTeacherById(tid);
            return switch (col) {
                case 0 -> code;
                case 1 -> sub != null ? sub.getName() : "Unknown";
                case 2 -> sub != null ? sub.getType().getDisplayName() : "-";
                case 3 -> sub != null ? currentSection.getRequiredPeriods(sub) : 0;
                case 4 -> t != null ? (t.getId() + " - " + t.getName()) : "(Unassigned)";
                default -> "";
            };
        }
    }
}
