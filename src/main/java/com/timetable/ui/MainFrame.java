package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.scheduler.TimetableEditor;
import com.timetable.util.PersistenceManager;
import com.timetable.util.SampleDataFactory;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Objects;

/**
 * Main Swing Desktop Frame for Availability-Based Automatic Timetable Generator.
 * 6 numbered workflow tabs:
 *   1. Teachers & Availability
 *   2. Classes
 *   3. Check Availability
 *   4. Generate
 *   5. View & Adjust
 *   6. Export
 */
public class MainFrame extends JFrame {
    private final DataStore dataStore;
    private final PersistenceManager persistence;
    private final TimetableEditor editor = new TimetableEditor();

    private final TeachersPanel teachersPanel;
    private final ClassesPanel classesPanel;
    private final AvailabilityCheckPanel availabilityCheckPanel;
    private final GeneratePanel generatePanel;
    private final ViewAdjustPanel viewAdjustPanel;
    private final ExportPanel exportPanel;
    private final JLabel saveStatusLabel = new JLabel("Data synced");

    public MainFrame(DataStore dataStore, PersistenceManager persistence) {
        super("Smart Timetable Generator");
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.persistence = Objects.requireNonNull(persistence, "persistence must not be null");

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1300, 800);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        JPanel header = new JPanel(new BorderLayout(10, 4));
        header.setBackground(UiTheme.BG_HEADER);
        header.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JPanel titleBox = new JPanel(new BorderLayout());
        titleBox.setOpaque(false);
        JLabel title = new JLabel("Smart Timetable Generator");
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("Availability-Based Automatic Scheduler | 6-Step Workflow (Mon-Sat, Real-Time Schedule)");
        subtitle.setFont(UiTheme.FONT_SMALL);
        subtitle.setForeground(new Color(200, 214, 235));
        titleBox.add(title, BorderLayout.NORTH);
        titleBox.add(subtitle, BorderLayout.SOUTH);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        rightActions.setOpaque(false);
        saveStatusLabel.setFont(UiTheme.FONT_SMALL);
        saveStatusLabel.setForeground(new Color(187, 247, 208));

        JButton sampleBtn = UiTheme.secondaryButton("Load Sample Data");
        JButton infeasibleBtn = UiTheme.secondaryButton("Load Infeasible Demo");
        JButton saveBtn = UiTheme.primaryButton("Save All (CSV/JSON)");
        sampleBtn.addActionListener(e -> loadSampleDataset(false));
        infeasibleBtn.addActionListener(e -> loadSampleDataset(true));
        saveBtn.addActionListener(e -> saveAllData(true));

        rightActions.add(saveStatusLabel);
        rightActions.add(sampleBtn);
        rightActions.add(infeasibleBtn);
        rightActions.add(saveBtn);

        header.add(titleBox, BorderLayout.WEST);
        header.add(rightActions, BorderLayout.EAST);

        Runnable onDataChanged = this::handleAnyDataChanged;
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.FONT_BOLD);

        teachersPanel = new TeachersPanel(dataStore, onDataChanged);
        classesPanel = new ClassesPanel(dataStore, onDataChanged);
        availabilityCheckPanel = new AvailabilityCheckPanel(dataStore, () -> tabs.setSelectedIndex(3));
        generatePanel = new GeneratePanel(dataStore, editor, () -> {
            handleAnyDataChanged();
            tabs.setSelectedIndex(4); // Jump to View & Adjust after generating? No, stay or let user view! Actually staying on Step 4 lets them read diagnostics, so just refresh all panels.
        });
        // Fix: keep user on Generate tab so status & diagnostics remain visible after click!
        viewAdjustPanel = new ViewAdjustPanel(dataStore, editor, onDataChanged);
        exportPanel = new ExportPanel(dataStore);

        tabs.addTab("1. Teachers & Availability", teachersPanel);
        tabs.addTab("2. Classes", classesPanel);
        tabs.addTab("3. Check Availability", availabilityCheckPanel);
        tabs.addTab("4. Generate", generatePanel);
        tabs.addTab("5. View & Adjust", viewAdjustPanel);
        tabs.addTab("6. Export", exportPanel);

        tabs.addChangeListener(e -> {
            int idx = tabs.getSelectedIndex();
            if (idx == 2) {
                availabilityCheckPanel.refresh();
            } else if (idx == 3) {
                generatePanel.refresh();
            } else if (idx == 4) {
                viewAdjustPanel.refreshGridsOnly();
            } else if (idx == 5) {
                exportPanel.refresh();
            }
        });

        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                saveAllData(false);
                dispose();
                System.exit(0);
            }
        });
    }

    private void handleAnyDataChanged() {
        teachersPanel.refresh();
        classesPanel.refresh();
        availabilityCheckPanel.refresh();
        generatePanel.refresh();
        viewAdjustPanel.refresh();
        exportPanel.refresh();
        saveAllData(false);
    }

    private void loadSampleDataset(boolean infeasible) {
        String msg = infeasible
                ? "Load the deliberately INFEASIBLE demo dataset (T01/T06 have availability shortages)\n"
                  + "to demonstrate Step 3 availability checks?"
                : "Reset current data and load the feasible sample dataset\n"
                  + "(10 teachers, 3 levels, 8 classes, 12 subjects)?";
        int choice = JOptionPane.showConfirmDialog(this, msg, "Load Sample Dataset", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            if (infeasible) {
                SampleDataFactory.populateInfeasibleSampleData(dataStore);
            } else {
                SampleDataFactory.populateSampleData(dataStore);
            }
            editor.clearHistory();
            handleAnyDataChanged();
            saveStatusLabel.setText(infeasible ? "Infeasible demo loaded." : "Sample data loaded.");
        }
    }

    private void saveAllData(boolean showPopup) {
        try {
            persistence.saveAll(dataStore);
            saveStatusLabel.setText("Saved to data/");
            if (showPopup) {
                JOptionPane.showMessageDialog(this,
                        "Saved teachers, subjects, classes, schedule config, and timetable to data/.",
                        "Saved", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (IOException ex) {
            saveStatusLabel.setText("Save failed!");
            if (showPopup) {
                JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(),
                        "Save Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
