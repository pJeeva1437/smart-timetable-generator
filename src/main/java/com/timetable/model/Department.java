package com.timetable.model;

/**
 * OOP CONCEPT: Enum (Department)
 * Academic departments used to organize teachers and subjects.
 */
public enum Department {
    MATHEMATICS("Mathematics"),
    COMPUTER_SCIENCE("Computer Science"),
    PHYSICS("Physics"),
    CHEMISTRY("Chemistry"),
    ENGLISH("English"),
    COMMERCE("Commerce"),
    ELECTRONICS("Electronics"),
    HUMANITIES("Humanities");

    private final String displayName;

    Department(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static Department fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return COMPUTER_SCIENCE;
        }
        try {
            return Department.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            for (Department dept : Department.values()) {
                if (dept.displayName.equalsIgnoreCase(raw.trim())) {
                    return dept;
                }
            }
            throw new IllegalArgumentException("Unknown Department: " + raw);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
