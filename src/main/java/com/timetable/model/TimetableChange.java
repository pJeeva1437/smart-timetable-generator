package com.timetable.model;

/**
 * OOP CONCEPT: Snapshot record stored on java.util.Stack for manual edit UNDO.
 */
public class TimetableChange {
    private final String classId;
    private final int day1;
    private final int period1;
    private final Slot previousSlot1;
    private final int day2;
    private final int period2;
    private final Slot previousSlot2;
    private final String description;

    public TimetableChange(String classId,
                           int day1, int period1, Slot previousSlot1,
                           int day2, int period2, Slot previousSlot2,
                           String description) {
        this.classId = classId;
        this.day1 = day1;
        this.period1 = period1;
        this.previousSlot1 = previousSlot1 != null ? previousSlot1.copy() : null;
        this.day2 = day2;
        this.period2 = period2;
        this.previousSlot2 = previousSlot2 != null ? previousSlot2.copy() : null;
        this.description = description;
    }

    public String getClassId() {
        return classId;
    }

    public int getDay1() {
        return day1;
    }

    public int getPeriod1() {
        return period1;
    }

    public Slot getPreviousSlot1() {
        return previousSlot1;
    }

    public int getDay2() {
        return day2;
    }

    public int getPeriod2() {
        return period2;
    }

    public Slot getPreviousSlot2() {
        return previousSlot2;
    }

    public String getDescription() {
        return description;
    }
}
