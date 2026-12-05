package com.timetable.ui;

import com.timetable.model.DataStore;
import com.timetable.model.Section;
import com.timetable.model.WeekParity;
import com.timetable.scheduler.ConstraintScheduler;
import com.timetable.scheduler.GenerationResult;
import com.timetable.util.ExportService;
import com.timetable.util.PersistenceManager;
import com.timetable.util.ReportGenerator;
import com.timetable.util.SampleDataFactory;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.IOException;

/**
 * Application entry point for Smart Timetable Generator.
 * Launches the modern Swing Desktop UI by default, or runs a console summary with '--cli'.
 */
public class Main {
    public static void main(String[] args) {
        DataStore store = new DataStore();
        PersistenceManager persistence = new PersistenceManager("data");

        if (persistence.hasSavedData()) {
            try {
                persistence.loadAll(store);
            } catch (IOException ex) {
                System.err.println("Could not load saved data, falling back to sample data: " + ex.getMessage());
                SampleDataFactory.populateSampleData(store);
            }
        } else {
            SampleDataFactory.populateSampleData(store);
            try {
                persistence.saveAll(store);
            } catch (IOException ignored) {
            }
        }

        if (args.length > 0 && "--cli".equalsIgnoreCase(args[0])) {
            runConsoleFallback(store, persistence);
            return;
        }

        SwingUtilities.invokeLater(() -> {
            try {
                for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                    if ("Nimbus".equals(info.getName())) {
                        UIManager.setLookAndFeel(info.getClassName());
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
            MainFrame frame = new MainFrame(store, persistence);
            frame.setVisible(true);
        });
    }

    private static void runConsoleFallback(DataStore store, PersistenceManager persistence) {
        System.out.println("=== Smart Timetable Generator (CLI Mode) ===");
        ConstraintScheduler scheduler = new ConstraintScheduler();
        GenerationResult result = scheduler.generate(store, System.out::println);
        System.out.println(result.getSummaryMessage());
        if (!result.getUnmetConstraints().isEmpty()) {
            System.out.println("Unmet Constraints:");
            for (String u : result.getUnmetConstraints()) {
                System.out.println(" - " + u);
            }
        }
        for (Section sec : store.getSectionsArray()) {
            System.out.println("\nSECTION: " + sec.getDisplayName());
            System.out.println(ExportService.formatSectionTextTable(store, sec, WeekParity.WEEK_A, null));
        }
        ReportGenerator.UtilizationReport report = ReportGenerator.generateReport(store);
        System.out.printf("Total Weekly Hours: %d | Avg/Teacher: %.1f | Section Utilization: %.1f%%%n",
                report.totalWeeklyHours, report.averageTeacherWeeklyHours, report.sectionUtilizationPercent);
        try {
            persistence.saveAll(store);
            System.out.println("Saved generated schedules to data/");
        } catch (IOException ex) {
            System.err.println("Failed to save: " + ex.getMessage());
        }
    }
}
