package com.timetable.model;

/**
 * OOP CONCEPT: Enum (SubjectType)
 * Categorizes subjects into CORE, LAB, and ELECTIVE for polymorphic instantiation.
 */
public enum SubjectType {
    CORE("Core"),
    LAB("Lab"),
    ELECTIVE("Elective");

    private final String displayName;

    SubjectType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static SubjectType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return CORE;
        }
        try {
            return SubjectType.valueOf(raw.trim().toUpperCase());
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
