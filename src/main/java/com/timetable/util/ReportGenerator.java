package com.timetable.util;

import com.timetable.model.ClassSection;
import com.timetable.model.DataStore;
import com.timetable.model.Slot;
import com.timetable.model.Subject;
import com.timetable.model.Teacher;
import com.timetable.model.TimetableConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OOP CONCEPT: Wrapper classes, Autoboxing & Unboxing.
 * Uses Map<String, Integer> for teacher weekly workload and periods per standard,
 * computing total and average hours via Integer unboxing.
 */
public class ReportGenerator {
    public static class TeacherWorkloadRow {
        public final String teacherId;
        public final String teacherName;
        public final int weeklyHours;
        public final int maxDailyAllowed;
        public final int peakDailyHours;
        public final String standardBreakdown;

        public TeacherWorkloadRow(String teacherId, String teacherName, int weeklyHours,
                                  int maxDailyAllowed, int peakDailyHours, String standardBreakdown) {
            this.teacherId = teacherId;
            this.teacherName = teacherName;
            this.weeklyHours = weeklyHours;
            this.maxDailyAllowed = maxDailyAllowed;
            this.peakDailyHours = peakDailyHours;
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
        public double classUtilizationPercent;
    }

    public static UtilizationReport generateReport(DataStore store) {
        UtilizationReport report = new UtilizationReport();
        TimetableConfig config = store.getConfig();
        int days = config.getWorkingDays();
        int periods = config.getPeriodsPerDay();

        Map<String, Integer> hoursMap = new LinkedHashMap<>();
        Map<String, Integer> peakDayMap = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> standardMap = new LinkedHashMap<>();

        for (Teacher t : store.getTeachersArray()) {
            hoursMap.put(t.getId(), 0); // autoboxing
            peakDayMap.put(t.getId(), 0);
            standardMap.put(t.getId(), new LinkedHashMap<>());
        }

        int totalOccupied = 0;
        int totalCapacity = 0;

        for (ClassSection cls : store.getClassesArray()) {
            Slot[][] grid = cls.getTimetableGrid();
            for (int d = 0; d < days; d++) {
                Map<String, Integer> dayCounts = new LinkedHashMap<>();
                for (int p = 0; p < periods; p++) {
                    if (config.isBreakOrLunch(p)) {
                        continue;
                    }
                    totalCapacity++;
                    if (grid != null && d < grid.length && p < grid[d].length) {
                        Slot slot = grid[d][p];
                        if (slot != null && slot.isOccupiedTeachingSlot()) {
                            totalOccupied++;
                            String tid = slot.getTeacherId();
                            int prev = hoursMap.getOrDefault(tid, 0); // unboxing
                            hoursMap.put(tid, prev + 1); // autoboxing
                            dayCounts.put(tid, dayCounts.getOrDefault(tid, 0) + 1);

                            Map<String, Integer> perStd = standardMap.computeIfAbsent(tid, k -> new LinkedHashMap<>());
                            perStd.put(cls.getStandardLabel(), perStd.getOrDefault(cls.getStandardLabel(), 0) + 1);
                        }
                    }
                }
                for (Map.Entry<String, Integer> e : dayCounts.entrySet()) {
                    peakDayMap.put(e.getKey(), Math.max(peakDayMap.getOrDefault(e.getKey(), 0), e.getValue()));
                }
            }

            for (Map.Entry<String, String> assign : cls.getSubjectTeacherMap().entrySet()) {
                String code = assign.getKey();
                String tid = assign.getValue();
                Subject sub = store.findSubjectByCode(code);
                if (tid == null || tid.isBlank()) {
                    report.unassignedItems.add(cls.getStandardLabel() + " -> " + code + ": No teacher assigned.");
                } else if (sub != null) {
                    int req = cls.getRequiredPeriods(sub);
                    int placed = countPlaced(cls, code);
                    if (placed < req) {
                        report.unassignedItems.add(cls.getStandardLabel() + " -> " + sub.getName()
                                + ": Placed " + placed + " of " + req + " required periods.");
                    }
                }
            }
        }

        int totalHoursSum = 0;
        for (Teacher t : store.getTeachersArray()) {
            Integer hrsObj = hoursMap.getOrDefault(t.getId(), 0);
            int hrs = hrsObj.intValue(); // explicit unboxing
            report.teacherHoursMap.put(t.getId(), hrsObj);
            totalHoursSum += hrs;

            Map<String, Integer> perStd = standardMap.getOrDefault(t.getId(), new LinkedHashMap<>());
            StringBuilder bd = new StringBuilder();
            for (Map.Entry<String, Integer> e : perStd.entrySet()) {
                if (!bd.isEmpty()) {
                    bd.append(", ");
                }
                bd.append(e.getKey()).append(": ").append(e.getValue().intValue());
            }
            if (bd.isEmpty()) {
                bd.append("-");
            }
            report.workloadRows.add(new TeacherWorkloadRow(
                    t.getId(), t.getName(), hrs, t.getMaxPeriodsPerDay(),
                    peakDayMap.getOrDefault(t.getId(), 0), bd.toString()
            ));
        }

        report.totalWeeklyHours = totalHoursSum;
        int tCount = store.getTeachers().size();
        report.averageTeacherWeeklyHours = tCount > 0 ? (double) totalHoursSum / tCount : 0.0;
        report.totalTeachingSlotCapacity = totalCapacity;
        report.occupiedTeachingSlots = totalOccupied;
        report.classUtilizationPercent = totalCapacity > 0 ? (totalOccupied * 100.0) / totalCapacity : 0.0;
        return report;
    }

    private static int countPlaced(ClassSection cls, String code) {
        Slot[][] grid = cls.getTimetableGrid();
        if (grid == null) {
            return 0;
        }
        int count = 0;
        for (Slot[] row : grid) {
            for (Slot s : row) {
                if (s != null && s.isOccupiedTeachingSlot() && code.equalsIgnoreCase(s.getSubjectCode())) {
                    count++;
                }
            }
        }
        return count;
    }
}
