package com.timetable.util;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Section;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Exports section-wise, teacher-wise, or all-section timetables to:
 * - CSV (.csv)
 * - Printable plain text (.txt)
 * - Pure-Java PDF 1.4 (.pdf) with landscape grid layout (zero external libraries required)
 */
public class ExportService {
    private ExportService() {
    }

    public static void exportSectionToCsv(DataStore store, Section section, WeekParity parity,
                                          LocalDate weekDate, File file) throws IOException {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        TimetableSlot[][] grid = weekDate != null
                ? WeekResolver.resolveSectionWeekGrid(store, section, weekDate)
                : section.getGrid(parity);

        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.print("Day");
            for (int p = 0; p < periods; p++) {
                out.print("," + escapeCsv(config.getPeriodHeader(p)));
            }
            out.println();

            LocalDate monday = weekDate != null ? WeekResolver.normalizeToMonday(weekDate) : null;
            for (int d = 0; d < days; d++) {
                String dayLabel = activeDays[d].getDisplayName();
                if (monday != null) {
                    dayLabel += " (" + monday.plusDays(d) + ")";
                }
                out.print(escapeCsv(dayLabel));
                for (int p = 0; p < periods; p++) {
                    String cell = formatSectionExportCell(config, grid, d, p);
                    out.print("," + escapeCsv(cell));
                }
                out.println();
            }
        }
    }

    public static void exportAllSectionsToText(DataStore store, WeekParity parity,
                                               LocalDate weekDate, File file) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            out.println("================================================================================");
            out.println("SMART TIMETABLE GENERATOR - PRINTABLE TIMETABLE REPORT");
            if (weekDate != null) {
                LocalDate mon = WeekResolver.normalizeToMonday(weekDate);
                out.println("Week Starting: " + mon + " (" + WeekResolver.resolveParityForWeek(store.getConfig(), mon).getDisplayName() + ")");
            } else {
                out.println("Schedule View: " + parity.getDisplayName());
            }
            out.println("================================================================================");
            out.println();

            for (Section sec : store.getSectionsArray()) {
                out.println("SECTION: " + sec.getDisplayName());
                out.println(formatSectionTextTable(store, sec, parity, weekDate));
                out.println();
            }

            out.println("--------------------------------------------------------------------------------");
            out.println("TEACHER-WISE SCHEDULES");
            out.println("--------------------------------------------------------------------------------");
            for (Teacher t : store.getTeachersArray()) {
                out.println("TEACHER: " + t.getId() + " - " + t.getName() + " (" + t.getDepartment().getDisplayName() + ")");
                out.println(formatTeacherTextTable(store, t, parity, weekDate));
                out.println();
            }
        }
    }

    public static String formatSectionTextTable(DataStore store, Section section, WeekParity parity, LocalDate weekDate) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        TimetableSlot[][] grid = weekDate != null
                ? WeekResolver.resolveSectionWeekGrid(store, section, weekDate)
                : section.getGrid(parity);

        String[][] table = new String[days + 1][periods + 1];
        table[0][0] = "Day / Period";
        for (int p = 0; p < periods; p++) {
            table[0][p + 1] = config.getPeriodHeader(p);
        }
        LocalDate monday = weekDate != null ? WeekResolver.normalizeToMonday(weekDate) : null;
        for (int d = 0; d < days; d++) {
            table[d + 1][0] = monday != null
                    ? activeDays[d].getShortName() + " " + monday.plusDays(d).toString().substring(5)
                    : activeDays[d].getDisplayName();
            for (int p = 0; p < periods; p++) {
                table[d + 1][p + 1] = formatSectionExportCell(config, grid, d, p);
            }
        }
        return renderAsciiTable(table);
    }

    public static String formatTeacherTextTable(DataStore store, Teacher teacher, WeekParity parity, LocalDate weekDate) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        String[][] grid = WeekResolver.buildTeacherScheduleGrid(store, teacher, parity, weekDate);

        String[][] table = new String[days + 1][periods + 1];
        table[0][0] = "Day / Period";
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

    /**
     * Generates a genuine PDF 1.4 document in landscape A4 (842 x 595 pt) containing all sections.
     */
    public static void exportAllSectionsToPdf(DataStore store, WeekParity parity,
                                              LocalDate weekDate, File file) throws IOException {
        List<String> pageStreams = new ArrayList<>();
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        Day[] activeDays = Day.activeDays(days);
        LocalDate monday = weekDate != null ? WeekResolver.normalizeToMonday(weekDate) : null;

        Section[] sections = store.getSectionsArray();
        if (sections.length == 0) {
            pageStreams.add("BT /F1 14 Tf 50 520 Td (No sections configured in Smart Timetable Generator.) Tj ET");
        } else {
            for (Section sec : sections) {
                StringBuilder sb = new StringBuilder();
                // Title & subtitle
                sb.append("BT /F2 14 Tf 36 555 Td (Smart Timetable Generator - ")
                        .append(escapePdf(sec.getDisplayName())).append(") Tj ET\n");

                String subTitle = monday != null
                        ? "Week Starting: " + monday + " (" + WeekResolver.resolveParityForWeek(config, monday).getDisplayName() + ")"
                        : "Schedule Mode: " + parity.getDisplayName();
                sb.append("BT /F1 10 Tf 36 538 Td (").append(escapePdf(subTitle)).append(") Tj ET\n");

                TimetableSlot[][] grid = monday != null
                        ? WeekResolver.resolveSectionWeekGrid(store, sec, monday)
                        : sec.getGrid(parity);

                double tableLeft = 36.0;
                double tableTop = 515.0;
                double dayColW = 86.0;
                double periodColW = (770.0 - dayColW) / periods;
                double rowH = 58.0;

                // Header row background
                sb.append("0.91 0.94 0.98 rg ")
                        .append(tableLeft).append(" ").append(tableTop - 28).append(" ")
                        .append(dayColW + periodColW * periods).append(" 28 re f\n");
                sb.append("0 0 0 rg 0.6 w\n");

                // Header border & labels
                drawPdfCell(sb, tableLeft, tableTop - 28, dayColW, 28, "Day / Period", true);
                for (int p = 0; p < periods; p++) {
                    drawPdfCell(sb, tableLeft + dayColW + p * periodColW, tableTop - 28, periodColW, 28,
                            config.getPeriodHeader(p), true);
                }

                // Data rows
                for (int d = 0; d < days; d++) {
                    double y = tableTop - 28 - (d + 1) * rowH;
                    String dayText = monday != null
                            ? activeDays[d].getShortName() + " " + monday.plusDays(d)
                            : activeDays[d].getDisplayName();
                    drawPdfCell(sb, tableLeft, y, dayColW, rowH, dayText, true);

                    for (int p = 0; p < periods; p++) {
                        double x = tableLeft + dayColW + p * periodColW;
                        TimetableSlot slot = (grid != null && d < grid.length && p < grid[d].length)
                                ? grid[d][p] : null;
                        if (slot != null && slot.isBreakOrLunch()) {
                            sb.append("0.96 0.95 0.90 rg ").append(x).append(" ").append(y).append(" ")
                                    .append(periodColW).append(" ").append(rowH).append(" re f\n0 0 0 rg\n");
                        } else if (slot != null && slot.isKeySubject()) {
                            sb.append("0.92 0.96 1.00 rg ").append(x).append(" ").append(y).append(" ")
                                    .append(periodColW).append(" ").append(rowH).append(" re f\n0 0 0 rg\n");
                        }
                        String label = formatSectionExportCell(config, grid, d, p);
                        drawPdfCell(sb, x, y, periodColW, rowH, label, false);
                    }
                }
                pageStreams.add(sb.toString());
            }
        }

        writeSimplePdf(file, pageStreams, 842, 595);
    }

    private static String formatSectionExportCell(TimetableConfig config, TimetableSlot[][] grid, int d, int p) {
        TimetableSlot slot = (grid != null && d < grid.length && p < grid[d].length) ? grid[d][p] : null;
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
        return slot.getDisplayLabel();
    }

    private static void drawPdfCell(StringBuilder sb, double x, double y, double w, double h,
                                    String text, boolean bold) {
        sb.append("0.75 0.78 0.82 RG ").append(x).append(" ").append(y).append(" ")
                .append(w).append(" ").append(h).append(" re S\n");
        String font = bold ? "/F2" : "/F1";
        int fontSize = bold ? 8 : 7;
        List<String> lines = wrapText(text, Math.max(8, (int) (w / 4.6)));
        double textY = y + h - 14;
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            sb.append("0.1 0.1 0.15 rg BT ").append(font).append(" ").append(fontSize).append(" Tf ")
                    .append(x + 4).append(" ").append(textY - i * 11).append(" Td (")
                    .append(escapePdf(lines.get(i))).append(") Tj ET\n");
        }
    }

    private static List<String> wrapText(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) {
            lines.add("");
            return lines;
        }
        String remaining = text.trim();
        while (remaining.length() > maxChars) {
            int split = remaining.lastIndexOf(' ', maxChars);
            if (split <= 0) {
                split = maxChars;
            }
            lines.add(remaining.substring(0, split).trim());
            remaining = remaining.substring(split).trim();
        }
        if (!remaining.isEmpty()) {
            lines.add(remaining);
        }
        return lines;
    }

    private static void writeSimplePdf(File file, List<String> pageStreams, int width, int height) throws IOException {
        // Build PDF objects: 1=Catalog, 2=Pages, 3=Helvetica, 4=Helvetica-Bold, then (Page, Content) pairs
        List<byte[]> objects = new ArrayList<>();
        int pageCount = pageStreams.size();
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            int pageObjId = 5 + i * 2;
            kids.append(pageObjId).append(" 0 R ");
        }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));
        objects.add(("<< /Type /Pages /Kids [ " + kids + "] /Count " + pageCount + " >>").getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.US_ASCII));

        for (int i = 0; i < pageCount; i++) {
            int contentObjId = 6 + i * 2;
            String pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + width + " " + height + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> "
                    + "/Contents " + contentObjId + " 0 R >>";
            objects.add(pageDict.getBytes(StandardCharsets.US_ASCII));

            byte[] streamBytes = pageStreams.get(i).getBytes(StandardCharsets.US_ASCII);
            ByteArrayOutputStream contentObj = new ByteArrayOutputStream();
            String header = "<< /Length " + streamBytes.length + " >>\nstream\n";
            contentObj.write(header.getBytes(StandardCharsets.US_ASCII));
            contentObj.write(streamBytes);
            contentObj.write("\nendstream".getBytes(StandardCharsets.US_ASCII));
            objects.add(contentObj.toByteArray());
        }

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        pdf.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.size());
            pdf.write(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
            pdf.write(objects.get(i));
            pdf.write("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }
        int xrefOffset = pdf.size();
        pdf.write(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.US_ASCII));
        pdf.write("0000000000 65535 f \n".getBytes(StandardCharsets.US_ASCII));
        for (int off : offsets) {
            pdf.write(String.format("%010d 00000 n \n", off).getBytes(StandardCharsets.US_ASCII));
        }
        pdf.write(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n"
                + xrefOffset + "\n%%EOF\n").getBytes(StandardCharsets.US_ASCII));

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(pdf.toByteArray());
        }
    }

    private static String escapePdf(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c == '(' || c == ')' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static String renderAsciiTable(String[][] table) {
        int rows = table.length;
        int cols = table[0].length;
        int[] widths = new int[cols];
        for (String[] row : table) {
            for (int c = 0; c < cols; c++) {
                String val = row[c] != null ? row[c] : "";
                widths[c] = Math.min(26, Math.max(widths[c], val.length()));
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
