package com.timetable.ui;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.TimetableConfig;
import com.timetable.scheduler.AvailabilityReport;
import com.timetable.scheduler.ConstraintScheduler;
import com.timetable.scheduler.GenerationResult;
import com.timetable.scheduler.GenerationThread;
import com.timetable.scheduler.TimetableEditor;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalTime;
import java.util.Objects;

/**
 * STEP 4 - GENERATE
 * - One primary button: "Generate Timetable" running in background GenerationThread with progress bar
 * - Editable Schedule Settings (start time, period length, break/lunch positions and lengths)
 * - Reports exact failures & suggested fixes if any subject cannot be placed
 */
public class GeneratePanel extends JPanel {
    private final DataStore dataStore;
    private final TimetableEditor editor;
    private final Runnable onGenerated;

    private final JButton generateBtn = UiTheme.primaryButton("Generate Timetable");
    private final JButton settingsBtn = UiTheme.secondaryButton("Schedule Settings");
    private final JLabel scheduleSummaryLabel = new JLabel();
    private final JLabel feasibilityStatusLabel = new JLabel();
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel statusLabel = new JLabel("Ready to generate.");
    private final JTextArea outputLog = new JTextArea(16, 60);

    private boolean isGenerating = false;

    public GeneratePanel(DataStore dataStore, TimetableEditor editor, Runnable onGenerated) {
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.onGenerated = onGenerated;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG_APP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        buildUi();
        refresh();
    }

    private void buildUi() {
        JPanel topCard = new JPanel(new BorderLayout(8, 8));
        topCard.setBackground(UiTheme.BG_CARD);
        topCard.setBorder(UiTheme.cardBorder("Step 4: Generate Clash-Free Timetable"));

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        btnBar.setBackground(UiTheme.BG_CARD);
        generateBtn.setBackground(UiTheme.ACCENT_GREEN);
        btnBar.add(generateBtn);
        btnBar.add(settingsBtn);
        btnBar.add(feasibilityStatusLabel);

        scheduleSummaryLabel.setFont(UiTheme.FONT_SMALL);
        scheduleSummaryLabel.setForeground(UiTheme.PRIMARY_DARK);
        scheduleSummaryLabel.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));

        JPanel progressRow = new JPanel(new BorderLayout(10, 4));
        progressRow.setBackground(UiTheme.BG_CARD);
        statusLabel.setFont(UiTheme.FONT_BOLD);
        progressBar.setPreferredSize(new Dimension(240, 20));
        progressBar.setVisible(false);
        progressRow.add(statusLabel, BorderLayout.CENTER);
        progressRow.add(progressBar, BorderLayout.EAST);

        topCard.add(btnBar, BorderLayout.NORTH);
        topCard.add(scheduleSummaryLabel, BorderLayout.CENTER);
        topCard.add(progressRow, BorderLayout.SOUTH);

        outputLog.setEditable(false);
        outputLog.setFont(UiTheme.FONT_REGULAR);
        outputLog.setLineWrap(true);
        outputLog.setWrapStyleWord(true);
        JPanel logCard = new JPanel(new BorderLayout());
        logCard.setBackground(UiTheme.BG_CARD);
        logCard.setBorder(UiTheme.cardBorder("Generation Output & Constraint Diagnostics"));
        logCard.add(new JScrollPane(outputLog), BorderLayout.CENTER);

        add(topCard, BorderLayout.NORTH);
        add(logCard, BorderLayout.CENTER);

        generateBtn.addActionListener(e -> onGenerateClicked());
        settingsBtn.addActionListener(e -> openSettingsDialog());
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

        AvailabilityReport avail = new ConstraintScheduler().checkAvailability(dataStore);
        if (avail.isAllPassed()) {
            feasibilityStatusLabel.setText("Step 3 Check: PASSED");
            feasibilityStatusLabel.setForeground(UiTheme.ACCENT_GREEN);
        } else {
            feasibilityStatusLabel.setText("Step 3 Check: " + avail.warnings.size() + " WARNING(S)");
            feasibilityStatusLabel.setForeground(UiTheme.ACCENT_RED);
        }
        feasibilityStatusLabel.setFont(UiTheme.FONT_BOLD);
    }

    private void onGenerateClicked() {
        if (isGenerating) {
            return;
        }
        AvailabilityReport avail = new ConstraintScheduler().checkAvailability(dataStore);
        if (!avail.isAllPassed()) {
            StringBuilder warn = new StringBuilder("Availability checks found issues in Step 3:\n\n");
            for (int i = 0; i < Math.min(5, avail.warnings.size()); i++) {
                warn.append(" - ").append(avail.warnings.get(i)).append("\n");
            }
            if (avail.warnings.size() > 5) {
                warn.append(" ...and ").append(avail.warnings.size() - 5).append(" more.\n");
            }
            warn.append("\nAttempt partial generation anyway?");
            int choice = JOptionPane.showConfirmDialog(this, warn.toString(),
                    "Availability Check Warning", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
        }

        isGenerating = true;
        generateBtn.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        statusLabel.setText("Generating timetable in background thread...");
        outputLog.setText("Starting GenerationThread...\n");

        GenerationThread worker = new GenerationThread(
                dataStore,
                msg -> SwingUtilities.invokeLater(() -> {
                    statusLabel.setText(msg);
                    outputLog.append(msg + "\n");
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
            sb.append("\nFAILED / UNMET CONSTRAINTS:\n");
            for (String u : result.getUnmetConstraints()) {
                sb.append(" - ").append(u).append("\n");
            }
        }
        if (!result.getWarnings().isEmpty()) {
            sb.append("\nKEY SUBJECT PLACEMENT NOTES:\n");
            for (String w : result.getWarnings()) {
                sb.append(" - ").append(w).append("\n");
            }
        }
        outputLog.setText(sb.toString());

        refresh();
        onGenerated.run();
    }

    private void openSettingsDialog() {
        TimetableConfig cfg = dataStore.getConfig();
        JDialog dlg = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Daily Schedule Settings", true);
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

        addRow(form, gc, 0, "Working Days (5=Mon-Fri, 6=Mon-Sat):", daysField);
        addRow(form, gc, 1, "Teaching Periods Per Day (3-9):", teachPeriodsField);
        addRow(form, gc, 2, "Day Start Time (HH:mm, e.g. 09:30):", startTimeField);
        addRow(form, gc, 3, "Period Length (minutes, e.g. 60):", periodLenField);
        addRow(form, gc, 4, "Short Break After Teaching Period # (0=none):", breakAfterField);
        addRow(form, gc, 5, "Short Break Length (minutes, e.g. 20):", breakLenField);
        addRow(form, gc, 6, "Lunch After Teaching Period # (0=none):", lunchAfterField);
        addRow(form, gc, 7, "Lunch Length (minutes, e.g. 40):", lunchLenField);
        addRow(form, gc, 8, "Morning Cutoff Slot Index (1-based):", morningField);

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

                cfg.setWorkingDays(days);
                cfg.setTeachingPeriodsPerDay(teachPeriods);
                cfg.setDayStartTime(start);
                cfg.setPeriodLengthMinutes(periodLen);
                cfg.setBreakAfterTeachingPeriod(breakAfter);
                cfg.setBreakDurationMinutes(breakLen);
                cfg.setLunchAfterTeachingPeriod(lunchAfter);
                cfg.setLunchDurationMinutes(lunchLen);
                cfg.setMorningPeriodCutoff(morning);

                for (ClassSection cls : dataStore.getClassesArray()) {
                    cls.initEmptyGrid(cfg.getWorkingDays(), cfg.getPeriodsPerDay(),
                            cfg.getBreakPeriodIndex(), cfg.getLunchPeriodIndex());
                }
                editor.clearHistory();
                refresh();
                onGenerated.run();
                statusLabel.setText("Schedule settings updated. Click 'Generate Timetable'.");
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

    private void addRow(JPanel panel, GridBagConstraints gc, int row, String label, Component comp) {
        gc.gridwidth = 1;
        gc.gridx = 0;
        gc.gridy = row;
        panel.add(new JLabel(label), gc);
        gc.gridx = 1;
        panel.add(comp, gc);
    }
}
