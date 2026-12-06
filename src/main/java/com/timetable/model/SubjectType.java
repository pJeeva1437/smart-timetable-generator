package com.timetable.model;

/**
 * OOP CONCEPT: Enum (SubjectType)
 * Categorizes subjects into NORMAL, KEY, and LAB for polymorphic instantiation.
 */
public enum SubjectType {
    NORMAL("Normal", 4),
    KEY("KEY", 6),
    LAB("Lab", 2);

    private final String displayName;
    private final int defaultPeriodsPerWeek;

    SubjectType(String displayName, int defaultPeriodsPerWeek) {
        this.displayName = displayName;
        this.defaultPeriodsPerWeek = defaultPeriodsPerWeek;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getDefaultPeriodsPerWeek() {
        return defaultPeriodsPerWeek;
    }

    public static SubjectType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return NORMAL;
        }
        String normalized = raw.trim().toUpperCase();
        if ("CORE".equals(normalized) || "ELECTIVE".equals(normalized)) {
            return NORMAL;
        }
        try {
            return SubjectType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            for (SubjectType type : SubjectType.values()) {
                if (type.displayName.equalsIgnoreCase(raw.trim())) {
                    return type;
                }
            }
            throw new IllegalArgumentException("Unknown SubjectType: " + raw);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
