package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OOP CONCEPT: Class (ClassSection) with 2D array timetable grid (Slot[][]),
 * Map<String, String> subject-to-teacher assignments, and ArrayList + String[] storage.
 * Represents a class/section with a standard label (e.g., "8th Std A", "UG 2nd Year CSE A").
 */
public class ClassSection {
    private String id;
    private Level level;
    private int year;
    private String sectionName;
    private String standardLabel;

    // Maps Subject Code -> Assigned Teacher ID ("" if unassigned)
    private LinkedHashMap<String, String> subjectTeacherMap;
    // Optional per-class weekly periods override per subject code
    private LinkedHashMap<String, Integer> subjectPeriodsOverride;

    // OOP CONCEPT: Dual storage as ArrayList and String[]
    private ArrayList<String> subjectCodeList;
    private String[] subjectCodeArray;

    // OOP CONCEPT: 2D array timetable grid [dayIndex][slotIndex]
    private Slot[][] timetableGrid;

    public ClassSection(String id, Level level, int year, String sectionName, String standardLabel) {
        this.level = level != null ? level : Level.HIGH_SCHOOL;
        this.year = Math.max(1, year);
        this.sectionName = sectionName != null && !sectionName.isBlank()
                ? sectionName.trim().toUpperCase() : "A";
        this.id = (id != null && !id.isBlank()) ? id.trim().toUpperCase()
                : buildDefaultId(this.level, this.year, this.sectionName);
        this.standardLabel = (standardLabel != null && !standardLabel.isBlank())
                ? standardLabel.trim()
                : buildDefaultStandardLabel(this.level, this.year, this.sectionName);
        this.subjectTeacherMap = new LinkedHashMap<>();
        this.subjectPeriodsOverride = new LinkedHashMap<>();
        this.subjectCodeList = new ArrayList<>();
        this.subjectCodeArray = new String[0];
        initEmptyGrid(6, 8, 2, 5);
    }

    public static String buildDefaultId(Level level, int year, String sectionName) {
        String prefix = switch (level) {
            case HIGH_SCHOOL -> "HS";
            case UG -> "UG";
            case PG -> "PG";
        };
        return prefix + "-" + year + "-" + sectionName.trim().toUpperCase();
    }

    public static String buildDefaultStandardLabel(Level level, int year, String sectionName) {
        Level lvl = level != null ? level : Level.HIGH_SCHOOL;
        String sec = (sectionName != null && !sectionName.isBlank()) ? sectionName.trim().toUpperCase() : "A";
        String ord = switch (year) {
            case 1 -> "1st";
            case 2 -> "2nd";
            case 3 -> "3rd";
            default -> year + "th";
        };
        return switch (lvl) {
            case HIGH_SCHOOL -> ord + " Std " + sec;
            case UG -> "UG " + ord + " Year " + sec;
            case PG -> "PG " + ord + " Year " + sec;
        };
    }

    public final void initEmptyGrid(int days, int periods, int breakPeriodIndex, int lunchPeriodIndex) {
        Day[] activeDays = Day.activeDays(days);
        timetableGrid = new Slot[days][periods];
        for (int d = 0; d < days; d++) {
            Day day = activeDays[d];
            for (int p = 0; p < periods; p++) {
                if (p == breakPeriodIndex) {
                    timetableGrid[d][p] = Slot.breakSlot(day, p, id, false);
                } else if (p == lunchPeriodIndex) {
                    timetableGrid[d][p] = Slot.breakSlot(day, p, id, true);
                } else {
                    timetableGrid[d][p] = Slot.freeSlot(day, p, id);
                }
            }
        }
    }

    public void assignSubject(String subjectCode, String teacherId) {
        if (subjectCode == null || subjectCode.isBlank()) {
            return;
        }
        String code = subjectCode.trim().toUpperCase();
        String teacher = teacherId != null ? teacherId.trim().toUpperCase() : "";
        subjectTeacherMap.put(code, teacher);
        syncSubjectCollections();
    }

    public void assignSubject(String subjectCode, String teacherId, int periodsPerWeekOverride) {
        assignSubject(subjectCode, teacherId);
        if (subjectCode != null && !subjectCode.isBlank() && periodsPerWeekOverride > 0) {
            subjectPeriodsOverride.put(subjectCode.trim().toUpperCase(), periodsPerWeekOverride);
        }
    }

    public int getRequiredPeriods(Subject subject) {
        if (subject == null) {
            return 0;
        }
        Integer ov = subjectPeriodsOverride.get(subject.getCode().toUpperCase());
        return (ov != null && ov > 0) ? ov : subject.getPeriodsPerWeek();
    }

    public void setSubjectPeriodsOverrideMap(Map<String, Integer> overrides) {
        subjectPeriodsOverride.clear();
        if (overrides != null) {
            for (Map.Entry<String, Integer> e : overrides.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                    subjectPeriodsOverride.put(e.getKey().trim().toUpperCase(), e.getValue());
                }
            }
        }
    }

    public Map<String, Integer> getSubjectPeriodsOverrideMap() {
        return new LinkedHashMap<>(subjectPeriodsOverride);
    }

    public void removeSubject(String subjectCode) {
        if (subjectCode == null) {
            return;
        }
        String code = subjectCode.trim().toUpperCase();
        subjectTeacherMap.remove(code);
        subjectPeriodsOverride.remove(code);
        syncSubjectCollections();
    }

    private void syncSubjectCollections() {
        this.subjectCodeList = new ArrayList<>(subjectTeacherMap.keySet());
        this.subjectCodeArray = this.subjectCodeList.toArray(new String[0]);
    }

    public String[][] toStringGrid() {
        if (timetableGrid == null || timetableGrid.length == 0) {
            return new String[0][0];
        }
        String[][] textGrid = new String[timetableGrid.length][timetableGrid[0].length];
        for (int d = 0; d < timetableGrid.length; d++) {
            for (int p = 0; p < timetableGrid[d].length; p++) {
                Slot slot = timetableGrid[d][p];
                textGrid[d][p] = slot != null ? slot.getDisplayLabel() : "FREE";
            }
        }
        return textGrid;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id != null ? id.trim().toUpperCase() : "";
    }

    public Level getLevel() {
        return level;
    }

    public void setLevel(Level level) {
        this.level = level != null ? level : Level.HIGH_SCHOOL;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = Math.max(1, year);
    }

    public String getSectionName() {
        return sectionName;
    }

    public void setSectionName(String sectionName) {
        this.sectionName = sectionName != null ? sectionName.trim().toUpperCase() : "A";
    }

    public String getStandardLabel() {
        return standardLabel;
    }

    public void setStandardLabel(String standardLabel) {
        this.standardLabel = (standardLabel != null && !standardLabel.isBlank())
                ? standardLabel.trim()
                : buildDefaultStandardLabel(level, year, sectionName);
    }

    public Map<String, String> getSubjectTeacherMap() {
        return new LinkedHashMap<>(subjectTeacherMap);
    }

    public void setSubjectTeacherMap(Map<String, String> map) {
        this.subjectTeacherMap.clear();
        if (map != null) {
            for (Map.Entry<String, String> entry : map.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank()) {
                    String code = entry.getKey().trim().toUpperCase();
                    String tid = entry.getValue() != null ? entry.getValue().trim().toUpperCase() : "";
                    this.subjectTeacherMap.put(code, tid);
                }
            }
        }
        syncSubjectCollections();
    }

    public ArrayList<String> getSubjectCodeList() {
        return new ArrayList<>(subjectCodeList);
    }

    public String[] getSubjectCodeArray() {
        return Arrays.copyOf(subjectCodeArray, subjectCodeArray.length);
    }

    public Slot[][] getTimetableGrid() {
        return timetableGrid;
    }

    public void setTimetableGrid(Slot[][] timetableGrid) {
        this.timetableGrid = timetableGrid;
    }

    public String getDisplayName() {
        return standardLabel + " (" + id + ")";
    }

    @Override
    public String toString() {
        return standardLabel + " (" + id + ")";
    }
}
