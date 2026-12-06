package com.timetable.ui;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Teacher;
import com.timetable.util.ExportService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.File;
import java.util.Objects;

/**
 * STEP 6 - EXPORT
 * Export class-wise and teacher-wise timetables to CSV and printable TXT files,
 * with computed period times included, plus a live text preview.
 */
public class ExportPanel extends JPanel {
    private final DataStore dataStore;

    private final JComboBox<String> classCombo = new JComboBox<>();
    private final JComboBox<String> teacherCombo = new JComboBox<>();
    private final JTextArea previewArea = new JTextArea(20, 80);
    private final JLabel statusLabel = new JLabel("Choose an export format below.");

    public ExportPanel(DataStore dataStore) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel controlsCard = new JPanel(new BorderLayout(8, 8));
        controlsCard.setBackground(UiTheme.BG_CARD);
        controlsCard.setBorder(UiTheme.cardBorder("Step 6: Export Class-wise & Teacher-wise Timetables (CSV / Printable TXT)"));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row1.setBackground(UiTheme.BG_CARD);
        row1.add(new JLabel("Class:"));
        classCombo.setPreferredSize(new Dimension(240, 28));
        row1.add(classCombo);
        JButton exportClassCsvBtn = UiTheme.primaryButton("Export Selected Class CSV");
        JButton previewClassBtn = UiTheme.secondaryButton("Preview Class TXT");
        row1.add(exportClassCsvBtn);
        row1.add(previewClassBtn);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row2.setBackground(UiTheme.BG_CARD);
        row2.add(new JLabel("Teacher:"));
        teacherCombo.setPreferredSize(new Dimension(240, 28));
        row2.add(teacherCombo);
        JButton exportTeacherCsvBtn = UiTheme.primaryButton("Export Selected Teacher CSV");
        JButton previewTeacherBtn = UiTheme.secondaryButton("Preview Teacher TXT");
        row2.add(exportTeacherCsvBtn);
        row2.add(previewTeacherBtn);

        JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        row3.setBackground(UiTheme.BG_CARD);
        JButton exportAllCsvBtn = UiTheme.secondaryButton("Export ALL (Classes + Teachers) CSV");
        JButton exportAllTxtBtn = UiTheme.primaryButton("Export ALL Printable TXT");
        JButton previewAllBtn = UiTheme.secondaryButton("Preview Full Printable TXT");
        row3.add(exportAllCsvBtn);
        row3.add(exportAllTxtBtn);
        row3.add(previewAllBtn);
        row3.add(statusLabel);

        JPanel rowsBox = new JPanel(new BorderLayout());
        rowsBox.setBackground(UiTheme.BG_CARD);
        rowsBox.add(row1, BorderLayout.NORTH);
        rowsBox.add(row2, BorderLayout.CENTER);
        rowsBox.add(row3, BorderLayout.SOUTH);
        controlsCard.add(rowsBox, BorderLayout.CENTER);

        previewArea.setEditable(false);
        previewArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JPanel previewCard = new JPanel(new BorderLayout());
        previewCard.setBackground(UiTheme.BG_CARD);
        previewCard.setBorder(UiTheme.cardBorder("Printable Timetable Preview (with Period Times)"));
        previewCard.add(new JScrollPane(previewArea), BorderLayout.CENTER);

        add(controlsCard, BorderLayout.NORTH);
        add(previewCard, BorderLayout.CENTER);

        exportClassCsvBtn.addActionListener(e -> exportSelectedClassCsv());
        exportTeacherCsvBtn.addActionListener(e -> exportSelectedTeacherCsv());
        exportAllCsvBtn.addActionListener(e -> exportAllCsv());
        exportAllTxtBtn.addActionListener(e -> exportAllTxt());
        previewClassBtn.addActionListener(e -> previewSelectedClass());
        previewTeacherBtn.addActionListener(e -> previewSelectedTeacher());
        previewAllBtn.addActionListener(e -> previewArea.setText(ExportService.buildFullPrintableText(dataStore)));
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

        previewArea.setText(ExportService.buildFullPrintableText(dataStore));
        previewArea.setCaretPosition(0);
    }

    private void previewSelectedClass() {
        int idx = classCombo.getSelectedIndex();
        if (idx >= 0 && idx < dataStore.getClasses().size()) {
            ClassSection cls = dataStore.getClasses().get(idx);
            previewArea.setText("CLASS: " + cls.getDisplayName() + "\n"
                    + ExportService.formatClassTextTable(dataStore, cls));
            previewArea.setCaretPosition(0);
        }
    }

    private void previewSelectedTeacher() {
        int idx = teacherCombo.getSelectedIndex();
        if (idx >= 0 && idx < dataStore.getTeachers().size()) {
            Teacher t = dataStore.getTeachers().get(idx);
            previewArea.setText("TEACHER: " + t.getName() + " (" + t.getId() + ")\n"
                    + ExportService.formatTeacherTextTable(dataStore, t));
            previewArea.setCaretPosition(0);
        }
    }

    private void exportSelectedClassCsv() {
        int idx = classCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getClasses().size()) {
            return;
        }
        ClassSection cls = dataStore.getClasses().get(idx);
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(cls.getId() + "_timetable.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportClassToCsv(dataStore, cls, chooser.getSelectedFile());
                statusLabel.setText("Exported: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportSelectedTeacherCsv() {
        int idx = teacherCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getTeachers().size()) {
            return;
        }
        Teacher t = dataStore.getTeachers().get(idx);
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(t.getId() + "_schedule.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportTeacherToCsv(dataStore, t, chooser.getSelectedFile());
                statusLabel.setText("Exported: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportAllCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("all_timetables.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportAllToCsv(dataStore, chooser.getSelectedFile());
                statusLabel.setText("Exported: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportAllTxt() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("printable_timetables.txt"));
        chooser.setFileFilter(new FileNameExtensionFilter("Text Files (*.txt)", "txt"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportAllToText(dataStore, chooser.getSelectedFile());
                statusLabel.setText("Exported: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
