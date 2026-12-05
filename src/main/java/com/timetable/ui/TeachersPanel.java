package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Department;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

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
import java.util.List;
import java.util.Objects;

/**
 * Teacher Management Panel: add/edit/delete teachers, assign teachable subjects,
 * set max periods/day, and toggle unavailable slots in a 2D availability grid.
 */
public class TeachersPanel extends JPanel {
    private final DataStore dataStore;
    private final Runnable onDataChanged;

    private final TeacherTableModel tableModel;
    private final JTable teacherTable;

    private final JTextField idField = new JTextField(10);
    private final JTextField nameField = new JTextField(18);
    private final JComboBox<Department> deptCombo = new JComboBox<>(Department.values());
    private final JTextField maxPerDayField = new JTextField("5", 6);
    private final JPanel subjectsCheckPanel = new JPanel(new GridLayout(0, 2, 6, 4));
    private final List<JCheckBox> subjectCheckBoxes = new ArrayList<>();

    // 2D unavailability editor grid
    private boolean[][] editingUnavailable = new boolean[Teacher.MAX_DAYS][Teacher.MAX_PERIODS];
    private final UnavailabilityTableModel unavailModel;
    private final JTable unavailTable;

    public TeachersPanel(DataStore dataStore, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.onDataChanged = onDataChanged;
        this.tableModel = new TeacherTableModel();
        this.teacherTable = new JTable(tableModel);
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

        // Right editor form
        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setBackground(UiTheme.BG_CARD);
        rightPanel.setBorder(UiTheme.cardBorder("Add / Edit Teacher"));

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
        gc.gridy = row;
        gc.gridwidth = 2;
        JLabel subjLabel = new JLabel("Subjects Can Teach:");
        subjLabel.setFont(UiTheme.FONT_BOLD);
        form.add(subjLabel, gc);
        row++;

        subjectsCheckPanel.setBackground(UiTheme.BG_CARD);
        JScrollPane subjScroll = new JScrollPane(subjectsCheckPanel);
        subjScroll.setPreferredSize(new Dimension(340, 120));
        gc.gridy = row++;
        gc.weightx = 1.0;
        form.add(subjScroll, gc);

        gc.gridy = row++;
        JLabel unavailLabel = new JLabel("Unavailable Slots (click cells to toggle Red = Unavailable):");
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
                if (r >= 0 && c > 0) {
                    editingUnavailable[r][c - 1] = !editingUnavailable[r][c - 1];
                    unavailModel.fireTableCellUpdated(r, c);
                }
            }
        });

        JScrollPane unavailScroll = new JScrollPane(unavailTable);
        unavailScroll.setPreferredSize(new Dimension(360, 175));
        gc.gridy = row++;
        gc.weighty = 1.0;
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
        split.setResizeWeight(0.55);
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
        unavailModel.fireTableDataChanged();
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
            // OOP CONCEPT: Integer.parseInt wrapper parsing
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

        Teacher teacher = new Teacher(id, name, (Department) deptCombo.getSelectedItem(), maxPerDay, selectedSubjects);
        teacher.setUnavailableSlots(editingUnavailable);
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
        private final String[] cols = {"ID", "Name", "Department", "Max/Day", "Subjects", "Unavail"};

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
                case 5 -> countUnavailable(t);
                default -> "";
            };
        }

        private int countUnavailable(Teacher t) {
            TimetableConfig cfg = dataStore.getConfig();
            int count = 0;
            for (int d = 0; d < cfg.getWorkingDays(); d++) {
                for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
                    if (t.isUnavailable(d, p)) {
                        count++;
                    }
                }
            }
            return count;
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
            return "P" + col;
        }

        @Override
        public Object getValueAt(int row, int col) {
            if (col == 0) {
                return Day.values()[row].getShortName();
            }
            return editingUnavailable[row][col - 1] ? "X" : "OK";
        }
    }
}
