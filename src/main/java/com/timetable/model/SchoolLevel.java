package com.timetable.model;

/**
 * OOP CONCEPT: Enum (SchoolLevel)
 * Represents academic levels supported by the Smart Timetable Generator.
 * Uses values() and valueOf() for UI dropdowns and CSV/JSON persistence.
 */
public enum SchoolLevel {
    HIGH_SCHOOL("High School", 9, 12),
    UG("Undergraduate (UG)", 1, 4),
    PG("Postgraduate (PG)", 1, 2);

    private final String displayName;
    private final int minYear;
    private final int maxYear;

    SchoolLevel(String displayName, int minYear, int maxYear) {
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

    public static SchoolLevel fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return HIGH_SCHOOL;
        }
        String cleaned = raw.trim().toUpperCase();
        try {
            return SchoolLevel.valueOf(cleaned);
        } catch (IllegalArgumentException ex) {
            for (SchoolLevel level : SchoolLevel.values()) {
                if (level.displayName.equalsIgnoreCase(raw.trim())) {
                    return level;
                }
            }
            throw new IllegalArgumentException("Unknown SchoolLevel: " + raw);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
