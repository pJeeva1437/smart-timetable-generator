package com.timetable.model;

/**
 * OOP CONCEPT: Command/Snapshot record stored on java.util.Stack for manual edit UNDO.
 */
public class TimetableChange {
    private final String sectionId;
    private final WeekParity weekParity;
    private final int day1;
    private final int period1;
    private final TimetableSlot previousSlot1;
    private final int day2;
    private final int period2;
    private final TimetableSlot previousSlot2;
    private final String description;

    public TimetableChange(String sectionId, WeekParity weekParity,
                           int day1, int period1, TimetableSlot previousSlot1,
                           int day2, int period2, TimetableSlot previousSlot2,
                           String description) {
        this.sectionId = sectionId;
        this.weekParity = weekParity;
        this.day1 = day1;
        this.period1 = period1;
        this.previousSlot1 = previousSlot1 != null ? previousSlot1.copy() : null;
        this.day2 = day2;
        this.period2 = period2;
        this.previousSlot2 = previousSlot2 != null ? previousSlot2.copy() : null;
        this.description = description;
    }

    public String getSectionId() {
        return sectionId;
    }

    public WeekParity getWeekParity() {
        return weekParity;
    }

    public int getDay1() {
        return day1;
    }

    public int getPeriod1() {
        return period1;
    }

    public TimetableSlot getPreviousSlot1() {
        return previousSlot1;
    }

    public int getDay2() {
        return day2;
    }

    public int getPeriod2() {
        return period2;
    }

    public TimetableSlot getPreviousSlot2() {
        return previousSlot2;
    }

    public String getDescription() {
        return description;
    }
}
