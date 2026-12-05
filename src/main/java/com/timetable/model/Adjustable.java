package com.timetable.model;

/**
 * OOP CONCEPT: Interface (Adjustable)
 * Implemented by Subject classes so weekly hours can be dynamically resized.
 */
public interface Adjustable {
    void increasePeriods(int amount);

    void decreasePeriods(int amount);
}
