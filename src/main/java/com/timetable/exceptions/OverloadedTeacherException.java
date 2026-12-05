package com.timetable.exceptions;

import com.timetable.model.Day;

/**
 * OOP CONCEPT: Custom Checked Exception (OverloadedTeacherException)
 * Thrown when placing or swapping a period causes a teacher to exceed
 * their configured maxPeriodsPerDay limit.
 */
public class OverloadedTeacherException extends Exception {
    private final String teacherId;
    private final Day day;
    private final int currentLoad;
    private final int maxAllowed;

    public OverloadedTeacherException(String message) {
        this(message, "", null, 0, 0);
    }

    public OverloadedTeacherException(String message, String teacherId, Day day,
                                      int currentLoad, int maxAllowed) {
        super(message);
        this.teacherId = teacherId;
        this.day = day;
        this.currentLoad = currentLoad;
        this.maxAllowed = maxAllowed;
    }

    public String getTeacherId() {
        return teacherId;
    }

    public Day getDay() {
        return day;
    }

    public int getCurrentLoad() {
        return currentLoad;
    }

    public int getMaxAllowed() {
        return maxAllowed;
    }
}
