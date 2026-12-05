package com.timetable.exceptions;

import com.timetable.model.Day;

/**
 * OOP CONCEPT: Custom Checked Exception (SectionClashException)
 * Thrown when a section already has a subject/break/lunch occupying the target slot
 * or when an invalid lab split/section conflict is attempted.
 */
public class SectionClashException extends Exception {
    private final String sectionId;
    private final Day day;
    private final int periodIndex;

    public SectionClashException(String message) {
        this(message, "", null, -1);
    }

    public SectionClashException(String message, String sectionId, Day day, int periodIndex) {
        super(message);
        this.sectionId = sectionId;
        this.day = day;
        this.periodIndex = periodIndex;
    }

    public String getSectionId() {
        return sectionId;
    }

    public Day getDay() {
        return day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }
}
