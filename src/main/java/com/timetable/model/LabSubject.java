package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (LabSubject extends Subject)
 * Lab subjects require 2 consecutive teaching periods per block (blockSize = 2)
 * and receive high priority so consecutive non-break slots are reserved early.
 */
public class LabSubject extends Subject {
    public static final int LAB_CONSECUTIVE_BLOCK = 2;

    public LabSubject(String code, String name, int baseWeeklyPeriods) {
        super(code, name, SubjectType.LAB, baseWeeklyPeriods);
    }

    @Override
    public int getPeriodsPerWeek() {
        return Math.max(LAB_CONSECUTIVE_BLOCK, getBaseWeeklyPeriods());
    }

    @Override
    public int getBlockSize() {
        return LAB_CONSECUTIVE_BLOCK;
    }

    @Override
    public int getPriority() {
        return 85;
    }
}
