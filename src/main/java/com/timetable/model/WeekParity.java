package com.timetable.model;

/**
 * Represents week recurrence for standard weekly schedules and alternating Week A / Week B rotations.
 */
public enum WeekParity {
    EVERY_WEEK("Every Week"),
    WEEK_A("Week A"),
    WEEK_B("Week B");

    private final String displayName;

    WeekParity(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static WeekParity fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return EVERY_WEEK;
        }
        try {
            return WeekParity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            for (WeekParity wp : WeekParity.values()) {
                if (wp.displayName.equalsIgnoreCase(raw.trim())) {
                    return wp;
                }
            }
            return EVERY_WEEK;
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
