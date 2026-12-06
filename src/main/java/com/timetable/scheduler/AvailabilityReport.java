package com.timetable.scheduler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of Step 3 (Check Availability) comparing teacher/class required periods
 * against teacher availability grids and class teaching slots.
 */
public class AvailabilityReport {
    public static class TeacherFeasibilityRow {
        public final String teacherId;
        public final String teacherName;
        public final String subjectsSummary;
        public final int requiredPeriods;
        public final int rawAvailableSlots;
        public final int effectiveCapacity;
        public final boolean ok;
        public final String statusMessage;

        public TeacherFeasibilityRow(String teacherId, String teacherName, String subjectsSummary,
                                     int requiredPeriods, int rawAvailableSlots, int effectiveCapacity,
                                     boolean ok, String statusMessage) {
            this.teacherId = teacherId;
            this.teacherName = teacherName;
            this.subjectsSummary = subjectsSummary;
            this.requiredPeriods = requiredPeriods;
            this.rawAvailableSlots = rawAvailableSlots;
            this.effectiveCapacity = effectiveCapacity;
            this.ok = ok;
            this.statusMessage = statusMessage;
        }
    }

    public static class ClassFeasibilityRow {
        public final String classId;
        public final String standardLabel;
        public final String levelName;
        public final int requiredPeriods;
        public final int availableTeachingSlots;
        public final int labBlocksNeeded;
        public final int availableLabPairs;
        public final boolean ok;
        public final String statusMessage;

        public ClassFeasibilityRow(String classId, String standardLabel, String levelName,
                                   int requiredPeriods, int availableTeachingSlots,
                                   int labBlocksNeeded, int availableLabPairs,
                                   boolean ok, String statusMessage) {
            this.classId = classId;
            this.standardLabel = standardLabel;
            this.levelName = levelName;
            this.requiredPeriods = requiredPeriods;
            this.availableTeachingSlots = availableTeachingSlots;
            this.labBlocksNeeded = labBlocksNeeded;
            this.availableLabPairs = availableLabPairs;
            this.ok = ok;
            this.statusMessage = statusMessage;
        }
    }

    public final List<TeacherFeasibilityRow> teacherRows = new ArrayList<>();
    public final List<ClassFeasibilityRow> classRows = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();
    public final Map<String, Integer> teacherRequiredMap = new LinkedHashMap<>();

    public boolean isAllPassed() {
        return warnings.isEmpty();
    }
}
