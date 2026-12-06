package com.timetable.ui;

import com.timetable.exceptions.OverloadedTeacherException;
import com.timetable.exceptions.SectionClashException;
import com.timetable.exceptions.TeacherClashException;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.SubstitutionOverride;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableChange;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.util.ExportService;
import com.timetable.util.WeekResolver;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Section-wise Timetable Tab:
 * - Section dropdown & Week view selector (Base Week A, Base Week B, or Calendar Week)
 * - Real time headers ("P1 09:30-10:30", "BREAK 11:30-11:50", "LUNCH 13:50-14:30")
 * - Each cell shows Subject, Teacher name, and Period time
 * - Manual Slot Swap with clash validation + Stack-based UNDO + 1-Week Substitution + CSV/Print
 */
public class SectionViewPanel extends JPanel {
    private final DataStore dataStore;
    private final TimetableEditor editor;
    private final Runnable onDataChanged;

    private final JComboBox<String> sectionCombo = new JComboBox<>();
    private final JComboBox<String> weekModeCombo = new JComboBox<>(new String[]{
            "Base Repeating (Week A)", "Base Week B", "Specific Calendar Week"
    });
    private final JTextField weekDateField = new JTextField(LocalDate.of(2026, 1, 5).toString(), 9);
    private final JButton prevWeekBtn = UiTheme.secondaryButton("<");
    private final JButton nextWeekBtn = UiTheme.secondaryButton(">");
    private final JLabel activeWeekBadge = new JLabel("Standard Weekly");

    private final SectionGridModel sectionGridModel;
    private final JTable sectionGridTable;

    private final JButton swapModeBtn = UiTheme.secondaryButton("Select & Swap Two Slots");
    private final JButton undoBtn = UiTheme.secondaryButton("Undo (0)");
    private final JButton substituteBtn = UiTheme.secondaryButton("1-Week Substitution");
    private final JButton exportCsvBtn = UiTheme.secondaryButton("Export CSV");
    private final JButton printBtn = UiTheme.secondaryButton("Print");
    private final JLabel statusLabel = new JLabel("Tip: Click 'Select & Swap Two Slots', then click two cells to swap.");

    private int pendingSwapDay = -1;
    private int pendingSwapPeriod = -1;
    private boolean swapModeActive = false;

    public SectionViewPanel(DataStore dataStore, TimetableEditor editor, Runnable onDataChanged) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.onDataChanged = onDataChanged;
        this.sectionGridModel = new SectionGridModel();
        this.sectionGridTable = new JTable(sectionGridModel);

        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel topCard = new JPanel(new BorderLayout(6, 6));
        topCard.setBackground(UiTheme.BG_CARD);
        topCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        row1.setBackground(UiTheme.BG_CARD);
        row1.add(new JLabel("Section / Standard:"));
        sectionCombo.setPreferredSize(new Dimension(260, 28));
        row1.add(sectionCombo);
        row1.add(new JLabel("Week:"));
        row1.add(weekModeCombo);
        row1.add(prevWeekBtn);
        row1.add(weekDateField);
        row1.add(nextWeekBtn);
        activeWeekBadge.setFont(UiTheme.FONT_BOLD);
        activeWeekBadge.setForeground(UiTheme.PRIMARY_DARK);
        row1.add(activeWeekBadge);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        row2.setBackground(UiTheme.BG_CARD);
        row2.add(swapModeBtn);
        row2.add(undoBtn);
        row2.add(substituteBtn);
        row2.add(Box.createHorizontalStrut(10));
        row2.add(exportCsvBtn);
        row2.add(printBtn);

        topCard.add(row1, BorderLayout.NORTH);
        topCard.add(row2, BorderLayout.SOUTH);

        UiTheme.styleTable(sectionGridTable, 66);
        sectionGridTable.setCellSelectionEnabled(true);
        sectionGridTable.setDefaultRenderer(Object.class, new SectionSlotRenderer());

        JPanel bottomBar = new JPanel(new BorderLayout(8, 4));
        bottomBar.setBackground(UiTheme.BG_CARD);
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER_LIGHT),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        statusLabel.setFont(UiTheme.FONT_REGULAR);
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        legend.setBackground(UiTheme.BG_CARD);
        legend.add(legendChip("Key Core", UiTheme.CELL_KEY_CORE));
        legend.add(legendChip("Lab (2x)", UiTheme.CELL_LAB));
        legend.add(legendChip("Elective", UiTheme.CELL_ELECTIVE));
        legend.add(legendChip("Break/Lunch", UiTheme.CELL_BREAK));
        legend.add(legendChip("Holiday", UiTheme.CELL_HOLIDAY));
        legend.add(legendChip("Substituted", UiTheme.CELL_SUB));
        bottomBar.add(statusLabel, BorderLayout.CENTER);
        bottomBar.add(legend, BorderLayout.EAST);

        add(topCard, BorderLayout.NORTH);
        add(new JScrollPane(sectionGridTable), BorderLayout.CENTER);
        add(bottomBar, BorderLayout.SOUTH);

        wireEvents();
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
        sectionCombo.addActionListener(e -> {
            resetPendingSwap();
            sectionGridModel.fireTableStructureChanged();
        });
        weekModeCombo.addActionListener(e -> {
            resetPendingSwap();
            updateWeekControlsState();
            refreshGridOnly();
        });
        prevWeekBtn.addActionListener(e -> shiftWeek(-1));
        nextWeekBtn.addActionListener(e -> shiftWeek(1));
        weekDateField.addActionListener(e -> {
            updateWeekControlsState();
            refreshGridOnly();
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
            statusLabel.setText(swapModeActive
                    ? "SWAP MODE: Click first slot in the timetable grid."
                    : "Tip: Click 'Select & Swap Two Slots', then click two cells to swap.");
            sectionGridTable.repaint();
        });

        undoBtn.addActionListener(e -> performUndo());
        substituteBtn.addActionListener(e -> openSubstitutionDialog());
        exportCsvBtn.addActionListener(e -> exportCsv());
        printBtn.addActionListener(e -> printCurrentSection());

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
            statusLabel.setText("First slot selected: " + Day.values()[dayIdx].getShortName()
                    + " " + dataStore.getConfig().getSlotShortName(periodIdx) + ". Now click second slot.");
            sectionGridTable.repaint();
        } else {
            WeekParity parity = getBaseEditParity();
            try {
                editor.swapSlots(dataStore, sec, parity, pendingSwapDay, pendingSwapPeriod, dayIdx, periodIdx);
                statusLabel.setText("Swapped " + Day.values()[pendingSwapDay].getShortName()
                        + " " + dataStore.getConfig().getSlotShortName(pendingSwapPeriod)
                        + " <-> " + Day.values()[dayIdx].getShortName()
                        + " " + dataStore.getConfig().getSlotShortName(periodIdx)
                        + " in " + sec.getStandardLabel() + ".");
                onDataChanged.run();
            } catch (SectionClashException | TeacherClashException | OverloadedTeacherException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(),
                        "Clash Validation Error (" + ex.getClass().getSimpleName() + ")",
                        JOptionPane.ERROR_MESSAGE);
                statusLabel.setText("Swap rejected: " + ex.getMessage());
            } finally {
                resetPendingSwap();
                refreshGridOnly();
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
            statusLabel.setText("Undid: " + undone.getDescription());
            refreshGridOnly();
            onDataChanged.run();
        } else {
            statusLabel.setText("Nothing to undo.");
        }
    }

    private void openSubstitutionDialog() {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        int row = sectionGridTable.getSelectedRow();
        int col = sectionGridTable.getSelectedColumn();
        if (row < 0 || col <= 0) {
            JOptionPane.showMessageDialog(this, "Click a scheduled class period in the grid first.",
                    "Select Period", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        LocalDate monday = WeekResolver.normalizeToMonday(parseWeekDateOrDefault());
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
                    + " " + dataStore.getConfig().getPeriodHeader(periodIdx) + " for week " + monday + ".",
                    "No Free Teachers", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String[] options = new String[freeTeachers.size()];
        for (int i = 0; i < freeTeachers.size(); i++) {
            Teacher t = freeTeachers.get(i);
            options[i] = t.getId() + " - " + t.getName() + " (" + t.getDepartment().getDisplayName() + ")";
        }

        String chosen = (String) JOptionPane.showInputDialog(this,
                "1-week substitution for week starting " + monday
                        + "\nStandard: " + sec.getDisplayName() + " | " + day.getDisplayName()
                        + " " + dataStore.getConfig().getPeriodHeader(periodIdx)
                        + "\nCurrent: " + slot.getSubjectName() + " (" + slot.getTeacherName() + ")\n\nSelect Substitute Teacher:",
                "1-Week Teacher Substitution Override",
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (chosen == null) {
            return;
        }
        String subTeacherId = chosen.split(" - ")[0].trim();

        dataStore.getSubstitutionOverrides().removeIf(o ->
                monday.equals(WeekResolver.normalizeToMonday(o.getWeekStartDate()))
                        && o.getDay() == day && o.getPeriodIndex() == periodIdx
                        && o.getSectionId().equalsIgnoreCase(sec.getId()));

        String origTeacher = slot.isSubstituted() ? slot.getOriginalTeacherId() : slot.getTeacherId();
        dataStore.getSubstitutionOverrides().add(new SubstitutionOverride(
                monday, day, periodIdx, sec.getId(), origTeacher, subTeacherId, "1-Week Absence Override"));

        weekModeCombo.setSelectedIndex(2);
        refreshGridOnly();
        onDataChanged.run();
        statusLabel.setText("Added 1-week substitution for " + monday + " " + day.getShortName()
                + " " + dataStore.getConfig().getSlotShortName(periodIdx) + ": " + origTeacher + " -> " + subTeacherId);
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

    private void printCurrentSection() {
        Section sec = getSelectedSection();
        if (sec == null) {
            return;
        }
        try {
            sectionGridTable.print(JTable.PrintMode.FIT_WIDTH,
                    new MessageFormat("Timetable - " + sec.getDisplayName()),
                    new MessageFormat("Smart Timetable Generator"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Print failed: " + ex.getMessage(), "Print Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public final void refresh() {
        int prevIndex = sectionCombo.getSelectedIndex();
        sectionCombo.removeAllItems();
        for (Section s : dataStore.getSectionsArray()) {
            sectionCombo.addItem(s.getStandardLabel() + " (" + s.getId() + ")");
        }
        if (prevIndex >= 0 && prevIndex < sectionCombo.getItemCount()) {
            sectionCombo.setSelectedIndex(prevIndex);
        }
        refreshGridOnly();
    }

    public void refreshGridOnly() {
        updateWeekControlsState();
        undoBtn.setText("Undo (" + editor.getUndoCount() + ")");
        undoBtn.setEnabled(editor.canUndo());
        sectionGridModel.fireTableStructureChanged();
    }

    private void shiftWeek(int deltaWeeks) {
        LocalDate current = parseWeekDateOrDefault();
        weekDateField.setText(current.plusWeeks(deltaWeeks).toString());
        weekModeCombo.setSelectedIndex(2);
        refreshGridOnly();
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
                return "Day / Time";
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

            TimetableConfig cfg = dataStore.getConfig();
            int slotIdx = col - 1;
            String timeRange = cfg.getSlotTimeRange(slotIdx);

            if (swapModeActive && row == pendingSwapDay && slotIdx == pendingSwapPeriod) {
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
            if (slot.isBreakOrLunch()) {
                setText("<html><center><b>" + cfg.getSlotShortName(slotIdx) + "</b><br>" + timeRange + "</center></html>");
            } else if (slot.isOccupiedTeachingSlot()) {
                String lab = slot.getLabPart() > 0 ? " [Lab " + slot.getLabPart() + "/2]" : "";
                String sub = slot.isSubstituted() ? "[SUB] " : "";
                String teacherLabel = !slot.getTeacherName().isBlank() ? slot.getTeacherName() : slot.getTeacherId();
                setText("<html><center><b>" + sub + slot.getSubjectName() + lab + "</b><br>"
                        + teacherLabel + "<br><span style='color:#475569'>" + timeRange + "</span></center></html>");
            } else {
                setText("<html><center><b>" + slot.getDisplayLabel() + "</b><br><span style='color:#64748b'>"
                        + timeRange + "</span></center></html>");
            }
            return c;
        }
    }
}
