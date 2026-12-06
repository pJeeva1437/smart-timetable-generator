package com.timetable.model;

/**
 * OOP CONCEPT: Enum (Level)
 * Represents academic levels: High School, Undergraduate (UG), and Postgraduate (PG).
 * Uses values() and valueOf() for dropdowns and CSV serialization.
 */
public enum Level {
    HIGH_SCHOOL("High School", 8, 10),
    UG("UG", 1, 4),
    PG("PG", 1, 2);

    private final String displayName;
    private final int minYear;
    private final int maxYear;

    Level(String displayName, int minYear, int maxYear) {
        this.displayName = displayName;
        this.minYear = minYear;
        this.maxYear = maxYear;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getMinYear() {
        return minYear;
    }

    public int getMaxYear() {
        return maxYear;
    }

    public static Level fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return HIGH_SCHOOL;
        }
        String cleaned = raw.trim().toUpperCase();
        try {
            return Level.valueOf(cleaned);
        } catch (IllegalArgumentException ex) {
            for (Level level : Level.values()) {
                if (level.displayName.equalsIgnoreCase(raw.trim())) {
                    return level;
                }
            }
            throw new IllegalArgumentException("Unknown Level: " + raw);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
