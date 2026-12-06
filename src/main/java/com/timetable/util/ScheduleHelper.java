package com.timetable.util;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Slot;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Helper for building Teacher-wise 2D schedule grids and Standard/Section assignment summaries.
 */
public class ScheduleHelper {
    public static class TeacherSummaryRow {
        public final String standardLabel;
        public final String classId;
        public final String levelName;
        public final String subjectCode;
        public final String subjectName;
        public final int periodsPerWeek;

        public TeacherSummaryRow(String standardLabel, String classId, String levelName,
                                 String subjectCode, String subjectName, int periodsPerWeek) {
            this.standardLabel = standardLabel;
            this.classId = classId;
            this.levelName = levelName;
            this.subjectCode = subjectCode;
            this.subjectName = subjectName;
            this.periodsPerWeek = periodsPerWeek;
        }
    }

    private ScheduleHelper() {
    }

    /**
     * Builds a 2D String[][] teacher schedule across ALL classes and levels.
     * Occupied cells show: "<StandardLabel> - <SubjectName>[Lab] | <HH:mm-HH:mm>".
     */
    public static String[][] buildTeacherScheduleGrid(DataStore store, Teacher teacher) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        String[][] grid = new String[days][periods];

        for (int d = 0; d < days; d++) {
            for (int p = 0; p < periods; p++) {
                String timeRange = config.getSlotTimeRange(p);
                if (config.isLunchSlot(p)) {
                    grid[d][p] = "LUNCH " + timeRange;
                } else if (config.isBreakSlot(p)) {
                    grid[d][p] = "BREAK " + timeRange;
                } else if (!teacher.isAvailable(d, p)) {
                    grid[d][p] = "NOT AVAILABLE";
                } else {
                    grid[d][p] = "FREE";
                }
            }
        }

        for (ClassSection cls : store.getClassesArray()) {
            Slot[][] secGrid = cls.getTimetableGrid();
            if (secGrid == null) {
                continue;
            }
            for (int d = 0; d < Math.min(days, secGrid.length); d++) {
                for (int p = 0; p < Math.min(periods, secGrid[d].length); p++) {
                    Slot slot = secGrid[d][p];
                    if (slot != null && slot.isOccupiedTeachingSlot()
                            && teacher.getId().equalsIgnoreCase(slot.getTeacherId())) {
                        String labTag = slot.getLabPart() > 0 ? " [Lab " + slot.getLabPart() + "/2]" : "";
                        String subjName = (slot.getSubjectName() != null && !slot.getSubjectName().isBlank())
                                ? (!slot.getSubjectCode().isBlank()
                                    ? slot.getSubjectName() + " (" + slot.getSubjectCode() + ")"
                                    : slot.getSubjectName())
                                : slot.getSubjectCode();
                        grid[d][p] = cls.getStandardLabel() + " - " + subjName + labTag
                                + " | " + config.getSlotTimeRange(p);
                    }
                }
            }
        }
        return grid;
    }

    /**
     * Summary table rows for Step 5 Teacher-wise view: standard/section -> subject -> periods/week.
     */
    public static List<TeacherSummaryRow> buildTeacherSummary(DataStore store, Teacher teacher) {
        List<TeacherSummaryRow> rows = new ArrayList<>();
        if (teacher == null) {
            return rows;
        }
        for (ClassSection cls : store.getClassesArray()) {
            for (Map.Entry<String, String> entry : cls.getSubjectTeacherMap().entrySet()) {
                if (teacher.getId().equalsIgnoreCase(entry.getValue())) {
                    String code = entry.getKey();
                    Subject sub = store.findSubjectByCode(code);
                    String subName = sub != null ? sub.getName() : code;
                    int periods = sub != null ? cls.getRequiredPeriods(sub) : 0;
                    rows.add(new TeacherSummaryRow(
                            cls.getStandardLabel(),
                            cls.getId(),
                            cls.getLevel().getDisplayName(),
                            code,
                            subName,
                            periods
                    ));
                }
            }
        }
        return rows;
    }
}
