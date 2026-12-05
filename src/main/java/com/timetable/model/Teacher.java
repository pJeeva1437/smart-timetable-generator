package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * OOP CONCEPT: Class with getters/setters, 2D array (unavailableSlots),
 * and dual collection storage (ArrayList + String[]).
 * Represents a faculty member who can teach across multiple sections and levels.
 */
public class Teacher {
    public static final int MAX_DAYS = 6;
    public static final int MAX_PERIODS = 10;

    private String id;
    private String name;
    private Department department;
    private int maxPeriodsPerDay;

    // OOP CONCEPT: Collection stored both as ArrayList and as an array
    private ArrayList<String> teachableSubjects;
    private String[] teachableSubjectsArray;

    // OOP CONCEPT: 2D array representing teacher unavailability [dayIndex][periodIndex]
    // true = teacher is unavailable at that (day, period) slot
    private boolean[][] unavailableSlots;

    public Teacher(String id, String name, Department department, int maxPeriodsPerDay,
                   List<String> teachableSubjects) {
        this.id = id != null ? id.trim().toUpperCase() : "";
        this.name = name != null ? name.trim() : "";
        this.department = department != null ? department : Department.COMPUTER_SCIENCE;
        this.maxPeriodsPerDay = Math.max(1, maxPeriodsPerDay);
        this.teachableSubjects = new ArrayList<>();
        setTeachableSubjects(teachableSubjects);
        this.unavailableSlots = new boolean[MAX_DAYS][MAX_PERIODS];
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id != null ? id.trim().toUpperCase() : "";
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name.trim() : "";
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department != null ? department : Department.COMPUTER_SCIENCE;
    }

    public int getMaxPeriodsPerDay() {
        return maxPeriodsPerDay;
    }

    public void setMaxPeriodsPerDay(int maxPeriodsPerDay) {
        this.maxPeriodsPerDay = Math.max(1, maxPeriodsPerDay);
    }

    public ArrayList<String> getTeachableSubjects() {
        return new ArrayList<>(teachableSubjects);
    }

    public String[] getTeachableSubjectsArray() {
        return Arrays.copyOf(teachableSubjectsArray, teachableSubjectsArray.length);
    }

    public void setTeachableSubjects(List<String> subjects) {
        this.teachableSubjects.clear();
        if (subjects != null) {
            for (String code : subjects) {
                if (code != null && !code.isBlank()) {
                    String normalized = code.trim().toUpperCase();
                    if (!this.teachableSubjects.contains(normalized)) {
                        this.teachableSubjects.add(normalized);
                    }
                }
            }
        }
        this.teachableSubjectsArray = this.teachableSubjects.toArray(new String[0]);
    }

    public boolean canTeach(String subjectCode) {
        if (subjectCode == null) {
            return false;
        }
        return teachableSubjects.contains(subjectCode.trim().toUpperCase());
    }

    public boolean[][] getUnavailableSlots() {
        boolean[][] copy = new boolean[MAX_DAYS][MAX_PERIODS];
        for (int d = 0; d < MAX_DAYS; d++) {
            System.arraycopy(unavailableSlots[d], 0, copy[d], 0, MAX_PERIODS);
        }
        return copy;
    }

    public void setUnavailableSlots(boolean[][] slots) {
        this.unavailableSlots = new boolean[MAX_DAYS][MAX_PERIODS];
        if (slots == null) {
            return;
        }
        for (int d = 0; d < Math.min(MAX_DAYS, slots.length); d++) {
            if (slots[d] != null) {
                System.arraycopy(slots[d], 0, this.unavailableSlots[d], 0,
                        Math.min(MAX_PERIODS, slots[d].length));
            }
        }
    }

    public boolean isUnavailable(int dayIndex, int periodIndex) {
        if (dayIndex < 0 || dayIndex >= MAX_DAYS || periodIndex < 0 || periodIndex >= MAX_PERIODS) {
            return true;
        }
        return unavailableSlots[dayIndex][periodIndex];
    }

    public void setUnavailable(int dayIndex, int periodIndex, boolean unavailable) {
        if (dayIndex >= 0 && dayIndex < MAX_DAYS && periodIndex >= 0 && periodIndex < MAX_PERIODS) {
            unavailableSlots[dayIndex][periodIndex] = unavailable;
        }
    }

    /**
     * Returns a 2D String[][] view of teacher availability for display or export.
     */
    public String[][] toAvailabilityGrid(int days, int periods) {
        String[][] grid = new String[days][periods];
        for (int d = 0; d < days; d++) {
            for (int p = 0; p < periods; p++) {
                grid[d][p] = isUnavailable(d, p) ? "UNAVAILABLE" : "AVAILABLE";
            }
        }
        return grid;
    }

    @Override
    public String toString() {
        return id + " - " + name + " (" + department.getDisplayName() + ")";
    }
}
