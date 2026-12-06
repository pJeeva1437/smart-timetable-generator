package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (KeySubject extends Subject)
 * Key subjects receive +2 bonus weekly periods (e.g., base 4 -> 6 periods/week)
 * and top scheduling priority so they are placed into earlier morning slots when possible.
 */
public class KeySubject extends Subject {
    public static final int KEY_EXTRA_PERIODS = 2;

    public KeySubject(String code, String name, int baseWeeklyPeriods) {
        super(code, name, SubjectType.KEY, baseWeeklyPeriods);
    }

    @Override
    public int getPeriodsPerWeek() {
        return getBaseWeeklyPeriods() + KEY_EXTRA_PERIODS;
    }

    @Override
    public int getBlockSize() {
        return 1;
    }

    @Override
    public int getPriority() {
        return 100;
    }
}
