package com.timetable.model;

/**
 * OOP CONCEPT: Enum (Day)
 * Represents working days of the week (Monday through Saturday).
 * Demonstrates enum constants, fields, values(), and valueOf() parsing.
 */
public enum Day {
    MONDAY("Monday", "Mon", 0),
    TUESDAY("Tuesday", "Tue", 1),
    WEDNESDAY("Wednesday", "Wed", 2),
    THURSDAY("Thursday", "Thu", 3),
    FRIDAY("Friday", "Fri", 4),
    SATURDAY("Saturday", "Sat", 5);

    private final String displayName;
    private final String shortName;
    private final int index;

    Day(String displayName, String shortName, int index) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.index = index;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getShortName() {
        return shortName;
    }

    public int getIndex() {
        return index;
    }

    /**
     * Uses Day.values() to return the active working days up to workingDayCount.
     */
    public static Day[] activeDays(int workingDayCount) {
        Day[] all = Day.values();
        int count = Math.max(1, Math.min(workingDayCount, all.length));
        Day[] active = new Day[count];
        System.arraycopy(all, 0, active, 0, count);
        return active;
    }

    /**
     * Parses a Day from either enum name (via Day.valueOf) or display/short name.
     */
    public static Day fromString(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Day string cannot be blank");
        }
        String normalized = text.trim().toUpperCase();
        try {
            return Day.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            for (Day d : Day.values()) {
                if (d.displayName.equalsIgnoreCase(text.trim())
                        || d.shortName.equalsIgnoreCase(text.trim())) {
                    return d;
                }
            }
            throw new IllegalArgumentException("Unknown Day: " + text);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
