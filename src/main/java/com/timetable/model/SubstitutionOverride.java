package com.timetable.model;

import java.time.LocalDate;

/**
 * Represents a one-week substitution override for a specific week, day, period, and section
 * without mutating the repeating base timetable.
 */
public class SubstitutionOverride {
    private LocalDate weekStartDate; // Always normalized to Monday of that week
    private Day day;
    private int periodIndex;
    private String sectionId;
    private String originalTeacherId;
    private String substituteTeacherId;
    private String reason;

    public SubstitutionOverride(LocalDate weekStartDate, Day day, int periodIndex, String sectionId,
                                String originalTeacherId, String substituteTeacherId, String reason) {
        this.weekStartDate = weekStartDate;
        this.day = day;
        this.periodIndex = periodIndex;
        this.sectionId = sectionId != null ? sectionId.trim().toUpperCase() : "";
        this.originalTeacherId = originalTeacherId != null ? originalTeacherId.trim().toUpperCase() : "";
        this.substituteTeacherId = substituteTeacherId != null ? substituteTeacherId.trim().toUpperCase() : "";
        this.reason = reason != null ? reason.trim() : "Teacher Absent";
    }

    public LocalDate getWeekStartDate() {
        return weekStartDate;
    }

    public void setWeekStartDate(LocalDate weekStartDate) {
        this.weekStartDate = weekStartDate;
    }

    public Day getDay() {
        return day;
    }

    public void setDay(Day day) {
        this.day = day;
    }

    public int getPeriodIndex() {
        return periodIndex;
    }

    public void setPeriodIndex(int periodIndex) {
        this.periodIndex = periodIndex;
    }

    public String getSectionId() {
        return sectionId;
    }

    public void setSectionId(String sectionId) {
        this.sectionId = sectionId;
    }

    public String getOriginalTeacherId() {
        return originalTeacherId;
    }

    public void setOriginalTeacherId(String originalTeacherId) {
        this.originalTeacherId = originalTeacherId;
    }

    public String getSubstituteTeacherId() {
        return substituteTeacherId;
    }

    public void setSubstituteTeacherId(String substituteTeacherId) {
        this.substituteTeacherId = substituteTeacherId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    @Override
    public String toString() {
        return weekStartDate + " | " + day.getShortName() + " P" + (periodIndex + 1)
                + " | " + sectionId + ": " + originalTeacherId + " -> " + substituteTeacherId;
    }
}
