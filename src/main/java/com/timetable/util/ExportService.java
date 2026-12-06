package com.timetable.util;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Slot;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Step 6: Export class-wise and teacher-wise timetables to CSV and printable TXT files,
 * including all computed daily period times.
 */
public class ExportService {
    private ExportService() {
    }

    public static void exportClassToCsv(DataStore store, ClassSection cls, File file) throws IOException {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        Slot[][] grid = cls.getTimetableGrid();

        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.print("Day");
            for (int p = 0; p < periods; p++) {
                out.print("," + escapeCsv(config.getPeriodHeader(p)));
            }
            out.println();

            for (int d = 0; d < days; d++) {
                out.print(escapeCsv(activeDays[d].getDisplayName()));
                for (int p = 0; p < periods; p++) {
                    out.print("," + escapeCsv(formatClassCell(config, grid, d, p)));
                }
                out.println();
            }
        }
    }

    public static void exportTeacherToCsv(DataStore store, Teacher teacher, File file) throws IOException {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        String[][] grid = ScheduleHelper.buildTeacherScheduleGrid(store, teacher);

        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.print("Day");
            for (int p = 0; p < periods; p++) {
                out.print("," + escapeCsv(config.getPeriodHeader(p)));
            }
            out.println();

            for (int d = 0; d < days; d++) {
                out.print(escapeCsv(activeDays[d].getDisplayName()));
                for (int p = 0; p < periods; p++) {
                    out.print("," + escapeCsv(grid[d][p]));
                }
                out.println();
            }
        }
    }

    public static void exportAllToCsv(DataStore store, File file) throws IOException {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);

        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.print("Type,Name,Day");
            for (int p = 0; p < periods; p++) {
                out.print("," + escapeCsv(config.getPeriodHeader(p)));
            }
            out.println();

            for (ClassSection cls : store.getClassesArray()) {
                Slot[][] grid = cls.getTimetableGrid();
                for (int d = 0; d < days; d++) {
                    out.print("CLASS," + escapeCsv(cls.getDisplayName()) + "," + escapeCsv(activeDays[d].getDisplayName()));
                    for (int p = 0; p < periods; p++) {
                        out.print("," + escapeCsv(formatClassCell(config, grid, d, p)));
                    }
                    out.println();
                }
            }

            for (Teacher t : store.getTeachersArray()) {
                String[][] grid = ScheduleHelper.buildTeacherScheduleGrid(store, t);
                for (int d = 0; d < days; d++) {
                    out.print("TEACHER," + escapeCsv(t.toString()) + "," + escapeCsv(activeDays[d].getDisplayName()));
                    for (int p = 0; p < periods; p++) {
                        out.print("," + escapeCsv(grid[d][p]));
                    }
                    out.println();
                }
            }
        }
    }

    public static void exportAllToText(DataStore store, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.print(buildFullPrintableText(store));
        }
    }

    public static String buildFullPrintableText(DataStore store) {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("AVAILABILITY-BASED SMART TIMETABLE GENERATOR - PRINTABLE SCHEDULES\n");
        sb.append("================================================================================\n\n");

        sb.append("CLASS-WISE TIMETABLES\n");
        sb.append("--------------------------------------------------------------------------------\n");
        for (ClassSection cls : store.getClassesArray()) {
            sb.append("CLASS: ").append(cls.getDisplayName()).append(" [").append(cls.getLevel().getDisplayName()).append("]\n");
            sb.append(formatClassTextTable(store, cls)).append("\n");
        }

        sb.append("TEACHER-WISE TIMETABLES\n");
        sb.append("--------------------------------------------------------------------------------\n");
        for (Teacher t : store.getTeachersArray()) {
            sb.append("TEACHER: ").append(t.getName()).append(" (").append(t.getId()).append(")\n");
            sb.append(formatTeacherTextTable(store, t)).append("\n");
        }
        return sb.toString();
    }

    public static String formatClassTextTable(DataStore store, ClassSection cls) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        Slot[][] grid = cls.getTimetableGrid();

        String[][] table = new String[days + 1][periods + 1];
        table[0][0] = "Day / Time";
        for (int p = 0; p < periods; p++) {
            table[0][p + 1] = config.getPeriodHeader(p);
        }
        for (int d = 0; d < days; d++) {
            table[d + 1][0] = activeDays[d].getDisplayName();
            for (int p = 0; p < periods; p++) {
                table[d + 1][p + 1] = formatClassCell(config, grid, d, p);
            }
        }
        return renderAsciiTable(table);
    }

    public static String formatTeacherTextTable(DataStore store, Teacher teacher) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        String[][] grid = ScheduleHelper.buildTeacherScheduleGrid(store, teacher);

        String[][] table = new String[days + 1][periods + 1];
        table[0][0] = "Day / Time";
        for (int p = 0; p < periods; p++) {
            table[0][p + 1] = config.getPeriodHeader(p);
        }
        for (int d = 0; d < days; d++) {
            table[d + 1][0] = activeDays[d].getDisplayName();
            for (int p = 0; p < periods; p++) {
                table[d + 1][p + 1] = grid[d][p];
            }
        }
        return renderAsciiTable(table);
    }

    private static String formatClassCell(TimetableConfig config, Slot[][] grid, int d, int p) {
        Slot slot = (grid != null && d < grid.length && p < grid[d].length) ? grid[d][p] : null;
        String timeRange = config.getSlotTimeRange(p);
        if (slot == null) {
            return "FREE";
        }
        if (slot.isBreakOrLunch()) {
            return config.getSlotShortName(p) + " " + timeRange;
        }
        if (slot.isOccupiedTeachingSlot()) {
            return slot.getDisplayLabel() + " [" + timeRange + "]";
        }
        return "FREE";
    }

    private static String renderAsciiTable(String[][] table) {
        int rows = table.length;
        int cols = table[0].length;
        int[] widths = new int[cols];
        for (String[] row : table) {
            for (int c = 0; c < cols; c++) {
                String val = row[c] != null ? row[c] : "";
                widths[c] = Math.min(28, Math.max(widths[c], val.length()));
            }
        }
        StringBuilder sep = new StringBuilder("+");
        for (int c = 0; c < cols; c++) {
            sep.append("-".repeat(widths[c] + 2)).append("+");
        }
        StringBuilder out = new StringBuilder();
        out.append(sep).append("\n");
        for (int r = 0; r < rows; r++) {
            out.append("|");
            for (int c = 0; c < cols; c++) {
                String val = table[r][c] != null ? table[r][c] : "";
                if (val.length() > widths[c]) {
                    val = val.substring(0, widths[c] - 1) + "~";
                }
                out.append(" ").append(String.format("%-" + widths[c] + "s", val)).append(" |");
            }
            out.append("\n");
            if (r == 0) {
                out.append(sep).append("\n");
            }
        }
        out.append(sep).append("\n");
        return out.toString();
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
