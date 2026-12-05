package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Department;
import com.timetable.model.Subject;
import com.timetable.model.SubjectType;
import com.timetable.model.WeekParity;

import javax.swing.BorderFactory;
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
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Objects;

/**
 * Subject Management Panel: CRUD for Core, Lab, and Elective subjects,
 * demonstrating polymorphic periods/block size/priority and Adjustable (+1/-1) interface.
 */
public class SubjectsPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final SubjectTableModel tableModel;
    private final JTable subjectTable;

    private final JTextField codeField = new JTextField(10);
    private final JTextField nameField = new JTextField(18);
    private final JComboBox<SubjectType> typeCombo = new JComboBox<>(SubjectType.values());
    private final JComboBox<Department> deptCombo = new JComboBox<>(Department.values());
    private final JTextField basePeriodsField = new JTextField("4", 6);
    private final JCheckBox keySubjectCheck = new JCheckBox("Key Subject (+2 periods & morning priority)");
    private final JComboBox<WeekParity> parityCombo = new JComboBox<>(WeekParity.values());
    private final JLabel effectiveInfoLabel = new JLabel("Effective Weekly Periods: -");

    public SubjectsPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.tableModel = new SubjectTableModel();
        this.subjectTable = new JTable(tableModel);
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        UiTheme.styleTable(subjectTable, 26);
        subjectTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        subjectTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelectedSubject();
            }
        });

        JPanel leftPanel = new JPanel(new BorderLayout(6, 6));
        leftPanel.setBackground(UiTheme.BG_CARD);
        leftPanel.setBorder(UiTheme.cardBorder("Subject Catalog (Polymorphic Core / Lab / Elective)"));
        leftPanel.add(new JScrollPane(subjectTable), BorderLayout.CENTER);

        JPanel quickAdjustBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        quickAdjustBar.setBackground(UiTheme.BG_CARD);
        JButton incBtn = UiTheme.secondaryButton("+1 Period (Adjustable)");
        JButton decBtn = UiTheme.secondaryButton("-1 Period (Adjustable)");
        incBtn.addActionListener(e -> adjustSelected(1));
        decBtn.addActionListener(e -> adjustSelected(-1));
        quickAdjustBar.add(incBtn);
        quickAdjustBar.add(decBtn);
        leftPanel.add(quickAdjustBar, BorderLayout.SOUTH);

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Add / Edit Subject"));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.BG_CARD);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 5, 6, 5);
        gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;
        addRow(form, gc, row++, "Subject Code:", codeField);
        addRow(form, gc, row++, "Subject Name:", nameField);
        addRow(form, gc, row++, "Subject Type:", typeCombo);
        addRow(form, gc, row++, "Department:", deptCombo);
        addRow(form, gc, row++, "Base Weekly Periods:", basePeriodsField);
        addRow(form, gc, row++, "Week Recurrence:", parityCombo);

        gc.gridx = 0;
        gc.gridy = row++;
        gc.gridwidth = 2;
        keySubjectCheck.setBackground(UiTheme.BG_CARD);
        keySubjectCheck.setFont(UiTheme.FONT_REGULAR);
        form.add(keySubjectCheck, gc);

        gc.gridy = row++;
        effectiveInfoLabel.setFont(UiTheme.FONT_BOLD);
        effectiveInfoLabel.setForeground(UiTheme.PRIMARY_DARK);
        form.add(effectiveInfoLabel, gc);

        typeCombo.addActionListener(e -> updateEffectivePreview());
        keySubjectCheck.addActionListener(e -> updateEffectivePreview());

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setBackground(UiTheme.BG_CARD);
        JButton clearBtn = UiTheme.secondaryButton("New / Clear");
        JButton deleteBtn = UiTheme.dangerButton("Delete");
        JButton saveBtn = UiTheme.primaryButton("Save Subject");

        clearBtn.addActionListener(e -> clearForm());
        deleteBtn.addActionListener(e -> deleteSubject());
        saveBtn.addActionListener(e -> saveSubject());

        btnRow.add(clearBtn);
        btnRow.add(deleteBtn);
        btnRow.add(saveBtn);

        rightPanel.add(form, BorderLayout.NORTH);
        rightPanel.add(btnRow, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setResizeWeight(0.62);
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
        tableModel.fireTableDataChanged();
        updateEffectivePreview();
    }

    private void updateEffectivePreview() {
        try {
            int base = Integer.parseInt(basePeriodsField.getText().trim());
            Subject preview = Subject.create("TMP", "Tmp",
                    (SubjectType) typeCombo.getSelectedItem(),
                    (Department) deptCombo.getSelectedItem(),
                    base, keySubjectCheck.isSelected(),
                    (WeekParity) parityCombo.getSelectedItem());
            effectiveInfoLabel.setText("Effective: " + preview.getPeriodsPerWeek()
                    + " hrs/wk | Block Size: " + preview.getBlockSize()
                    + " | Priority: " + preview.getPriority());
        } catch (NumberFormatException ex) {
            effectiveInfoLabel.setText("Effective Weekly Periods: enter a valid integer");
        }
    }

    private void loadSelectedSubject() {
        int row = subjectTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getSubjects().size()) {
            return;
        }
        Subject s = dataStore.getSubjects().get(row);
        codeField.setText(s.getCode());
        nameField.setText(s.getName());
        typeCombo.setSelectedItem(s.getType());
        deptCombo.setSelectedItem(s.getDepartment());
        basePeriodsField.setText(String.valueOf(s.getBaseWeeklyPeriods()));
        keySubjectCheck.setSelected(s.isKeySubject());
        parityCombo.setSelectedItem(s.getWeekParity());
        updateEffectivePreview();
    }

    private void clearForm() {
        subjectTable.clearSelection();
        codeField.setText("");
        nameField.setText("");
        typeCombo.setSelectedIndex(0);
        deptCombo.setSelectedIndex(0);
        basePeriodsField.setText("4");
        keySubjectCheck.setSelected(false);
        parityCombo.setSelectedItem(WeekParity.EVERY_WEEK);
        updateEffectivePreview();
    }

    private void saveSubject() {
        String code = codeField.getText().trim().toUpperCase();
        String name = nameField.getText().trim();
        if (code.isBlank() || name.isBlank()) {
            JOptionPane.showMessageDialog(this, "Subject Code and Name are required.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int base;
        try {
            base = Integer.parseInt(basePeriodsField.getText().trim());
            if (base < 1 || base > 15) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Base Weekly Periods must be an integer between 1 and 15.", "Validation", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Subject subject = Subject.create(code, name,
                (SubjectType) typeCombo.getSelectedItem(),
                (Department) deptCombo.getSelectedItem(),
                base, keySubjectCheck.isSelected(),
                (WeekParity) parityCombo.getSelectedItem());
        dataStore.addOrUpdateSubject(subject);
        refresh();
        onDataChanged.run();
    }

    private void deleteSubject() {
        String code = codeField.getText().trim().toUpperCase();
        if (code.isBlank()) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete subject " + code + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            dataStore.removeSubject(code);
            clearForm();
            refresh();
            onDataChanged.run();
        }
    }

    private void adjustSelected(int delta) {
        int row = subjectTable.getSelectedRow();
        if (row < 0 || row >= dataStore.getSubjects().size()) {
            JOptionPane.showMessageDialog(this, "Select a subject row first.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Subject s = dataStore.getSubjects().get(row);
        if (delta > 0) {
            s.increasePeriods(delta);
        } else {
            s.decreasePeriods(-delta);
        }
        loadSelectedSubject();
        refresh();
        onDataChanged.run();
    }

    private class SubjectTableModel extends AbstractTableModel {
        private final String[] cols = {"Code", "Name", "Type", "Dept", "Base", "Effective", "Block", "Priority", "Key?", "Parity"};

        @Override
        public int getRowCount() {
            return dataStore.getSubjects().size();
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
            Subject s = dataStore.getSubjects().get(row);
            return switch (col) {
                case 0 -> s.getCode();
                case 1 -> s.getName();
                case 2 -> s.getType().getDisplayName();
                case 3 -> s.getDepartment().getDisplayName();
                case 4 -> s.getBaseWeeklyPeriods();
                case 5 -> s.getPeriodsPerWeek();
                case 6 -> s.getBlockSize();
                case 7 -> s.getPriority();
                case 8 -> s.isKeySubject() ? "YES" : "No";
                case 9 -> s.getWeekParity().getDisplayName();
                default -> "";
            };
        }
    }
}
