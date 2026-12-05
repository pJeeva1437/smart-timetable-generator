package com.timetable.model;

/**
 * OOP CONCEPT: Interface (Schedulable)
 * Contract for entities that participate in timetable scheduling and display.
 */
public interface Schedulable {
    String getScheduleId();

    String getDisplayLabel();

    int getRequiredPeriods();

    boolean isSchedulable();
}
