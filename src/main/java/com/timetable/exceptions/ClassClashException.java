package com.timetable.exceptions;

import com.timetable.model.Day;

/**
 * OOP CONCEPT: Custom Checked Exception (ClassClashException)
 * Thrown when a class already has a subject/break/lunch occupying the target slot
 * or when a swap attempts to split a 2-period consecutive lab block.
 */
public class ClassClashException extends Exception {
    private final String classId;
    private final Day day;
    private final int periodIndex;

    public ClassClashException(String message) {
        this(message, "", null, -1);
    }

    public ClassClashException(String message, String classId, Day day, int periodIndex) {
        super(message);
        this.classId = classId;
        this.day = day;
        this.periodIndex = periodIndex;
    }

    public String getClassId() {
        return classId;
    }

    public Day getDay() {
        return day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }
}
