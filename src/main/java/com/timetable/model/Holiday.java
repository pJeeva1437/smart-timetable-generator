package com.timetable.model;

import java.time.LocalDate;

/**
 * Represents a calendar holiday marked by date so week views display HOLIDAY without altering base timetables.
 */
public class Holiday {
    private LocalDate date;
    private String description;

    public Holiday(LocalDate date, String description) {
        this.date = date;
        this.description = description != null ? description.trim() : "Holiday";
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description != null ? description.trim() : "Holiday";
    }

    @Override
    public String toString() {
        return date + " - " + description;
    }
}
