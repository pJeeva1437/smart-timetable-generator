package com.timetable.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * OOP CONCEPT: Class with getters/setters, 2D availability array (availableSlots),
 * and dual collection storage (ArrayList + arrays for TeacherSubject[] and String[]).
 * true in availableSlots[day][period] means the teacher IS available at that slot.
 */
public class Teacher {
    public static final int MAX_DAYS = 6;
    public static final int MAX_PERIODS = 12;

    private String id;
    private String name;
    private int maxPeriodsPerDay;

    // OOP CONCEPT: Collection stored both as ArrayList and as an array (Subject IDs + TeacherSubject pairs)
    private ArrayList<TeacherSubject> teacherSubjects;
    private TeacherSubject[] teacherSubjectsArray;
    private ArrayList<String> teachableSubjects;
    private String[] teachableSubjectsArray;

    // OOP CONCEPT: 2D array representing teacher availability [dayIndex][periodIndex]
    private boolean[][] availableSlots;

    public Teacher(String id, String name, int maxPeriodsPerDay, List<String> teachableSubjectIds) {
        this.id = id != null ? id.trim().toUpperCase() : "";
        this.name = name != null ? name.trim() : "";
        this.maxPeriodsPerDay = Math.max(1, maxPeriodsPerDay);
        this.teacherSubjects = new ArrayList<>();
        this.teachableSubjects = new ArrayList<>();
        setTeachableSubjects(teachableSubjectIds);
        this.availableSlots = new boolean[MAX_DAYS][MAX_PERIODS];
        markAllAvailable();
    }

    public static Teacher withSubjectEntries(String id, String name, int maxPeriodsPerDay,
                                             List<TeacherSubject> subjectEntries) {
        Teacher t = new Teacher(id, name, maxPeriodsPerDay, null);
        t.setTeacherSubjects(subjectEntries);
        return t;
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

    public int getMaxPeriodsPerDay() {
        return maxPeriodsPerDay;
    }

    public void setMaxPeriodsPerDay(int maxPeriodsPerDay) {
        this.maxPeriodsPerDay = Math.max(1, maxPeriodsPerDay);
    }

    public ArrayList<TeacherSubject> getTeacherSubjects() {
        return new ArrayList<>(teacherSubjects);
    }

    public TeacherSubject[] getTeacherSubjectsArray() {
        return Arrays.copyOf(teacherSubjectsArray, teacherSubjectsArray.length);
    }

    public void setTeacherSubjects(List<TeacherSubject> entries) {
        this.teacherSubjects.clear();
        this.teachableSubjects.clear();
        if (entries != null) {
            for (TeacherSubject ts : entries) {
                if (ts != null && !ts.getSubjectId().isBlank()) {
                    TeacherSubject copy = new TeacherSubject(ts.getSubjectId(), ts.getSubjectName());
                    if (!this.teacherSubjects.contains(copy)) {
                        this.teacherSubjects.add(copy);
                        this.teachableSubjects.add(copy.getSubjectId());
                    }
                }
            }
        }
        syncSubjectArrays();
    }

    public void addTeacherSubject(String subjectId, String subjectName) {
        if (subjectId == null || subjectId.isBlank()) {
            return;
        }
        TeacherSubject entry = new TeacherSubject(subjectId, subjectName);
        if (!teacherSubjects.contains(entry)) {
            teacherSubjects.add(entry);
            teachableSubjects.add(entry.getSubjectId());
            syncSubjectArrays();
        }
    }

    public void removeTeacherSubject(String subjectId) {
        if (subjectId == null) {
            return;
        }
        String norm = subjectId.trim().toUpperCase();
        teacherSubjects.removeIf(ts -> ts.getSubjectId().equalsIgnoreCase(norm));
        teachableSubjects.removeIf(s -> s.equalsIgnoreCase(norm));
        syncSubjectArrays();
    }

    public ArrayList<String> getTeachableSubjects() {
        return new ArrayList<>(teachableSubjects);
    }

    public String[] getTeachableSubjectsArray() {
        return Arrays.copyOf(teachableSubjectsArray, teachableSubjectsArray.length);
    }

    public void setTeachableSubjects(List<String> subjects) {
        this.teacherSubjects.clear();
        this.teachableSubjects.clear();
        if (subjects != null) {
            for (String code : subjects) {
                if (code != null && !code.isBlank()) {
                    String normalized = code.trim().toUpperCase();
                    if (!this.teachableSubjects.contains(normalized)) {
                        this.teachableSubjects.add(normalized);
                        this.teacherSubjects.add(new TeacherSubject(normalized, normalized));
                    }
                }
            }
        }
        syncSubjectArrays();
    }

    private void syncSubjectArrays() {
        this.teacherSubjectsArray = this.teacherSubjects.toArray(new TeacherSubject[0]);
        this.teachableSubjectsArray = this.teachableSubjects.toArray(new String[0]);
    }

    public boolean canTeach(String subjectCode) {
        if (subjectCode == null) {
            return false;
        }
        return teachableSubjects.contains(subjectCode.trim().toUpperCase());
    }

    public boolean[][] getAvailableSlots() {
        boolean[][] copy = new boolean[MAX_DAYS][MAX_PERIODS];
        for (int d = 0; d < MAX_DAYS; d++) {
            System.arraycopy(availableSlots[d], 0, copy[d], 0, MAX_PERIODS);
        }
        return copy;
    }

    public void setAvailableSlots(boolean[][] slots) {
        this.availableSlots = new boolean[MAX_DAYS][MAX_PERIODS];
        markAllAvailable();
        if (slots == null) {
            return;
        }
        for (int d = 0; d < Math.min(MAX_DAYS, slots.length); d++) {
            if (slots[d] != null) {
                System.arraycopy(slots[d], 0, this.availableSlots[d], 0,
                        Math.min(MAX_PERIODS, slots[d].length));
            }
        }
    }

    public boolean isAvailable(int dayIndex, int periodIndex) {
        if (dayIndex < 0 || dayIndex >= MAX_DAYS || periodIndex < 0 || periodIndex >= MAX_PERIODS) {
            return false;
        }
        return availableSlots[dayIndex][periodIndex];
    }

    public void setAvailable(int dayIndex, int periodIndex, boolean available) {
        if (dayIndex >= 0 && dayIndex < MAX_DAYS && periodIndex >= 0 && periodIndex < MAX_PERIODS) {
            availableSlots[dayIndex][periodIndex] = available;
        }
    }

    public void markDayUnavailable(int dayIndex, int periods) {
        if (dayIndex < 0 || dayIndex >= MAX_DAYS) {
            return;
        }
        for (int p = 0; p < Math.min(MAX_PERIODS, periods); p++) {
            availableSlots[dayIndex][p] = false;
        }
    }

    public void markPeriodUnavailableAllDays(int periodIndex, int days) {
        if (periodIndex < 0 || periodIndex >= MAX_PERIODS) {
            return;
        }
        for (int d = 0; d < Math.min(MAX_DAYS, days); d++) {
            availableSlots[d][periodIndex] = false;
        }
    }

    public final void markAllAvailable() {
        for (int d = 0; d < MAX_DAYS; d++) {
            Arrays.fill(availableSlots[d], true);
        }
    }

    public int countAvailableTeachingSlots(TimetableConfig config) {
        int count = 0;
        for (int d = 0; d < config.getWorkingDays(); d++) {
            for (int p = 0; p < config.getPeriodsPerDay(); p++) {
                if (!config.isBreakOrLunch(p) && isAvailable(d, p)) {
                    count++;
                }
            }
        }
        return count;
    }

    public int countEffectiveWeeklyCapacity(TimetableConfig config) {
        int cap = 0;
        for (int d = 0; d < config.getWorkingDays(); d++) {
            int dayAvail = 0;
            for (int p = 0; p < config.getPeriodsPerDay(); p++) {
                if (!config.isBreakOrLunch(p) && isAvailable(d, p)) {
                    dayAvail++;
                }
            }
            cap += Math.min(maxPeriodsPerDay, dayAvail);
        }
        return cap;
    }

    public String[][] toAvailabilityStringGrid(int days, int periods) {
        String[][] grid = new String[days][periods];
        for (int d = 0; d < days; d++) {
            for (int p = 0; p < periods; p++) {
                grid[d][p] = isAvailable(d, p) ? "AVAILABLE" : "NOT_AVAILABLE";
            }
        }
        return grid;
    }

    @Override
    public String toString() {
        return name + " (" + id + ")";
    }
}
