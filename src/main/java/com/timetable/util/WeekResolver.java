package com.timetable.util;

import com.timetable.model.DataStore;
import com.timetable.model.Day;
import com.timetable.model.Holiday;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.SubstitutionOverride;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Resolves effective timetables for any chosen calendar week:
 * - Repeating standard weekly schedule OR alternating Week A / Week B
 * - Date-based Holidays (non-destructive overlay)
 * - One-week Substitution Overrides (non-destructive overlay)
 * - Teacher-wise schedule matrix showing Standard & Section + Subject + Time
 * - Teacher Standard/Section assignment summary & Free-slot lookup
 */
public class WeekResolver {
    public static class TeacherStandardSummaryRow {
        public final String standardLabel;
        public final String sectionId;
        public final String levelName;
        public final String subjectCode;
        public final String subjectName;
        public final int periodsPerWeek;

        public TeacherStandardSummaryRow(String standardLabel, String sectionId, String levelName,
                                         String subjectCode, String subjectName, int periodsPerWeek) {
            this.standardLabel = standardLabel;
            this.sectionId = sectionId;
            this.levelName = levelName;
            this.subjectCode = subjectCode;
            this.subjectName = subjectName;
            this.periodsPerWeek = periodsPerWeek;
        }
    }

    private WeekResolver() {
    }

    public static LocalDate normalizeToMonday(LocalDate date) {
        if (date == null) {
            return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static WeekParity resolveParityForWeek(TimetableConfig config, LocalDate anyDateInWeek) {
        if (!config.isAlternatingWeeksEnabled()) {
            return WeekParity.WEEK_A;
        }
        LocalDate startMonday = normalizeToMonday(config.getSemesterStartDate());
        LocalDate targetMonday = normalizeToMonday(anyDateInWeek);
        long weeksBetween = ChronoUnit.WEEKS.between(startMonday, targetMonday);
        return (Math.floorMod(weeksBetween, 2L) == 0L) ? WeekParity.WEEK_A : WeekParity.WEEK_B;
    }

    public static TimetableSlot[][] resolveSectionWeekGrid(DataStore store, Section section, LocalDate weekDate) {
        TimetableConfig config = store.getConfig();
        LocalDate monday = normalizeToMonday(weekDate);
        WeekParity parity = resolveParityForWeek(config, monday);
        TimetableSlot[][] base = section.getGrid(parity);

        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        TimetableSlot[][] resolved = new TimetableSlot[days][periods];
        Day[] activeDays = Day.activeDays(days);

        for (int d = 0; d < days; d++) {
            LocalDate dayDate = monday.plusDays(d);
            Holiday holiday = findHoliday(store, dayDate);
            for (int p = 0; p < periods; p++) {
                TimetableSlot slot = (base != null && d < base.length && p < base[d].length && base[d][p] != null)
                        ? base[d][p].copy()
                        : TimetableSlot.freeSlot(activeDays[d], p, section.getId());

                if (holiday != null && !slot.isBreakOrLunch()) {
                    slot.setSlotKind(TimetableSlot.SlotKind.HOLIDAY);
                    slot.setSubjectCode("HOLIDAY");
                    slot.setSubjectName(holiday.getDescription());
                    slot.setTeacherId("");
                    slot.setTeacherName("");
                    slot.setHolidayReason(holiday.getDescription());
                } else if (slot.isOccupiedTeachingSlot()) {
                    SubstitutionOverride sub = findOverride(store, monday, activeDays[d], p, section.getId());
                    if (sub != null) {
                        Teacher subTeacher = store.findTeacherById(sub.getSubstituteTeacherId());
                        slot.setSubstituted(true);
                        slot.setOriginalTeacherId(slot.getTeacherId());
                        slot.setOriginalTeacherName(slot.getTeacherName());
                        slot.setTeacherId(sub.getSubstituteTeacherId());
                        slot.setTeacherName(subTeacher != null ? subTeacher.getName() : sub.getSubstituteTeacherId());
                    }
                }
                resolved[d][p] = slot;
            }
        }
        return resolved;
    }

    /**
     * Builds a 2D String[][] teacher schedule across ALL standards/sections.
     * Occupied cells contain: "<StandardLabel> - <SubjectName>[Lab] | <HH:mm-HH:mm>".
     */
    public static String[][] buildTeacherScheduleGrid(DataStore store, Teacher teacher,
                                                      WeekParity baseParity, LocalDate weekDate) {
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        String[][] grid = new String[days][periods];
        LocalDate monday = weekDate != null ? normalizeToMonday(weekDate) : null;

        for (int d = 0; d < days; d++) {
            Holiday holiday = monday != null ? findHoliday(store, monday.plusDays(d)) : null;
            for (int p = 0; p < periods; p++) {
                String timeRange = config.getSlotTimeRange(p);
                if (config.isLunchSlot(p)) {
                    grid[d][p] = "LUNCH " + timeRange;
                } else if (config.isBreakSlot(p)) {
                    grid[d][p] = "BREAK " + timeRange;
                } else if (holiday != null) {
                    grid[d][p] = "HOLIDAY (" + holiday.getDescription() + ")";
                } else if (teacher.isUnavailable(d, p)) {
                    grid[d][p] = "UNAVAILABLE (" + timeRange + ")";
                } else {
                    grid[d][p] = "FREE";
                }
            }
        }

        for (Section sec : store.getSectionsArray()) {
            TimetableSlot[][] secGrid = (monday != null)
                    ? resolveSectionWeekGrid(store, sec, monday)
                    : sec.getGrid(baseParity);
            if (secGrid == null) {
                continue;
            }
            for (int d = 0; d < Math.min(days, secGrid.length); d++) {
                for (int p = 0; p < Math.min(periods, secGrid[d].length); p++) {
                    TimetableSlot slot = secGrid[d][p];
                    if (slot != null && slot.isOccupiedTeachingSlot()
                            && teacher.getId().equalsIgnoreCase(slot.getTeacherId())) {
                        String labTag = slot.getLabPart() > 0 ? " [Lab " + slot.getLabPart() + "/2]" : "";
                        String subTag = slot.isSubstituted() ? "[SUB] " : "";
                        String subjName = (slot.getSubjectName() != null && !slot.getSubjectName().isBlank())
                                ? slot.getSubjectName() : slot.getSubjectCode();
                        grid[d][p] = subTag + sec.getStandardLabel() + " - " + subjName + labTag
                                + " | " + config.getSlotTimeRange(p);
                    }
                }
            }
        }
        return grid;
    }

    /**
     * Returns summary rows of every (Standard/Section -> Subject, Periods/Week) handled by a teacher.
     */
    public static List<TeacherStandardSummaryRow> buildTeacherSummary(DataStore store, Teacher teacher) {
        List<TeacherStandardSummaryRow> rows = new ArrayList<>();
        if (teacher == null) {
            return rows;
        }
        for (Section sec : store.getSectionsArray()) {
            for (Map.Entry<String, String> entry : sec.getSubjectTeacherMap().entrySet()) {
                if (teacher.getId().equalsIgnoreCase(entry.getValue())) {
                    String code = entry.getKey();
                    Subject sub = store.findSubjectByCode(code);
                    String subName = sub != null ? sub.getName() : code;
                    int periods = sub != null ? sec.getRequiredPeriods(sub) : 0;
                    rows.add(new TeacherStandardSummaryRow(
                            sec.getStandardLabel(),
                            sec.getId(),
                            sec.getLevel().getDisplayName(),
                            code,
                            subName,
                            periods
                    ));
                }
            }
        }
        return rows;
    }

    public static List<Teacher> findFreeTeachers(DataStore store, WeekParity baseParity, LocalDate weekDate,
                                                 int dayIdx, int periodIdx) {
        TimetableConfig config = store.getConfig();
        List<Teacher> free = new ArrayList<>();
        if (config.isBreakOrLunch(periodIdx)) {
            return free;
        }
        LocalDate monday = weekDate != null ? normalizeToMonday(weekDate) : null;
        if (monday != null && findHoliday(store, monday.plusDays(dayIdx)) != null) {
            return free;
        }

        for (Teacher teacher : store.getTeachersArray()) {
            if (teacher.isUnavailable(dayIdx, periodIdx)) {
                continue;
            }
            boolean busyAtSlot = false;
            int dayLoad = 0;
            for (Section sec : store.getSectionsArray()) {
                TimetableSlot[][] secGrid = (monday != null)
                        ? resolveSectionWeekGrid(store, sec, monday)
                        : sec.getGrid(baseParity);
                if (secGrid == null || dayIdx >= secGrid.length) {
                    continue;
                }
                for (int p = 0; p < secGrid[dayIdx].length; p++) {
                    TimetableSlot slot = secGrid[dayIdx][p];
                    if (slot != null && slot.isOccupiedTeachingSlot()
                            && teacher.getId().equalsIgnoreCase(slot.getTeacherId())) {
                        dayLoad++;
                        if (p == periodIdx) {
                            busyAtSlot = true;
                        }
                    }
                }
            }
            if (!busyAtSlot && dayLoad < teacher.getMaxPeriodsPerDay()) {
                free.add(teacher);
            }
        }
        return free;
    }

    public static List<Section> findFreeSections(DataStore store, WeekParity baseParity, LocalDate weekDate,
                                                 int dayIdx, int periodIdx) {
        TimetableConfig config = store.getConfig();
        List<Section> free = new ArrayList<>();
        if (config.isBreakOrLunch(periodIdx)) {
            return free;
        }
        LocalDate monday = weekDate != null ? normalizeToMonday(weekDate) : null;
        for (Section sec : store.getSectionsArray()) {
            TimetableSlot[][] secGrid = (monday != null)
                    ? resolveSectionWeekGrid(store, sec, monday)
                    : sec.getGrid(baseParity);
            if (secGrid != null && dayIdx < secGrid.length && periodIdx < secGrid[dayIdx].length) {
                TimetableSlot slot = secGrid[dayIdx][periodIdx];
                if (slot != null && slot.getSlotKind() == TimetableSlot.SlotKind.FREE) {
                    free.add(sec);
                }
            }
        }
        return free;
    }

    public static Holiday findHoliday(DataStore store, LocalDate date) {
        if (date == null) {
            return null;
        }
        for (Holiday h : store.getHolidays()) {
            if (date.equals(h.getDate())) {
                return h;
            }
        }
        return null;
    }

    public static SubstitutionOverride findOverride(DataStore store, LocalDate weekMonday,
                                                    Day day, int periodIdx, String sectionId) {
        for (SubstitutionOverride sub : store.getSubstitutionOverrides()) {
            if (weekMonday.equals(normalizeToMonday(sub.getWeekStartDate()))
                    && sub.getDay() == day
                    && sub.getPeriodIndex() == periodIdx
                    && sub.getSectionId().equalsIgnoreCase(sectionId)) {
                return sub;
            }
        }
        return null;
    }
}
