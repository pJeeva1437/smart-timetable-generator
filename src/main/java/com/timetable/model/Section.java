package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OOP CONCEPT: Class with 2D arrays (TimetableSlot[][] and String[][]),
 * Map<String, String> subject-to-teacher assignments, and ArrayList + String[] storage.
 * Represents an academic class/section (e.g. HIGH_SCHOOL Year 10 Section A).
 */
public class Section {
    private String id;
    private SchoolLevel level;
    private int year;
    private String sectionName;

    // Maps Subject Code -> Assigned Teacher ID ("" if unassigned)
    private LinkedHashMap<String, String> subjectTeacherMap;

    // OOP CONCEPT: Dual storage as ArrayList and String[]
    private ArrayList<String> subjectCodeList;
    private String[] subjectCodeArray;

    // OOP CONCEPT: 2D array grids (days x periods) for standard/Week A and alternating Week B
    private TimetableSlot[][] weekAGrid;
    private TimetableSlot[][] weekBGrid;

    public Section(String id, SchoolLevel level, int year, String sectionName) {
        this.level = level != null ? level : SchoolLevel.HIGH_SCHOOL;
        this.year = Math.max(1, year);
        this.sectionName = sectionName != null && !sectionName.isBlank()
                ? sectionName.trim().toUpperCase() : "A";
        this.id = (id != null && !id.isBlank()) ? id.trim().toUpperCase() : buildDefaultId(this.level, this.year, this.sectionName);
        this.subjectTeacherMap = new LinkedHashMap<>();
        this.subjectCodeList = new ArrayList<>();
        this.subjectCodeArray = new String[0];
        initEmptyGrids(6, 8, -1, -1);
    }

    public static String buildDefaultId(SchoolLevel level, int year, String sectionName) {
        String prefix = switch (level) {
            case HIGH_SCHOOL -> "HS";
            case UG -> "UG";
            case PG -> "PG";
        };
        return prefix + "-" + year + "-" + sectionName.trim().toUpperCase();
    }

    public final void initEmptyGrids(int days, int periods, int breakPeriodIndex, int lunchPeriodIndex) {
        Day[] activeDays = Day.activeDays(days);
        weekAGrid = new TimetableSlot[days][periods];
        weekBGrid = new TimetableSlot[days][periods];
        for (int d = 0; d < days; d++) {
            Day day = activeDays[d];
            for (int p = 0; p < periods; p++) {
                if (p == breakPeriodIndex) {
                    weekAGrid[d][p] = TimetableSlot.breakSlot(day, p, id, false);
                    weekBGrid[d][p] = TimetableSlot.breakSlot(day, p, id, false);
                } else if (p == lunchPeriodIndex) {
                    weekAGrid[d][p] = TimetableSlot.breakSlot(day, p, id, true);
                    weekBGrid[d][p] = TimetableSlot.breakSlot(day, p, id, true);
                } else {
                    weekAGrid[d][p] = TimetableSlot.freeSlot(day, p, id);
                    weekBGrid[d][p] = TimetableSlot.freeSlot(day, p, id);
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

    public void removeSubject(String subjectCode) {
        if (subjectCode == null) {
            return;
        }
        subjectTeacherMap.remove(subjectCode.trim().toUpperCase());
        syncSubjectCollections();
    }

    public void clearSubjects() {
        subjectTeacherMap.clear();
        syncSubjectCollections();
    }

    private void syncSubjectCollections() {
        this.subjectCodeList = new ArrayList<>(subjectTeacherMap.keySet());
        this.subjectCodeArray = this.subjectCodeList.toArray(new String[0]);
    }

    public TimetableSlot[][] getGrid(WeekParity parity) {
        return (parity == WeekParity.WEEK_B) ? weekBGrid : weekAGrid;
    }

    public void setGrid(WeekParity parity, TimetableSlot[][] grid) {
        if (parity == WeekParity.WEEK_B) {
            this.weekBGrid = grid;
        } else {
            this.weekAGrid = grid;
        }
    }

    /**
     * Converts the section's 2D TimetableSlot[][] grid into a 2D String[][] grid.
     */
    public String[][] toStringGrid(WeekParity parity) {
        TimetableSlot[][] grid = getGrid(parity);
        if (grid == null || grid.length == 0) {
            return new String[0][0];
        }
        String[][] textGrid = new String[grid.length][grid[0].length];
        for (int d = 0; d < grid.length; d++) {
            for (int p = 0; p < grid[d].length; p++) {
                TimetableSlot slot = grid[d][p];
                textGrid[d][p] = slot != null ? slot.getDisplayLabel() : "FREE";
            }
        }
        return textGrid;
    }

    // Getters & Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id != null ? id.trim().toUpperCase() : "";
    }

    public SchoolLevel getLevel() {
        return level;
    }

    public void setLevel(SchoolLevel level) {
        this.level = level != null ? level : SchoolLevel.HIGH_SCHOOL;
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

    public TimetableSlot[][] getWeekAGrid() {
        return weekAGrid;
    }

    public void setWeekAGrid(TimetableSlot[][] weekAGrid) {
        this.weekAGrid = weekAGrid;
    }

    public TimetableSlot[][] getWeekBGrid() {
        return weekBGrid;
    }

    public void setWeekBGrid(TimetableSlot[][] weekBGrid) {
        this.weekBGrid = weekBGrid;
    }

    public String getDisplayName() {
        return level.getDisplayName() + " - Year " + year + " - Sec " + sectionName + " (" + id + ")";
    }

    @Override
    public String toString() {
        return id + " (" + level.name() + " Y" + year + " " + sectionName + ")";
    }
}
