package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (LabSubject extends Subject)
 * Lab subjects schedule 2 consecutive teaching periods per lab block (blockSize = 2),
 * plus an optional 1-period lab follow-up when weekly hours are odd (e.g., 3 = 2 consecutive + 1).
 */
public class LabSubject extends Subject {
    public static final int LAB_CONSECUTIVE_BLOCK = 2;

    public LabSubject(String code, String name, Department department,
                      int baseWeeklyPeriods, boolean keySubject, WeekParity weekParity) {
        super(code, name, SubjectType.LAB, department, baseWeeklyPeriods, keySubject, weekParity);
    }

    @Override
    public int getPeriodsPerWeek() {
        int periods = isKeySubject() ? getBaseWeeklyPeriods() + 2 : getBaseWeeklyPeriods();
        return Math.max(LAB_CONSECUTIVE_BLOCK, periods);
    }

    @Override
    public int getBlockSize() {
        return LAB_CONSECUTIVE_BLOCK;
    }

    @Override
    public int getPriority() {
        return isKeySubject() ? 95 : 85;
    }
}
