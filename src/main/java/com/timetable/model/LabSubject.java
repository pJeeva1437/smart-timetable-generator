package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (LabSubject extends Subject)
 * Lab subjects require 2 consecutive periods per session (blockSize = 2)
 * and receive high priority so consecutive non-break pairs are reserved early.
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
        // Labs always occupy pairs of consecutive periods.
        if (periods < LAB_CONSECUTIVE_BLOCK) {
            return LAB_CONSECUTIVE_BLOCK;
        }
        return (periods % 2 == 0) ? periods : periods + 1;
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
