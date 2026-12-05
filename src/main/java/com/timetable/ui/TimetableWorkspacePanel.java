package com.timetable.ui;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Holiday;
import com.timetable.model.Section;
import com.timetable.model.SubstitutionOverride;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableChange;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;
import com.timetable.scheduler.ClashValidator;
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
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Main interactive timetable workspace:
 * - Config & background multithreaded generation (GenerationThread)
 * - Section-wise timetable with manual Swap + Stack-based UNDO
 * - Week A / Week B alternation, calendar week viewer, Holidays, 1-week Substitution Overrides
 * - Teacher-wise schedule across all levels/years
 * - Free-slot finder for substitutions
 * - CSV / Printable TXT / PDF export & Swing Printing
 */
public class TimetableWorkspacePanel extends JPanel {
    private final DataStore dataStore;
    private final TimetableEditor editor;
    private final Runnable onDataChanged;

    private final JButton generateBtn = UiTheme.primaryButton("Generate All Timetables");
    private final JButton configBtn = UiTheme.secondaryButton("Schedule Settings");
    private final JButton exportCsvBtn = UiTheme.secondaryButton("Export CSV");
    private final JButton exportTxtBtn = UiTheme.secondaryButton("Export TXT");
    private final JButton exportPdfBtn = UiTheme.secondaryButton("Export PDF");
    private final JButton printBtn = UiTheme.secondaryButton("Print View");
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel statusLabel = new JLabel("Ready.");

    // Week / View Controls
    private final JComboBox<String> weekModeCombo = new JComboBox<>(new String[]{
            "Base Repeating (Week A)", "Base Week B", "Specific Calendar Week"
    });
    private final JTextField weekDateField = new JTextField(LocalDate.of(2026, 1, 5).toString(), 9);
    private final JButton prevWeekBtn = UiTheme.secondaryButton("<");
    private final JButton nextWeekBtn = UiTheme.secondaryButton(">");
    private final JLabel activeWeekBadge = new JLabel("Standard Weekly");

    // Section-wise components
    private final JComboBox<String> sectionCombo = new JComboBox<>();
    private final SectionGridModel sectionGridModel;
    private final JTable sectionGridTable;
    private final JButton swapModeBtn = UiTheme.secondaryButton("Select & Swap Two Slots");
    private final JButton undoBtn = UiTheme.secondaryButton("Undo (0)");
    private final JButton substituteBtn = UiTheme.secondaryButton("1-Week Substitution");
    private final JButton holidaysBtn = UiTheme.secondaryButton("Holidays");
    private final JLabel swapHintLabel = new JLabel("Tip: Click 'Select & Swap Two Slots', then click two cells to swap.");
    private int pendingSwapDay = -1;
    private int pendingSwapPeriod = -1;
    private boolean swapModeActive = false;

    // Teacher-wise components
    private final JComboBox<String> teacherCombo = new JComboBox<>();
    private final TeacherGridModel teacherGridModel;
    private final JTable teacherGridTable;

    // Free-slot finder components
    private final JComboBox<Day> freeDayCombo = new JComboBox<>(Day.values());
    private final JComboBox<String> freePeriodCombo = new JComboBox<>();
    private final FreeMatrixModel freeMatrixModel;
    private final JTable freeMatrixTable;
    private final FreeTeacherListModel freeTeacherModel;
    private final JTable freeTeacherTable;
    private final JTextArea freeSectionsArea = new JTextArea(4, 30);

    private boolean isGenerating = false;

    public TimetableWorkspacePanel(DataStore dataStore, TimetableEditor editor, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.onDataChanged = onDataChanged;

        // Create table models and JTables AFTER dataStore is assigned
        this.sectionGridModel = new SectionGridModel();
        this.sectionGridTable = new JTable(sectionGridModel);
        this.teacherGridModel = new TeacherGridModel();
        this.teacherGridTable = new JTable(teacherGridModel);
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
        // Top Action & Week Bar
        JPanel topWrapper = new JPanel(new BorderLayout(6, 6));
        topWrapper.setBackground(UiTheme.BG_CARD);
        topWrapper.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        actionRow.setBackground(UiTheme.BG_CARD);
        generateBtn.setBackground(UiTheme.ACCENT_GREEN);
        actionRow.add(generateBtn);
        actionRow.add(configBtn);
        actionRow.add(Box.createHorizontalStrut(8));
        actionRow.add(exportCsvBtn);
        actionRow.add(exportTxtBtn);
        actionRow.add(exportPdfBtn);
        actionRow.add(printBtn);

        JPanel weekRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        weekRow.setBackground(UiTheme.BG_CARD);
        weekRow.add(new JLabel("Week View:"));
        weekRow.add(weekModeCombo);
        weekRow.add(new JLabel("Date (YYYY-MM-DD):"));
        weekRow.add(prevWeekBtn);
        weekRow.add(weekDateField);
        weekRow.add(nextWeekBtn);
        activeWeekBadge.setFont(UiTheme.FONT_BOLD);
        activeWeekBadge.setForeground(UiTheme.PRIMARY_DARK);
        weekRow.add(activeWeekBadge);
        weekRow.add(Box.createHorizontalStrut(8));
        weekRow.add(holidaysBtn);

        topWrapper.add(actionRow, BorderLayout.NORTH);
        topWrapper.add(weekRow, BorderLayout.SOUTH);

        // Sub-tabs: Section-wise, Teacher-wise, Free-Slot Finder
        JTabbedPane viewTabs = new JTabbedPane();
        viewTabs.setFont(UiTheme.FONT_BOLD);
        viewTabs.addTab("Section-Wise Timetable", buildSectionView());
        viewTabs.addTab("Teacher-Wise Timetable", buildTeacherView());
        viewTabs.addTab("Free Slots & Substitutions", buildFreeSlotView());

        // Bottom Status Bar
        JPanel statusBar = new JPanel(new BorderLayout(10, 4));
        statusBar.setBackground(UiTheme.BG_CARD);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        statusLabel.setFont(UiTheme.FONT_REGULAR);
        progressBar.setPreferredSize(new Dimension(180, 16));
        progressBar.setVisible(false);
        statusBar.add(statusLabel, BorderLayout.CENTER);
        statusBar.add(progressBar, BorderLayout.EAST);

        add(topWrapper, BorderLayout.NORTH);
        add(viewTabs, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);

        wireEvents();
    }

    private JPanel buildSectionView() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(UiTheme.BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(UiTheme.BG_CARD);
        toolbar.add(new JLabel("Section:"));
        sectionCombo.setPreferredSize(new Dimension(260, 28));
        toolbar.add(sectionCombo);
        toolbar.add(swapModeBtn);
        toolbar.add(undoBtn);
        toolbar.add(substituteBtn);

        UiTheme.styleTable(sectionGridTable, 58);
        sectionGridTable.setCellSelectionEnabled(true);
        sectionGridTable.setDefaultRenderer(Object.class, new SectionSlotRenderer());

        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        legend.setBackground(UiTheme.BG_CARD);
        legend.add(swapHintLabel);
        legend.add(Box.createHorizontalStrut(10));
        legend.add(legendChip("Key Core", UiTheme.CELL_KEY_CORE));
        legend.add(legendChip("Lab (2x)", UiTheme.CELL_LAB));
        legend.add(legendChip("Elective", UiTheme.CELL_ELECTIVE));
        legend.add(legendChip("Break/Lunch", UiTheme.CELL_BREAK));
        legend.add(legendChip("Holiday", UiTheme.CELL_HOLIDAY));
        legend.add(legendChip("Substituted", UiTheme.CELL_SUB));

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(sectionGridTable), BorderLayout.CENTER);
        panel.add(legend, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildTeacherView() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(UiTheme.BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setBackground(UiTheme.BG_CARD);
        toolbar.add(new JLabel("Teacher (schedule across all years/levels):"));
        teacherCombo.setPreferredSize(new Dimension(280, 28));
        toolbar.add(teacherCombo);

        UiTheme.styleTable(teacherGridTable, 54);
        teacherGridTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
                String text = value != null ? value.toString() : "";
                setHorizontalAlignment(CENTER);
                if (col == 0) {
                    c.setBackground(new Color(236, 241, 248));
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                } else if (text.equals("BREAK") || text.equals("LUNCH")) {
                    c.setBackground(UiTheme.CELL_BREAK);
                    setFont(UiTheme.FONT_BOLD);
                } else if (text.startsWith("HOLIDAY")) {
                    c.setBackground(UiTheme.CELL_HOLIDAY);
                    setFont(UiTheme.FONT_BOLD);
                } else if (text.equals("UNAVAILABLE")) {
                    c.setBackground(new Color(248, 215, 218));
                    c.setForeground(new Color(153, 27, 27));
                    setFont(UiTheme.FONT_SMALL);
                } else if (text.equals("FREE")) {
                    c.setBackground(UiTheme.CELL_FREE);
                    c.setForeground(UiTheme.TEXT_MUTED);
                    setFont(UiTheme.FONT_SMALL);
                } else if (text.startsWith("[SUB]")) {
                    c.setBackground(UiTheme.CELL_SUB);
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                } else {
                    c.setBackground(UiTheme.CELL_KEY_CORE);
                    c.setForeground(UiTheme.TEXT_DARK);
                    setFont(UiTheme.FONT_BOLD);
                }
                return c;
            }
        });

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(teacherGridTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFreeSlotView() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(UiTheme.BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        controls.setBackground(UiTheme.BG_CARD);
        controls.add(new JLabel("Day:"));
        controls.add(freeDayCombo);
        controls.add(new JLabel("Period:"));
        controls.add(freePeriodCombo);
        JButton lookupBtn = UiTheme.primaryButton("Find Free Teachers");
        lookupBtn.addActionListener(e -> refreshFreeSlotLookup());
        controls.add(lookupBtn);
        controls.add(new JLabel("  (Or click any cell in the availability matrix below)"));

        UiTheme.styleTable(freeMatrixTable, 34);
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

        UiTheme.styleTable(freeTeacherTable, 26);
        freeSectionsArea.setEditable(false);
        freeSectionsArea.setFont(UiTheme.FONT_REGULAR);
        freeSectionsArea.setBorder(BorderFactory.createTitledBorder("Sections with FREE Slot at Selected Time"));

        JPanel bottomRight = new JPanel(new BorderLayout(6, 6));
        bottomRight.setBackground(UiTheme.BG_CARD);
        bottomRight.setBorder(BorderFactory.createTitledBorder("Available Teachers for Substitution"));
        bottomRight.add(new JScrollPane(freeTeacherTable), BorderLayout.CENTER);
        bottomRight.add(new JScrollPane(freeSectionsArea), BorderLayout.SOUTH);

        JPanel matrixPanel = new JPanel(new BorderLayout());
        matrixPanel.setBackground(UiTheme.BG_CARD);
        matrixPanel.setBorder(BorderFactory.createTitledBorder("Free Teacher Count Matrix (Days x Periods)"));
        matrixPanel.add(new JScrollPane(freeMatrixTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, matrixPanel, bottomRight);
        split.setResizeWeight(0.45);

        panel.add(controls, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JLabel legendChip(String text, Color color) {
        JLabel lbl = new JLabel(" " + text + " ");
        lbl.setOpaque(true);
        lbl.setBackground(color);
        lbl.setFont(UiTheme.FONT_SMALL);
        lbl.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT));
        return lbl;
    }

    private void wireEvents() {
        generateBtn.addActionListener(e -> startBackgroundGeneration());
        configBtn.addActionListener(e -> openConfigDialog());
        exportCsvBtn.addActionListener(e -> exportCsv());
        exportTxtBtn.addActionListener(e -> exportTxt());
        exportPdfBtn.addActionListener(e -> exportPdf());
        printBtn.addActionListener(e -> printCurrentSection());

        sectionCombo.addActionListener(e -> {
            resetPendingSwap();
            sectionGridModel.fireTableStructureChanged();
        });
        teacherCombo.addActionListener(e -> teacherGridModel.fireTableStructureChanged());

        weekModeCombo.addActionListener(e -> {
            resetPendingSwap();
            updateWeekControlsState();
            refreshGridsOnly();
        });
        prevWeekBtn.addActionListener(e -> shiftWeek(-1));
        nextWeekBtn.addActionListener(e -> shiftWeek(1));
        weekDateField.addActionListener(e -> {
            updateWeekControlsState();
            refreshGridsOnly();
        });

        swapModeBtn.addActionListener(e -> {
            if (isCalendarWeekMode()) {
                JOptionPane.showMessageDialog(this,
                        "Switch Week View to 'Base Repeating (Week A)' or 'Base Week B' to edit the base timetable.\n"
                                + "For single-week changes in Calendar Week view, use '1-Week Substitution'.",
                        "Base Edit Mode Required", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            swapModeActive = !swapModeActive;
            pendingSwapDay = -1;
            pendingSwapPeriod = -1;
            swapModeBtn.setText(swapModeActive ? "Cancel Swap Mode" : "Select & Swap Two Slots");
            swapHintLabel.setText(swapModeActive
                    ? "SWAP MODE: Click first slot in the timetable grid."
                    : "Tip: Click 'Select & Swap Two Slots', then click two cells to swap.");
            sectionGridTable.repaint();
        });

        undoBtn.addActionListener(e -> performUndo());
        substituteBtn.addActionListener(e -> openSubstitutionDialog());
        holidaysBtn.addActionListener(e -> openHolidaysDialog());

        sectionGridTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!swapModeActive) {
                    return;
                }
                int r = sectionGridTable.rowAtPoint(e.getPoint());
                int c = sectionGridTable.columnAtPoint(e.getPoint());
                if (r < 0 || c <= 0) {
                    return;
                }
                handleSwapClick(r, c - 1);
            }
        });
    }

    private void handleSwapClick(int dayIdx, int periodIdx) {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        if (pendingSwapDay == -1) {
            pendingSwapDay = dayIdx;
            pendingSwapPeriod = periodIdx;
            swapHintLabel.setText("First slot selected: " + Day.values()[dayIdx].getShortName()
                    + " P" + (periodIdx + 1) + ". Now click the second slot to swap.");
            sectionGridTable.repaint();
        } else {
            WeekParity parity = getBaseEditParity();
            try {
                editor.swapSlots(dataStore, sec, parity, pendingSwapDay, pendingSwapPeriod, dayIdx, periodIdx);
                statusLabel.setText("Swapped " + Day.values()[pendingSwapDay].getShortName()
                        + " P" + (pendingSwapPeriod + 1) + " <-> "
                        + Day.values()[dayIdx].getShortName() + " P" + (periodIdx + 1)
                        + " in " + sec.getId() + ".");
                onDataChanged.run();
            } catch (SectionClashException | TeacherClashException | OverloadedTeacherException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(),
                        "Clash Validation Error (" + ex.getClass().getSimpleName() + ")",
                        JOptionPane.ERROR_MESSAGE);
                statusLabel.setText("Swap rejected: " + ex.getMessage());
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
        swapHintLabel.setText("Tip: Click 'Select & Swap Two Slots', then click two cells to swap.");
    }

    private void performUndo() {
        TimetableChange undone = editor.undoLastEdit(dataStore);
        if (undone != null) {
            statusLabel.setText("Undid: " + undone.getDescription());
            refreshGridsOnly();
            onDataChanged.run();
        } else {
            statusLabel.setText("Nothing to undo.");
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
        statusLabel.setText("Starting background generation thread...");

        // OOP CONCEPT: Background Thread extending java.lang.Thread
        GenerationThread worker = new GenerationThread(
                dataStore,
                msg -> SwingUtilities.invokeLater(() -> statusLabel.setText(msg)),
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
        resetPendingSwap();
        refreshGridsOnly();
        onDataChanged.run();

        statusLabel.setText(result.getSummaryMessage());

        if (!result.getUnmetConstraints().isEmpty() || !result.getWarnings().isEmpty()) {
            StringBuilder details = new StringBuilder();
            details.append(result.getSummaryMessage()).append("\n\n");
            if (!result.getUnmetConstraints().isEmpty()) {
                details.append("UNMET CONSTRAINTS:\n");
                for (String u : result.getUnmetConstraints()) {
                    details.append(" - ").append(u).append("\n");
                }
                details.append("\n");
            }
            if (!result.getWarnings().isEmpty()) {
                details.append("SOFT CONSTRAINT NOTICES:\n");
                for (String w : result.getWarnings()) {
                    details.append(" - ").append(w).append("\n");
                }
            }
            JTextArea area = new JTextArea(details.toString(), 14, 58);
            area.setEditable(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            JOptionPane.showMessageDialog(this, new JScrollPane(area),
                    "Generation Report", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void openConfigDialog() {
        TimetableConfig cfg = dataStore.getConfig();
        JDialog dlg = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Schedule Settings", true);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(5, 5, 5, 5);
        gc.fill = GridBagConstraints.HORIZONTAL;

        JTextField daysField = new JTextField(String.valueOf(cfg.getWorkingDays()), 8);
        JTextField periodsField = new JTextField(String.valueOf(cfg.getPeriodsPerDay()), 8);
        JTextField breakField = new JTextField(cfg.getBreakPeriodIndex() >= 0 ? String.valueOf(cfg.getBreakPeriodIndex() + 1) : "0", 8);
        JTextField lunchField = new JTextField(cfg.getLunchPeriodIndex() >= 0 ? String.valueOf(cfg.getLunchPeriodIndex() + 1) : "0", 8);
        JTextField morningField = new JTextField(String.valueOf(cfg.getMorningPeriodCutoff() + 1), 8);
        JCheckBox altCheck = new JCheckBox("Enable Alternating Week A / Week B", cfg.isAlternatingWeeksEnabled());
        JTextField startField = new JTextField(cfg.getSemesterStartDate().toString(), 12);

        addDialogRow(form, gc, 0, "Working Days (5=Mon-Fri, 6=Mon-Sat):", daysField);
        addDialogRow(form, gc, 1, "Periods Per Day (4-10):", periodsField);
        addDialogRow(form, gc, 2, "Break Position (1-based period, 0=none):", breakField);
        addDialogRow(form, gc, 3, "Lunch Position (1-based period, 0=none):", lunchField);
        addDialogRow(form, gc, 4, "Morning Cutoff Period (1-based):", morningField);
        addDialogRow(form, gc, 5, "Semester Start Date (YYYY-MM-DD):", startField);
        gc.gridx = 0;
        gc.gridy = 6;
        gc.gridwidth = 2;
        form.add(altCheck, gc);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = UiTheme.secondaryButton("Cancel");
        JButton apply = UiTheme.primaryButton("Apply Settings");
        cancel.addActionListener(e -> dlg.dispose());
        apply.addActionListener(e -> {
            try {
                int days = Integer.parseInt(daysField.getText().trim());
                int periods = Integer.parseInt(periodsField.getText().trim());
                int brk = Integer.parseInt(breakField.getText().trim()) - 1;
                int lunch = Integer.parseInt(lunchField.getText().trim()) - 1;
                int morning = Integer.parseInt(morningField.getText().trim()) - 1;
                LocalDate startDate = LocalDate.parse(startField.getText().trim());

                cfg.setWorkingDays(days);
                cfg.setPeriodsPerDay(periods);
                cfg.setBreakPeriodIndex(brk >= 0 && brk < periods ? brk : -1);
                cfg.setLunchPeriodIndex(lunch >= 0 && lunch < periods ? lunch : -1);
                cfg.setMorningPeriodCutoff(morning);
                cfg.setAlternatingWeeksEnabled(altCheck.isSelected());
                cfg.setSemesterStartDate(startDate);

                for (Section sec : dataStore.getSectionsArray()) {
                    sec.initEmptyGrids(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                            cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
                }
                editor.clearHistory();
                refresh();
                onDataChanged.run();
                statusLabel.setText("Settings updated. Click 'Generate All Timetables' to regenerate.");
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Invalid input: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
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

    private void addDialogRow(JPanel panel, GridBagConstraints gc, int row, String label, Component comp) {
        gc.gridwidth = 1;
        gc.gridx = 0;
        gc.gridy = row;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        panel.add(comp, gc);
    }

    private void openSubstitutionDialog() {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        int row = sectionGridTable.getSelectedRow();
        int col = sectionGridTable.getSelectedColumn();
        if (row < 0 || col <= 0) {
            JOptionPane.showMessageDialog(this, "Click a regular class period in the Section grid first.",
                    "Select Period", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        LocalDate weekDate = parseWeekDateOrDefault();
        LocalDate monday = WeekResolver.normalizeToMonday(weekDate);
        int dayIdx = row;
        int periodIdx = col - 1;
        TimetableSlot[][] resolved = WeekResolver.resolveSectionWeekGrid(dataStore, sec, monday);
        TimetableSlot slot = resolved[dayIdx][periodIdx];
        if (!slot.isOccupiedTeachingSlot()) {
            JOptionPane.showMessageDialog(this, "Select a scheduled teaching period to override.",
                    "Invalid Slot", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Day day = Day.activeDays(dataStore.getConfig().getWorkingDays())[dayIdx];
        List<Teacher> freeTeachers = WeekResolver.findFreeTeachers(dataStore, WeekParity.WEEK_A, monday, dayIdx, periodIdx);
        if (freeTeachers.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No free teachers available at " + day.getShortName()
                    + " P" + (periodIdx + 1) + " for week " + monday + ".", "No Free Teachers", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String[] options = new String[freeTeachers.size()];
        for (int i = 0; i < freeTeachers.size(); i++) {
            Teacher t = freeTeachers.get(i);
            options[i] = t.getId() + " - " + t.getName() + " (" + t.getDepartment().getDisplayName() + ")";
        }

        String chosen = (String) JOptionPane.showInputDialog(this,
                "Create 1-week substitution for week starting " + monday
                        + "\nSection: " + sec.getId() + " | " + day.getDisplayName() + " P" + (periodIdx + 1)
                        + "\nCurrent: " + slot.getSubjectCode() + " (" + slot.getTeacherId() + ")\n\nSelect Substitute Teacher:",
                "1-Week Teacher Substitution Override",
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (chosen == null) {
            return;
        }
        String subTeacherId = chosen.split(" - ")[0].trim();

        // Remove any prior override for same slot in this week
        dataStore.getSubstitutionOverrides().removeIf(o ->
                monday.equals(WeekResolver.normalizeToMonday(o.getWeekStartDate()))
                        && o.getDay() == day && o.getPeriodIndex() == periodIdx
                        && o.getSectionId().equalsIgnoreCase(sec.getId()));

        String origTeacher = slot.isSubstituted() ? slot.getOriginalTeacherId() : slot.getTeacherId();
        dataStore.getSubstitutionOverrides().add(new SubstitutionOverride(
                monday, day, periodIdx, sec.getId(), origTeacher, subTeacherId, "1-Week Absence Override"));

        weekModeCombo.setSelectedIndex(2); // Switch to Specific Calendar Week so user sees the override immediately
        refreshGridsOnly();
        onDataChanged.run();
        statusLabel.setText("Added 1-week substitution for " + monday + " " + day.getShortName()
                + " P" + (periodIdx + 1) + ": " + origTeacher + " -> " + subTeacherId);
    }

    private void openHolidaysDialog() {
        JDialog dlg = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Manage Holidays by Date", true);
        dlg.setLayout(new BorderLayout(8, 8));

        DefaultTableCellRenderer center = new DefaultTableCellRenderer();
        center.setHorizontalAlignment(JLabel.CENTER);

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
                refreshGridsOnly();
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
                refreshGridsOnly();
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

    private void exportCsv() {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(sec.getId() + "_timetable.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportSectionToCsv(dataStore, sec, getBaseEditParity(),
                        isCalendarWeekMode() ? parseWeekDateOrDefault() : null,
                        chooser.getSelectedFile());
                statusLabel.setText("Exported CSV: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportTxt() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("all_timetables.txt"));
        chooser.setFileFilter(new FileNameExtensionFilter("Text Files (*.txt)", "txt"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ExportService.exportAllSectionsToText(dataStore, getBaseEditParity(),
                        isCalendarWeekMode() ? parseWeekDateOrDefault() : null,
                        chooser.getSelectedFile());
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
                ExportService.exportAllSectionsToPdf(dataStore, getBaseEditParity(),
                        isCalendarWeekMode() ? parseWeekDateOrDefault() : null,
                        chooser.getSelectedFile());
                statusLabel.setText("Exported PDF: " + chooser.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "PDF Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void printCurrentSection() {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        try {
            sectionGridTable.print(JTable.PrintMode.FIT_WIDTH,
                    new java.text.MessageFormat("Timetable - " + sec.getDisplayName()),
                    new java.text.MessageFormat("Smart Timetable Generator"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Print failed: " + ex.getMessage(), "Print Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public final void refresh() {
        Object prevSec = sectionCombo.getSelectedItem();
        sectionCombo.removeAllItems();
        for (Section s : dataStore.getSectionsArray()) {
            sectionCombo.addItem(s.getId() + " | " + s.getDisplayName());
        }
        if (prevSec != null) {
            sectionCombo.setSelectedItem(prevSec);
        }

        Object prevTeacher = teacherCombo.getSelectedItem();
        teacherCombo.removeAllItems();
        for (Teacher t : dataStore.getTeachersArray()) {
            teacherCombo.addItem(t.getId() + " - " + t.getName());
        }
        if (prevTeacher != null) {
            teacherCombo.setSelectedItem(prevTeacher);
        }

        freeDayCombo.removeAllItems();
        for (Day d : Day.activeDays(dataStore.getConfig().getWorkingDays())) {
            freeDayCombo.addItem(d);
        }
        freePeriodCombo.removeAllItems();
        for (int p = 0; p < dataStore.getConfig().getPeriodsPerDay(); p++) {
            freePeriodCombo.addItem(dataStore.getConfig().getPeriodHeader(p));
        }

        updateWeekControlsState();
        refreshGridsOnly();
    }

    public void refreshGridsOnly() {
        updateWeekControlsState();
        undoBtn.setText("Undo (" + editor.getUndoCount() + ")");
        undoBtn.setEnabled(editor.canUndo());
        sectionGridModel.fireTableStructureChanged();
        teacherGridModel.fireTableStructureChanged();
        freeMatrixModel.fireTableStructureChanged();
        refreshFreeSlotLookup();
    }

    private void refreshFreeSlotLookup() {
        int d = freeDayCombo.getSelectedIndex();
        int p = freePeriodCombo.getSelectedIndex();
        if (d < 0 || p < 0) {
            return;
        }
        LocalDate weekDate = isCalendarWeekMode() ? parseWeekDateOrDefault() : null;
        WeekParity parity = getBaseEditParity();
        List<Teacher> freeTeachers = WeekResolver.findFreeTeachers(dataStore, parity, weekDate, d, p);
        List<Section> freeSections = WeekResolver.findFreeSections(dataStore, parity, weekDate, d, p);
        freeTeacherModel.setData(freeTeachers, parity, d);

        if (freeSections.isEmpty()) {
            freeSectionsArea.setText("No sections have a free period at this slot.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (Section s : freeSections) {
                sb.append(s.getId()).append(" (").append(s.getDisplayName()).append(")   ");
            }
            freeSectionsArea.setText(sb.toString());
        }
    }

    private void shiftWeek(int deltaWeeks) {
        LocalDate current = parseWeekDateOrDefault();
        weekDateField.setText(current.plusWeeks(deltaWeeks).toString());
        weekModeCombo.setSelectedIndex(2);
        refreshGridsOnly();
    }

    private void updateWeekControlsState() {
        boolean calendarMode = isCalendarWeekMode();
        weekDateField.setEnabled(calendarMode);
        prevWeekBtn.setEnabled(calendarMode);
        nextWeekBtn.setEnabled(calendarMode);
        TimetableConfig cfg = dataStore.getConfig();
        if (calendarMode) {
            LocalDate mon = WeekResolver.normalizeToMonday(parseWeekDateOrDefault());
            WeekParity resolved = WeekResolver.resolveParityForWeek(cfg, mon);
            activeWeekBadge.setText("Week of " + mon + " (" + (cfg.isAlternatingWeeksEnabled() ? resolved.getDisplayName() : "Standard") + ")");
        } else if (cfg.isAlternatingWeeksEnabled()) {
            activeWeekBadge.setText(getBaseEditParity().getDisplayName() + " (Base)");
        } else {
            activeWeekBadge.setText("Standard Weekly (Repeating)");
        }
    }

    private boolean isCalendarWeekMode() {
        return weekModeCombo.getSelectedIndex() == 2;
    }

    private WeekParity getBaseEditParity() {
        return weekModeCombo.getSelectedIndex() == 1 ? WeekParity.WEEK_B : WeekParity.WEEK_A;
    }

    private LocalDate parseWeekDateOrDefault() {
        try {
            return LocalDate.parse(weekDateField.getText().trim());
        } catch (Exception ex) {
            return dataStore.getConfig().getSemesterStartDate();
        }
    }

    private Section getSelectedSection() {
        int idx = sectionCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getSections().size()) {
            return null;
        }
        return dataStore.getSections().get(idx);
    }

    private Teacher getSelectedTeacher() {
        int idx = teacherCombo.getSelectedIndex();
        if (idx < 0 || idx >= dataStore.getTeachers().size()) {
            return null;
        }
        return dataStore.getTeachers().get(idx);
    }

    private class SectionGridModel extends AbstractTableModel {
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
                return "Day / Period";
            }
            return dataStore.getConfig().getPeriodHeader(col - 1);
        }

        @Override
        public Object getValueAt(int row, int col) {
            Day day = Day.activeDays(dataStore.getConfig().getWorkingDays())[row];
            if (col == 0) {
                if (isCalendarWeekMode()) {
                    LocalDate mon = WeekResolver.normalizeToMonday(parseWeekDateOrDefault());
                    return day.getShortName() + " " + mon.plusDays(row);
                }
                return day.getDisplayName();
            }
            Section sec = getSelectedSection();
            if (sec == null) {
                return "";
            }
            TimetableSlot[][] grid = isCalendarWeekMode()
                    ? WeekResolver.resolveSectionWeekGrid(dataStore, sec, parseWeekDateOrDefault())
                    : sec.getGrid(getBaseEditParity());
            if (grid == null || row >= grid.length || (col - 1) >= grid[row].length) {
                return "";
            }
            return grid[row][col - 1];
        }
    }

    private class SectionSlotRenderer extends DefaultTableCellRenderer {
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
            if (!(value instanceof TimetableSlot slot)) {
                c.setBackground(UiTheme.CELL_FREE);
                setText("");
                return c;
            }

            if (swapModeActive && row == pendingSwapDay && (col - 1) == pendingSwapPeriod) {
                c.setBackground(new Color(147, 197, 253));
            } else if (slot.getSlotKind() == TimetableSlot.SlotKind.HOLIDAY) {
                c.setBackground(UiTheme.CELL_HOLIDAY);
            } else if (slot.isBreakOrLunch()) {
                c.setBackground(UiTheme.CELL_BREAK);
            } else if (slot.isSubstituted()) {
                c.setBackground(UiTheme.CELL_SUB);
            } else if (!slot.isOccupiedTeachingSlot()) {
                c.setBackground(UiTheme.CELL_FREE);
            } else if (slot.getLabPart() > 0) {
                c.setBackground(UiTheme.CELL_LAB);
            } else if (slot.isKeySubject()) {
                c.setBackground(UiTheme.CELL_KEY_CORE);
            } else if (slot.getSubjectType() != null && slot.getSubjectType().name().equals("ELECTIVE")) {
                c.setBackground(UiTheme.CELL_ELECTIVE);
            } else {
                c.setBackground(UiTheme.CELL_CORE);
            }

            c.setForeground(UiTheme.TEXT_DARK);
            setFont(UiTheme.FONT_SMALL);
            if (slot.isOccupiedTeachingSlot()) {
                String lab = slot.getLabPart() > 0 ? " [Lab " + slot.getLabPart() + "/2]" : "";
                String sub = slot.isSubstituted() ? "[SUB] " : "";
                setText("<html><center><b>" + sub + slot.getSubjectCode() + lab + "</b><br>"
                        + slot.getSubjectName() + "<br><i>" + slot.getTeacherId() + "</i></center></html>");
            } else {
                setText("<html><center><b>" + slot.getDisplayLabel() + "</b></center></html>");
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
            if (col == 0) {
                return "Day / Period";
            }
            return dataStore.getConfig().getPeriodHeader(col - 1);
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
            String[][] grid = WeekResolver.buildTeacherScheduleGrid(
                    dataStore, t, getBaseEditParity(),
                    isCalendarWeekMode() ? parseWeekDateOrDefault() : null);
            return grid[row][col - 1];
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
                return "-";
            }
            LocalDate weekDate = isCalendarWeekMode() ? parseWeekDateOrDefault() : null;
            List<Teacher> free = WeekResolver.findFreeTeachers(dataStore, getBaseEditParity(), weekDate, row, p);
            return free.size() + " free";
        }
    }

    private class FreeTeacherListModel extends AbstractTableModel {
        private final String[] cols = {"ID", "Teacher Name", "Department", "Can Teach", "Day Load / Max"};
        private List<Teacher> teachers = new ArrayList<>();
        private WeekParity parity = WeekParity.WEEK_A;
        private int dayIdx = 0;

        void setData(List<Teacher> list, WeekParity parity, int dayIdx) {
            this.teachers = list;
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
