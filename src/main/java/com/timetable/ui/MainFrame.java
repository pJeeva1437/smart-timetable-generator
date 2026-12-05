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
 * Main Swing Desktop Frame for Smart Timetable Generator.
 */
public class MainFrame extends JFrame {
    private final DataStore dataStore;
    private final PersistenceManager persistence;
    private final TimetableEditor editor = new TimetableEditor();

    private final TimetableWorkspacePanel timetablePanel;
    private final TeachersPanel teachersPanel;
    private final SubjectsPanel subjectsPanel;
    private final SectionsPanel sectionsPanel;
    private final ReportsPanel reportsPanel;
    private final JLabel saveStatusLabel = new JLabel("Data synced");

    public MainFrame(DataStore dataStore, PersistenceManager persistence) {
        super("Smart Timetable Generator");
        this.dataStore = Objects.requireNonNull(dataStore, "dataStore must not be null");
        this.persistence = Objects.requireNonNull(persistence, "persistence must not be null");

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1260, 780);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        // Top Header Bar
        JPanel header = new JPanel(new BorderLayout(10, 4));
        header.setBackground(UiTheme.BG_HEADER);
        header.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JPanel titleBox = new JPanel(new BorderLayout());
        titleBox.setOpaque(false);
        JLabel title = new JLabel("Smart Timetable Generator");
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("Conflict-Free Multi-Level Scheduler (High School, UG, PG) | Week A/B & Substitution Support");
        subtitle.setFont(UiTheme.FONT_SMALL);
        subtitle.setForeground(new Color(200, 214, 235));
        titleBox.add(title, BorderLayout.NORTH);
        titleBox.add(subtitle, BorderLayout.SOUTH);

        JPanel rightActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        rightActions.setOpaque(false);
        saveStatusLabel.setFont(UiTheme.FONT_SMALL);
        saveStatusLabel.setForeground(new Color(187, 247, 208));

        JButton sampleBtn = UiTheme.secondaryButton("Load Sample Data");
        JButton saveBtn = UiTheme.primaryButton("Save All (CSV/JSON)");
        sampleBtn.addActionListener(e -> reloadSampleData());
        saveBtn.addActionListener(e -> saveAllData(true));

        rightActions.add(saveStatusLabel);
        rightActions.add(sampleBtn);
        rightActions.add(saveBtn);

        header.add(titleBox, BorderLayout.WEST);
        header.add(rightActions, BorderLayout.EAST);

        Runnable onDataChanged = this::handleAnyDataChanged;

        timetablePanel = new TimetableWorkspacePanel(dataStore, editor, onDataChanged);
        teachersPanel = new TeachersPanel(dataStore, onDataChanged);
        subjectsPanel = new SubjectsPanel(dataStore, onDataChanged);
        sectionsPanel = new SectionsPanel(dataStore, onDataChanged);
        reportsPanel = new ReportsPanel(dataStore);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.FONT_BOLD);
        tabs.addTab("Timetable & Generator", timetablePanel);
        tabs.addTab("Teachers", teachersPanel);
        tabs.addTab("Subjects", subjectsPanel);
        tabs.addTab("Classes & Sections", sectionsPanel);
        tabs.addTab("Reports & Analytics", reportsPanel);

        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == reportsPanel) {
                reportsPanel.refresh();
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
        subjectsPanel.refresh();
        sectionsPanel.refresh();
        timetablePanel.refresh();
        reportsPanel.refresh();
        saveAllData(false);
    }

    private void reloadSampleData() {
        int choice = JOptionPane.showConfirmDialog(this,
                "Reset current data and load the built-in sample dataset\n"
                        + "(8 teachers, 3 levels, 6 sections, 10 subjects)?",
                "Load Sample Data", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            SampleDataFactory.populateSampleData(dataStore);
            editor.clearHistory();
            handleAnyDataChanged();
            saveStatusLabel.setText("Sample data loaded & saved.");
        }
    }

    private void saveAllData(boolean showPopup) {
        try {
            persistence.saveAll(dataStore);
            saveStatusLabel.setText("Saved to data/");
            if (showPopup) {
                JOptionPane.showMessageDialog(this,
                        "Saved teachers, subjects, sections, holidays, substitutions, config, and timetables to data/.",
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
