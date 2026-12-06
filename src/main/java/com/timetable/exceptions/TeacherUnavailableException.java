package com.timetable.exceptions;

import com.timetable.model.Day;

/**
 * OOP CONCEPT: Custom Checked Exception (TeacherUnavailableException)
 * Thrown when assigning or swapping a class into a slot where the teacher
 * is marked Not Available on their availability grid.
 */
public class TeacherUnavailableException extends Exception {
    private final String teacherId;
    private final Day day;
    private final int periodIndex;

    public TeacherUnavailableException(String message) {
        this(message, "", null, -1);
    }

    public TeacherUnavailableException(String message, String teacherId, Day day, int periodIndex) {
        super(message);
        this.teacherId = teacherId;
        this.day = day;
        this.periodIndex = periodIndex;
    }

    public String getTeacherId() {
        return teacherId;
    }

    public Day getDay() {
        return day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }
}
