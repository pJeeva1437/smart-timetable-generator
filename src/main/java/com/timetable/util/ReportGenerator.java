package com.timetable.util;

import com.timetable.model.DataStore;
import com.timetable.model.Section;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;
import com.timetable.model.TimetableSlot;
import com.timetable.model.WeekParity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OOP CONCEPT: Wrapper classes, Autoboxing & Unboxing.
 * Uses Map<String, Integer> for teacher weekly hours and periods-per-standard,
 * computing totals and averages using Integer unboxing.
 */
public class ReportGenerator {
    public static class TeacherWorkloadRow {
        public final String teacherId;
        public final String teacherName;
        public final String department;
        public final int weekAHours;
        public final int weekBHours;
        public final double averageWeeklyHours;
        public final int maxDailyAllowed;
        public final int peakDailyHours;
        public final Map<String, Integer> periodsPerStandard;
        public final String standardBreakdown;

        public TeacherWorkloadRow(String teacherId, String teacherName, String department,
                                  int weekAHours, int weekBHours, double averageWeeklyHours,
                                  int maxDailyAllowed, int peakDailyHours,
                                  Map<String, Integer> periodsPerStandard, String standardBreakdown) {
            this.teacherId = teacherId;
            this.teacherName = teacherName;
            this.department = department;
            this.weekAHours = weekAHours;
            this.weekBHours = weekBHours;
            this.averageWeeklyHours = averageWeeklyHours;
            this.maxDailyAllowed = maxDailyAllowed;
            this.peakDailyHours = peakDailyHours;
            this.periodsPerStandard = periodsPerStandard;
            this.standardBreakdown = standardBreakdown;
        }
    }

    public static class UtilizationReport {
        public final List<TeacherWorkloadRow> workloadRows = new ArrayList<>();
        public final Map<String, Integer> teacherHoursMap = new LinkedHashMap<>();
        public final List<String> unassignedItems = new ArrayList<>();
        public int totalWeeklyHours;
        public double averageTeacherWeeklyHours;
        public int totalTeachingSlotCapacity;
        public int occupiedTeachingSlots;
        public int freeTeachingSlots;
        public double sectionUtilizationPercent;
        public double teacherCapacityUtilizationPercent;
    }

    public static UtilizationReport generateReport(DataStore store) {
        UtilizationReport report = new UtilizationReport();
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();
        boolean alt = config.isAlternatingWeeksEnabled();

        Map<String, Integer> weekAMap = new LinkedHashMap<>();
        Map<String, Integer> weekBMap = new LinkedHashMap<>();
        Map<String, Integer> peakDayMap = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> teacherStandardMap = new LinkedHashMap<>();

        for (Teacher t : store.getTeachersArray()) {
            weekAMap.put(t.getId(), 0);
            weekBMap.put(t.getId(), 0);
            peakDayMap.put(t.getId(), 0);
            teacherStandardMap.put(t.getId(), new LinkedHashMap<>());
        }

        int totalOccupiedA = 0;
        int totalCapacityA = 0;

        for (Section sec : store.getSectionsArray()) {
            TimetableSlot[][] gridA = sec.getWeekAGrid();
            TimetableSlot[][] gridB = sec.getWeekBGrid();

            for (int d = 0; d < days; d++) {
                Map<String, Integer> dayCountsA = new LinkedHashMap<>();
                Map<String, Integer> dayCountsB = new LinkedHashMap<>();
                for (int p = 0; p < periods; p++) {
                    if (config.isBreakOrLunch(p)) {
                        continue;
                    }
                    totalCapacityA++;
                    if (gridA != null && d < gridA.length && p < gridA[d].length) {
                        TimetableSlot slotA = gridA[d][p];
                        if (slotA != null && slotA.isOccupiedTeachingSlot()) {
                            totalOccupiedA++;
                            String tid = slotA.getTeacherId();
                            int prev = weekAMap.getOrDefault(tid, 0);
                            weekAMap.put(tid, prev + 1);
                            dayCountsA.put(tid, dayCountsA.getOrDefault(tid, 0) + 1);

                            Map<String, Integer> perStd = teacherStandardMap.computeIfAbsent(tid, k -> new LinkedHashMap<>());
                            perStd.put(sec.getStandardLabel(), perStd.getOrDefault(sec.getStandardLabel(), 0) + 1);
                        }
                    }
                    if (gridB != null && d < gridB.length && p < gridB[d].length) {
                        TimetableSlot slotB = gridB[d][p];
                        if (slotB != null && slotB.isOccupiedTeachingSlot()) {
                            String tid = slotB.getTeacherId();
                            int prevB = weekBMap.getOrDefault(tid, 0);
                            weekBMap.put(tid, prevB + 1);
                            dayCountsB.put(tid, dayCountsB.getOrDefault(tid, 0) + 1);
                        }
                    }
                }
                for (Map.Entry<String, Integer> e : dayCountsA.entrySet()) {
                    peakDayMap.put(e.getKey(), Math.max(peakDayMap.getOrDefault(e.getKey(), 0), e.getValue()));
                }
                for (Map.Entry<String, Integer> e : dayCountsB.entrySet()) {
                    peakDayMap.put(e.getKey(), Math.max(peakDayMap.getOrDefault(e.getKey(), 0), e.getValue()));
                }
            }

            for (Map.Entry<String, String> assign : sec.getSubjectTeacherMap().entrySet()) {
                String subCode = assign.getKey();
                String tId = assign.getValue();
                Subject sub = store.findSubjectByCode(subCode);
                if (tId == null || tId.isBlank()) {
                    report.unassignedItems.add(sec.getDisplayName() + " -> " + subCode + ": No teacher assigned.");
                    continue;
                }
                if (sub != null) {
                    int required = sec.getRequiredPeriods(sub);
                    int placed = countSubjectOccurrences(sec, sub, alt);
                    if (placed < required) {
                        report.unassignedItems.add(sec.getDisplayName() + " -> " + subCode + " (" + sub.getName()
                                + "): Placed " + placed + " of " + required + " required periods.");
                    }
                }
            }
        }

        for (Subject sub : store.getSubjectsArray()) {
            boolean used = false;
            for (Section sec : store.getSectionsArray()) {
                if (sec.getSubjectTeacherMap().containsKey(sub.getCode())) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                report.unassignedItems.add("Catalog Subject " + sub.getCode() + " (" + sub.getName()
                        + "): Not assigned to any section.");
            }
        }

        int totalHoursSum = 0;
        int totalTeacherMaxCap = 0;
        for (Teacher t : store.getTeachersArray()) {
            Integer wAObj = weekAMap.getOrDefault(t.getId(), 0);
            Integer wBObj = weekBMap.getOrDefault(t.getId(), 0);
            int wA = wAObj.intValue();
            int wB = wBObj.intValue();
            double avg = alt ? (wA + wB) / 2.0 : (double) wA;

            report.teacherHoursMap.put(t.getId(), (int) Math.round(avg));
            totalHoursSum += wA;

            int peak = peakDayMap.getOrDefault(t.getId(), 0);
            totalTeacherMaxCap += t.getMaxPeriodsPerDay() * days;

            Map<String, Integer> perStd = teacherStandardMap.getOrDefault(t.getId(), new LinkedHashMap<>());
            StringBuilder breakdown = new StringBuilder();
            for (Map.Entry<String, Integer> e : perStd.entrySet()) {
                if (!breakdown.isEmpty()) {
                    breakdown.append(", ");
                }
                breakdown.append(e.getKey()).append(": ").append(e.getValue().intValue());
            }
            if (breakdown.isEmpty()) {
                breakdown.append("-");
            }

            report.workloadRows.add(new TeacherWorkloadRow(
                    t.getId(), t.getName(), t.getDepartment().getDisplayName(),
                    wA, wB, avg, t.getMaxPeriodsPerDay(), peak, perStd, breakdown.toString()
            ));
        }

        report.totalWeeklyHours = totalHoursSum;
        int teacherCount = store.getTeachers().size();
        report.averageTeacherWeeklyHours = teacherCount > 0 ? (double) totalHoursSum / teacherCount : 0.0;
        report.totalTeachingSlotCapacity = totalCapacityA;
        report.occupiedTeachingSlots = totalOccupiedA;
        report.freeTeachingSlots = Math.max(0, totalCapacityA - totalOccupiedA);
        report.sectionUtilizationPercent = totalCapacityA > 0
                ? (totalOccupiedA * 100.0) / totalCapacityA : 0.0;
        report.teacherCapacityUtilizationPercent = totalTeacherMaxCap > 0
                ? (totalHoursSum * 100.0) / totalTeacherMaxCap : 0.0;

        return report;
    }

    private static int countSubjectOccurrences(Section sec, Subject sub, boolean alt) {
        WeekParity parity = (alt && sub.getWeekParity() == WeekParity.WEEK_B)
                ? WeekParity.WEEK_B
                : WeekParity.WEEK_A;
        TimetableSlot[][] grid = sec.getGrid(parity);
        if (grid == null) {
            return 0;
        }
        int count = 0;
        for (TimetableSlot[] row : grid) {
            for (TimetableSlot slot : row) {
                if (slot != null && slot.isOccupiedTeachingSlot()
                        && sub.getCode().equalsIgnoreCase(slot.getSubjectCode())) {
                    count++;
                }
            }
        }
        return count;
    }
}
