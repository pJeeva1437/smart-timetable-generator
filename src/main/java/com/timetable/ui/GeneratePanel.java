package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Holiday;
import com.timetable.model.Section;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.WeekParity;
import com.timetable.scheduler.ClashValidator;
import com.timetable.scheduler.ConstraintScheduler;
import com.timetable.scheduler.GenerationResult;
import com.timetable.scheduler.GenerationThread;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.util.ExportService;
import com.timetable.util.WeekResolver;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Generate Timetable Tab:
 * - Configurable real-time daily schedule settings
 * - Pre-generation demand vs capacity diagnostics
 * - Background multithreaded GenerationThread with progress bar
 * - Holidays manager, TXT/PDF export, and Free-Slot Finder for substitutions
 */
public class GeneratePanel extends JPanel {
    private final DataStore dataStore;
    private final TimetableEditor editor;
    private final Runnable onDataChanged;

    private final JButton generateBtn = UiTheme.primaryButton("Generate All Timetables");
    private final JButton preCheckBtn = UiTheme.secondaryButton("Check Demand vs Capacity");
    private final JButton settingsBtn = UiTheme.secondaryButton("Schedule Settings");
    private final JButton holidaysBtn = UiTheme.secondaryButton("Holidays");
    private final JButton exportTxtBtn = UiTheme.secondaryButton("Export All TXT");
    private final JButton exportPdfBtn = UiTheme.secondaryButton("Export All PDF");

    private final JLabel scheduleSummaryLabel = new JLabel();
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel statusLabel = new JLabel("Ready.");
    private final JTextArea logArea = new JTextArea(6, 50);

    // Free-slot substitution finder
    private final JComboBox<Day> freeDayCombo = new JComboBox<>(Day.values());
    private final JComboBox<String> freePeriodCombo = new JComboBox<>();
    private final FreeMatrixModel freeMatrixModel;
    private final JTable freeMatrixTable;
    private final FreeTeacherListModel freeTeacherModel;
    private final JTable freeTeacherTable;
    private final JTextArea freeSectionsArea = new JTextArea(2, 30);

    private boolean isGenerating = false;

    public GeneratePanel(DataStore dataStore, TimetableEditor editor, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.onDataChanged = onDataChanged;

        this.freeMatrixModel = new FreeMatrixModel();
        this.freeMatrixTable = new JTable(freeMatrixModel);
        this.freeTeacherModel = new FreeTeacherListModel();
        this.freeTeacherTable = new JTable(freeTeacherModel);

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel topCard = new JPanel(new BorderLayout(6, 6));
        topCard.setBackground(UiTheme.BG_CARD);
        topCard.setBorder(UiTheme.cardBorder("Timetable Generation & Daily Schedule Settings"));

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        btnBar.setBackground(UiTheme.BG_CARD);
        generateBtn.setBackground(UiTheme.ACCENT_GREEN);
        btnBar.add(generateBtn);
        btnBar.add(preCheckBtn);
        btnBar.add(settingsBtn);
        btnBar.add(holidaysBtn);
        btnBar.add(Box.createHorizontalStrut(8));
        btnBar.add(exportTxtBtn);
        btnBar.add(exportPdfBtn);

        scheduleSummaryLabel.setFont(UiTheme.FONT_SMALL);
        scheduleSummaryLabel.setForeground(UiTheme.PRIMARY_DARK);
        scheduleSummaryLabel.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        JPanel statusRow = new JPanel(new BorderLayout(10, 4));
        statusRow.setBackground(UiTheme.BG_CARD);
        statusLabel.setFont(UiTheme.FONT_BOLD);
        progressBar.setPreferredSize(new Dimension(220, 18));
        progressBar.setVisible(false);
        statusRow.add(statusLabel, BorderLayout.CENTER);
        statusRow.add(progressBar, BorderLayout.EAST);

        topCard.add(btnBar, BorderLayout.NORTH);
        topCard.add(scheduleSummaryLabel, BorderLayout.CENTER);
        topCard.add(statusRow, BorderLayout.SOUTH);

        logArea.setEditable(false);
        logArea.setFont(UiTheme.FONT_REGULAR);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        JPanel logCard = new JPanel(new BorderLayout());
        logCard.setBackground(UiTheme.BG_CARD);
        logCard.setBorder(UiTheme.cardBorder("Generation & Constraint Diagnostics"));
        logCard.add(new JScrollPane(logArea), BorderLayout.CENTER);

        // Free-slot finder section
        JPanel freeCard = new JPanel(new BorderLayout(6, 6));
        freeCard.setBackground(UiTheme.BG_CARD);
        freeCard.setBorder(UiTheme.cardBorder("Free Slots & Substitution Finder"));

        JPanel freeControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        freeControls.setBackground(UiTheme.BG_CARD);
        freeControls.add(new JLabel("Day:"));
        freeControls.add(freeDayCombo);
        freeControls.add(new JLabel("Period:"));
        freeControls.add(freePeriodCombo);
        JButton lookupBtn = UiTheme.primaryButton("Find Free Teachers");
        lookupBtn.addActionListener(e -> refreshFreeSlotLookup());
        freeControls.add(lookupBtn);

        UiTheme.styleTable(freeMatrixTable, 26);
        freeMatrixTable.setCellSelectionEnabled(true);
        freeMatrixTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int r = freeMatrixTable.rowAtPoint(e.getPoint());
                int c = freeMatrixTable.columnAtPoint(e.getPoint());
                if (r >= 0 && c > 0) {
                    freeDayCombo.setSelectedIndex(r);
                    freePeriodCombo.setSelectedIndex(c - 1);
                    refreshFreeSlotLookup();
                }
            }
        });

        UiTheme.styleTable(freeTeacherTable, 24);
        freeSectionsArea.setEditable(false);
        freeSectionsArea.setFont(UiTheme.FONT_SMALL);
        freeSectionsArea.setBorder(BorderFactory.createTitledBorder("Sections FREE at Selected Slot"));

        JPanel freeRight = new JPanel(new BorderLayout(4, 4));
        freeRight.setBackground(UiTheme.BG_CARD);
        freeRight.add(new JScrollPane(freeTeacherTable), BorderLayout.CENTER);
        freeRight.add(new JScrollPane(freeSectionsArea), BorderLayout.SOUTH);

        JSplitPane freeSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(freeMatrixTable), freeRight);
        freeSplit.setResizeWeight(0.52);

        freeCard.add(freeControls, BorderLayout.NORTH);
        freeCard.add(freeSplit, BorderLayout.CENTER);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, logCard, freeCard);
        mainSplit.setResizeWeight(0.38);

        add(topCard, BorderLayout.NORTH);
        add(mainSplit, BorderLayout.CENTER);

        wireEvents();
    }

    private void wireEvents() {
        generateBtn.addActionListener(e -> startBackgroundGeneration());
        preCheckBtn.addActionListener(e -> runPreCheck());
        settingsBtn.addActionListener(e -> openSettingsDialog());
        holidaysBtn.addActionListener(e -> openHolidaysDialog());
        exportTxtBtn.addActionListener(e -> exportTxt());
        exportPdfBtn.addActionListener(e -> exportPdf());
    }

    public final void refresh() {
        TimetableConfig cfg = dataStore.getConfig();
        StringBuilder sb = new StringBuilder("Daily Schedule (" + cfg.getWorkingDays() + " days): ");
        for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
            if (p > 0) {
                sb.append(" | ");
            }
            sb.append(cfg.getPeriodHeader(p));
        }
        scheduleSummaryLabel.setText(sb.toString());

        freeDayCombo.removeAllItems();
        for (Day d : Day.activeDays(cfg.getWorkingDays())) {
            freeDayCombo.addItem(d);
        }
        freePeriodCombo.removeAllItems();
        for (int p = 0; p < cfg.getPeriodsPerDay(); p++) {
            freePeriodCombo.addItem(cfg.getPeriodHeader(p));
        }
        freeMatrixModel.fireTableStructureChanged();
        refreshFreeSlotLookup();
    }

    private void runPreCheck() {
        ConstraintScheduler scheduler = new ConstraintScheduler();
        List<String> issues = scheduler.checkDemandVsCapacity(dataStore);
        if (issues.isEmpty()) {
            logArea.setText("Pre-Check OK: Total demand fits within section and teacher capacities across "
                    + dataStore.getSections().size() + " sections and "
                    + dataStore.getTeachers().size() + " teachers.");
            statusLabel.setText("Feasibility check passed.");
        } else {
            StringBuilder sb = new StringBuilder("PRE-CHECK ISSUES DETECTED (" + issues.size() + "):\n");
            for (String issue : issues) {
                sb.append(" - ").append(issue).append("\n");
            }
            logArea.setText(sb.toString());
            statusLabel.setText("Feasibility check found " + issues.size() + " issue(s).");
        }
    }

    private void startBackgroundGeneration() {
        if (isGenerating) {
            return;
        }
        isGenerating = true;
        generateBtn.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        statusLabel.setText("Running background scheduler thread...");
        logArea.setText("Starting timetable generation...\n");

        GenerationThread worker = new GenerationThread(
                dataStore,
                msg -> SwingUtilities.invokeLater(() -> {
                    statusLabel.setText(msg);
                    logArea.append(msg + "\n");
                }),
                result -> SwingUtilities.invokeLater(() -> onGenerationComplete(result))
        );
        worker.start();
    }

    private void onGenerationComplete(GenerationResult result) {
        isGenerating = false;
        generateBtn.setEnabled(true);
        progressBar.setVisible(false);
        progressBar.setIndeterminate(false);
        editor.clearHistory();
        statusLabel.setText(result.getSummaryMessage());

        StringBuilder sb = new StringBuilder();
        sb.append(result.getSummaryMessage()).append("\n");
        if (!result.getUnmetConstraints().isEmpty()) {
            sb.append("\nUNMET CONSTRAINTS / IMPOSSIBILITIES:\n");
            for (String u : result.getUnmetConstraints()) {
                sb.append(" - ").append(u).append("\n");
            }
        }
        if (!result.getWarnings().isEmpty()) {
            sb.append("\nSOFT CONSTRAINT NOTICES:\n");
            for (String w : result.getWarnings()) {
                sb.append(" - ").append(w).append("\n");
            }
        }
        logArea.setText(sb.toString());

        refresh();
        onDataChanged.run();

        if (!result.getUnmetConstraints().isEmpty()) {
            JOptionPane.showMessageDialog(this, new JScrollPane(new JTextArea(sb.toString(), 12, 55)),
                    "Generation Completed With Issues", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void openSettingsDialog() {
        TimetableConfig cfg = dataStore.getConfig();
        JDialog dlg = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Schedule Settings", true);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(5, 5, 5, 5);
        gc.fill = GridBagConstraints.HORIZONTAL;

        JTextField daysField = new JTextField(String.valueOf(cfg.getWorkingDays()), 8);
        JTextField teachPeriodsField = new JTextField(String.valueOf(cfg.getTeachingPeriodsPerDay()), 8);
        JTextField startTimeField = new JTextField(cfg.getDayStartTime().toString(), 8);
        JTextField periodLenField = new JTextField(String.valueOf(cfg.getPeriodLengthMinutes()), 8);
        JTextField breakAfterField = new JTextField(String.valueOf(cfg.getBreakAfterTeachingPeriod()), 8);
        JTextField breakLenField = new JTextField(String.valueOf(cfg.getBreakDurationMinutes()), 8);
        JTextField lunchAfterField = new JTextField(String.valueOf(cfg.getLunchAfterTeachingPeriod()), 8);
        JTextField lunchLenField = new JTextField(String.valueOf(cfg.getLunchDurationMinutes()), 8);
        JTextField morningField = new JTextField(String.valueOf(cfg.getMorningPeriodCutoff() + 1), 8);
        JCheckBox altCheck = new JCheckBox("Enable Alternating Week A / Week B", cfg.isAlternatingWeeksEnabled());
        JTextField semStartField = new JTextField(cfg.getSemesterStartDate().toString(), 12);

        addRow(form, gc, 0, "Working Days (5=Mon-Fri, 6=Mon-Sat):", daysField);
        addRow(form, gc, 1, "Teaching Periods Per Day (3-9):", teachPeriodsField);
        addRow(form, gc, 2, "Day Start Time (HH:mm, e.g. 09:30):", startTimeField);
        addRow(form, gc, 3, "Period Length (minutes, e.g. 60):", periodLenField);
        addRow(form, gc, 4, "Short Break After Teaching Period # (0=none):", breakAfterField);
        addRow(form, gc, 5, "Short Break Length (minutes, e.g. 20):", breakLenField);
        addRow(form, gc, 6, "Lunch After Teaching Period # (0=none):", lunchAfterField);
        addRow(form, gc, 7, "Lunch Length (minutes, e.g. 40):", lunchLenField);
        addRow(form, gc, 8, "Morning Cutoff Slot Index (1-based):", morningField);
        addRow(form, gc, 9, "Semester Start Date (YYYY-MM-DD):", semStartField);
        gc.gridx = 0;
        gc.gridy = 10;
        gc.gridwidth = 2;
        form.add(altCheck, gc);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = UiTheme.secondaryButton("Cancel");
        JButton apply = UiTheme.primaryButton("Apply Settings");
        cancel.addActionListener(e -> dlg.dispose());
        apply.addActionListener(e -> {
            try {
                int days = Integer.parseInt(daysField.getText().trim());
                int teachPeriods = Integer.parseInt(teachPeriodsField.getText().trim());
                LocalTime start = LocalTime.parse(startTimeField.getText().trim());
                int periodLen = Integer.parseInt(periodLenField.getText().trim());
                int breakAfter = Integer.parseInt(breakAfterField.getText().trim());
                int breakLen = Integer.parseInt(breakLenField.getText().trim());
                int lunchAfter = Integer.parseInt(lunchAfterField.getText().trim());
                int lunchLen = Integer.parseInt(lunchLenField.getText().trim());
                int morning = Integer.parseInt(morningField.getText().trim()) - 1;
                LocalDate semStart = LocalDate.parse(semStartField.getText().trim());

                cfg.setWorkingDays(days);
                cfg.setTeachingPeriodsPerDay(teachPeriods);
                cfg.setDayStartTime(start);
                cfg.setPeriodLengthMinutes(periodLen);
                cfg.setBreakAfterTeachingPeriod(breakAfter);
                cfg.setBreakDurationMinutes(breakLen);
                cfg.setLunchAfterTeachingPeriod(lunchAfter);
                cfg.setLunchDurationMinutes(lunchLen);
                cfg.setMorningPeriodCutoff(morning);
                cfg.setAlternatingWeeksEnabled(altCheck.isSelected());
                cfg.setSemesterStartDate(semStart);

                for (Section sec : dataStore.getSectionsArray()) {
                    sec.initEmptyGrids(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                            cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
                }
                editor.clearHistory();
                refresh();
                onDataChanged.run();
                statusLabel.setText("Schedule settings updated. Click 'Generate All Timetables' to regenerate.");
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Invalid setting: " + ex.getMessage(), "Validation Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        btns.add(cancel);
        btns.add(apply);

        dlg.add(form, BorderLayout.CENTER);
        dlg.add(btns, BorderLayout.SOUTH);
        dlg.pack();
        dlg.setLocationRelativeTo(this);
        dlg.setVisible(true);
    }

    private void addRow(JPanel panel, GridBagConstraints gc, int row, String label, Component comp) {
        gc.gridwidth = 1;
        gc.gridx = 0;
        gc.gridy = row;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        panel.add(comp, gc);
    }

    private void openHolidaysDialog() {
        JDialog dlg = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Manage Holidays by Date", true);
        dlg.setLayout(new BorderLayout(8, 8));

        AbstractTableModel model = new AbstractTableModel() {
            private final String[] cols = {"Date", "Description"};

            @Override
            public int getRowCount() {
                return dataStore.getHolidays().size();
            }

            @Override
            public int getColumnCount() {
                return 2;
            }

            @Override
            public String getColumnName(int c) {
                return cols[c];
            }

            @Override
            public Object getValueAt(int r, int c) {
                Holiday h = dataStore.getHolidays().get(r);
                return c == 0 ? h.getDate().toString() : h.getDescription();
            }
        };

        JTable table = new JTable(model);
        UiTheme.styleTable(table, 24);

        JPanel addBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        JTextField dateIn = new JTextField(LocalDate.of(2026, 2, 14).toString(), 10);
        JTextField descIn = new JTextField("Festival Holiday", 16);
        JButton addBtn = UiTheme.primaryButton("Add Holiday");
        JButton removeBtn = UiTheme.dangerButton("Remove Selected");

        addBtn.addActionListener(e -> {
            try {
                LocalDate dt = LocalDate.parse(dateIn.getText().trim());
                String desc = descIn.getText().trim();
                dataStore.getHolidays().removeIf(h -> dt.equals(h.getDate()));
                dataStore.getHolidays().add(new Holiday(dt, desc.isBlank() ? "Holiday" : desc));
                model.fireTableDataChanged();
                onDataChanged.run();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Enter date as YYYY-MM-DD.", "Invalid Date", JOptionPane.WARNING_MESSAGE);
            }
        });
        removeBtn.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r >= 0 && r < dataStore.getHolidays().size()) {
                dataStore.getHolidays().remove(r);
                model.fireTableDataChanged();
                onDataChanged.run();
            }
        });

        addBar.add(new JLabel("Date:"));
        addBar.add(dateIn);
        addBar.add(new JLabel("Reason:"));
        addBar.add(descIn);
        addBar.add(addBtn);
        addBar.add(removeBtn);

        dlg.add(new JScrollPane(table), BorderLayout.CENTER);
        dlg.add(addBar, BorderLayout.SOUTH);
        dlg.setSize(620, 320);
        dlg.setLocationRelativeTo(this);
        dlg.setVisible(true);
    }

    private void exportTxt() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("all_timetables.txt"));
        chooser.setFileFilter(new FileNameExtensionFilter("Text Files (*.txt)", "txt"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportAllSectionsToText(dataStore, WeekParity.WEEK_A, null, chooser.getSelectedFile());
                statusLabel.setText("Exported printable text: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportPdf() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("smart_timetable.pdf"));
        chooser.setFileFilter(new FileNameExtensionFilter("PDF Files (*.pdf)", "pdf"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportAllSectionsToPdf(dataStore, WeekParity.WEEK_A, null, chooser.getSelectedFile());
                statusLabel.setText("Exported PDF: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "PDF export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void refreshFreeSlotLookup() {
        int d = freeDayCombo.getSelectedIndex();
        int p = freePeriodCombo.getSelectedIndex();
        if (d < 0 || p < 0) {
            return;
        }
        List<Teacher> freeTeachers = WeekResolver.findFreeTeachers(dataStore, WeekParity.WEEK_A, null, d, p);
        List<Section> freeSections = WeekResolver.findFreeSections(dataStore, WeekParity.WEEK_A, null, d, p);
        freeTeacherModel.setData(freeTeachers, WeekParity.WEEK_A, d);

        if (freeSections.isEmpty()) {
            freeSectionsArea.setText("No sections have a free period at this slot.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (Section s : freeSections) {
                sb.append(s.getStandardLabel()).append(" (").append(s.getId()).append(")   ");
            }
            freeSectionsArea.setText(sb.toString());
        }
    }

    private class FreeMatrixModel extends AbstractTableModel {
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
            return col == 0 ? "Day" : dataStore.getConfig().getPeriodHeader(col - 1);
        }

        @Override
        public Object getValueAt(int row, int col) {
            if (col == 0) {
                return Day.activeDays(dataStore.getConfig().getWorkingDays())[row].getShortName();
            }
            int p = col - 1;
            if (dataStore.getConfig().isBreakOrLunch(p)) {
                return dataStore.getConfig().getSlotShortName(p);
            }
            List<Teacher> free = WeekResolver.findFreeTeachers(dataStore, WeekParity.WEEK_A, null, row, p);
            return free.size() + " free";
        }
    }

    private class FreeTeacherListModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Teacher Name", "Department", "Can Teach", "Day Load / Max"};
        private List<Teacher> teachers = new ArrayList<>();
        private WeekParity parity = WeekParity.WEEK_A;
        private int dayIdx = 0;

        void setData(List<Teacher> list, WeekParity parity, int dayIdx) {
            this.teachers = list != null ? list : new ArrayList<>();
            this.parity = parity;
            this.dayIdx = dayIdx;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return teachers.size();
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
            Teacher t = teachers.get(row);
            int dayLoad = ClashValidator.countTeacherPeriodsOnDay(dataStore, parity, t.getId(), dayIdx);
            return switch (col) {
                case 0 -> t.getId();
                case 1 -> t.getName();
                case 2 -> t.getDepartment().getDisplayName();
                case 3 -> String.join(", ", t.getTeachableSubjectsArray());
                case 4 -> dayLoad + " / " + t.getMaxPeriodsPerDay();
                default -> "";
            };
        }
    }
}
