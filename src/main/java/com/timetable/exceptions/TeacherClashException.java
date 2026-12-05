package com.timetable.exceptions;

import com.timetable.model.Day;

/**
 * OOP CONCEPT: Custom Checked Exception (TeacherClashException)
 * Thrown when assigning or swapping a period would place the same teacher
 * in two different sections at the same (day, period), or during an unavailable slot.
 */
public class TeacherClashException extends Exception {
    private final String teacherId;
    private final String conflictingSectionId;
    private final Day day;
    private final int periodIndex;

    public TeacherClashException(String message) {
        this(message, "", "", null, -1);
    }

    public TeacherClashException(String message, String teacherId, String conflictingSectionId,
                                 Day day, int periodIndex) {
        super(message);
        this.teacherId = teacherId;
        this.conflictingSectionId = conflictingSectionId;
        this.day = day;
        this.periodIndex = periodIndex;
    }

    public String getTeacherId() {
        return teacherId;
    }

    public String getConflictingSectionId() {
        return conflictingSectionId;
    }

    public Day getDay() {
        return day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }
}
