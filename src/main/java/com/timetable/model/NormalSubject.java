package com.timetable.model;

/**
 * OOP CONCEPT: Inheritance + Polymorphism (NormalSubject extends Subject)
 * Normal subjects default to 4 periods per week, 1 period per block, and standard priority.
 */
public class NormalSubject extends Subject {
    public NormalSubject(String code, String name, int baseWeeklyPeriods) {
        super(code, name, SubjectType.NORMAL, baseWeeklyPeriods);
    }

    @Override
    public int getPeriodsPerWeek() {
        return getBaseWeeklyPeriods();
    }

    @Override
    public int getBlockSize() {
        return 1;
    }

    @Override
    public int getPriority() {
        return 50;
    }
}
