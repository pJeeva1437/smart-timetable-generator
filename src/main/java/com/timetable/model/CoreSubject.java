package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (CoreSubject extends Subject)
 * Core subjects get +2 bonus weekly periods when flagged as a key subject
 * (e.g., Maths base 4 -> 6 periods/week) and receive top scheduling priority
 * so they are placed into morning slots when possible.
 */
public class CoreSubject extends Subject {
    public static final int KEY_SUBJECT_BONUS_PERIODS = 2;

    public CoreSubject(String code, String name, Department department,
                       int baseWeeklyPeriods, boolean keySubject, WeekParity weekParity) {
        super(code, name, SubjectType.CORE, department, baseWeeklyPeriods, keySubject, weekParity);
    }

    @Override
    public int getPeriodsPerWeek() {
        return isKeySubject()
                ? getBaseWeeklyPeriods() + KEY_SUBJECT_BONUS_PERIODS
                : getBaseWeeklyPeriods();
    }

    @Override
    public int getBlockSize() {
        return 1;
    }

    @Override
    public int getPriority() {
        return isKeySubject() ? 100 : 60;
    }
}
